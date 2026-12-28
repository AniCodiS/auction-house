package com.anicodis.auctionhouse.user;

import com.anicodis.auctionhouse.wallet.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final WalletService walletService;

    @Transactional
    public User createUser(String name) {
        User user = new User(name);
        userRepository.save(user);
        walletService.openAccounts(user.getId());
        return user;
    }
}
