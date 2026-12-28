package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.user.User;
import com.anicodis.auctionhouse.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
public class ConcurrentDepositTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void simultaneousDepositsAreAllCounted() throws InterruptedException, ExecutionException {
        User alice = userService.createUser("Alice");
        long externalBefore = findExternalAccount().getBalanceCents();

        List<Callable<Void>> deposits = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            deposits.add(() -> {
                walletService.deposit(alice.getId(), 1, UUID.randomUUID().toString());
                return null;
            });
        }

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (Future<Void> result : executor.invokeAll(deposits)) {
                result.get();
            }
        }

        Account main = findAccount(alice.getId(), AccountType.MAIN);
        assertThat(main.getBalanceCents()).isEqualTo(50);
        assertThat(findExternalAccount().getBalanceCents()).isEqualTo(externalBefore - 50);
    }

    private Account findExternalAccount() {
        return findAccount(null, AccountType.EXTERNAL);
    }

    private Account findAccount(Long userId, AccountType type) {
        return accountRepository.findByUserIdAndAccountType(userId, type).orElseThrow();
    }

}
