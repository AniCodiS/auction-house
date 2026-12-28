package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.user.User;
import com.anicodis.auctionhouse.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OpenAccountsTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void newUserGetsEmptyMainAndReserveAccounts() {
        User alice = userService.createUser("Alice");

        List<Account> accounts = accountRepository.findByUserId(alice.getId());

        assertThat(accounts)
                .extracting(Account::getAccountType)
                .containsExactlyInAnyOrder(AccountType.MAIN, AccountType.RESERVE);
        assertThat(accounts)
                .extracting(Account::getBalanceCents)
                .containsOnly(0L);
    }

    @Test
    void accountsCannotBeOpenedTwiceForTheSameUser() {
        User alice = userService.createUser("Alice");

        assertThatThrownBy(() -> walletService.openAccounts(alice.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(accountRepository.findByUserId(alice.getId())).hasSize(2);
    }
}
