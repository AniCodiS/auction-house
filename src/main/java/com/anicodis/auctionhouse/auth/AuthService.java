package com.anicodis.auctionhouse.auth;

import com.anicodis.auctionhouse.common.ConflictException;
import com.anicodis.auctionhouse.user.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Service
class AuthService {

    private static final Duration TOKEN_LIFETIME = Duration.ofHours(12);

    private final CredentialsRepository credentialsRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final TransactionTemplate transactionTemplate;
    private final String unknownUserHash;

    AuthService(CredentialsRepository credentialsRepository, UserService userService,
                PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder, TransactionTemplate transactionTemplate) {
        this.credentialsRepository = credentialsRepository;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.transactionTemplate = transactionTemplate;
        this.unknownUserHash = passwordEncoder.encode("unknown user");
    }

    public Long register(String name, String email, String password) {
        String passwordHash = passwordEncoder.encode(password);
        return transactionTemplate.execute(status -> {
            Long userId = userService.createUser(name).getId();
            try {
                credentialsRepository.saveAndFlush(new Credentials(userId, normalize(email), passwordHash));
            } catch (DataIntegrityViolationException e) {
                throw new ConflictException("Email is already registered");
            }
            return userId;
        });
    }

    String login(String email, String password) {
        Optional<Credentials> credentials = credentialsRepository.findByEmail(normalize(email));
        String passwordHash = credentials.map(Credentials::getPasswordHash).orElse(unknownUserHash);
        boolean passwordMatches = passwordEncoder.matches(password, passwordHash);
        if (credentials.isEmpty() || !passwordMatches) {
            throw new BadCredentialsException("Wrong email or password");
        }
        return createToken(credentials.get().getUserId());
    }

    private String createToken(Long userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(TOKEN_LIFETIME))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String normalize(String email) {
        return email.toLowerCase(Locale.ROOT);
    }
}
