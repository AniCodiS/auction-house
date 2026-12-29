package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.common.ConflictException;
import com.anicodis.auctionhouse.user.User;
import com.anicodis.auctionhouse.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DepositTest {

    @Autowired
    private UserService userService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransferRepository transferRepository;

    @Test
    void depositMovesMoneyFromExternalToMainAccount() {
        User alice = userService.createUser("Alice");
        // Other tests share this database, so EXTERNAL may not start at 0.
        long externalBefore = findExternalAccount().getBalanceCents();
        String requestId = UUID.randomUUID().toString();

        walletService.deposit(alice.getId(), 100, requestId);

        Account main = findAccount(alice.getId(), AccountType.MAIN);
        Account reserve = findAccount(alice.getId(), AccountType.RESERVE);
        Account external = findExternalAccount();
        assertThat(main.getBalanceCents()).isEqualTo(100);
        assertThat(reserve.getBalanceCents()).isZero();
        assertThat(external.getBalanceCents()).isEqualTo(externalBefore - 100);

        List<Transfer> transfers = transferRepository.findTransfersByRequestId(requestId);
        assertThat(transfers).hasSize(1);
        Transfer transfer = transfers.getFirst();
        assertThat(transfer.getTransferType()).isEqualTo(TransferType.DEPOSIT);
        assertThat(transfer.getAmountCents()).isEqualTo(100);
        assertThat(transfer.getFromAccountId()).isEqualTo(external.getId());
        assertThat(transfer.getToAccountId()).isEqualTo(main.getId());
    }

    @Test
    void repeatedRequestMovesMoneyOnlyOnce() {
        User alice = userService.createUser("Alice");
        long externalBefore = findExternalAccount().getBalanceCents();
        String requestId = UUID.randomUUID().toString();

        walletService.deposit(alice.getId(), 100, requestId);
        walletService.deposit(alice.getId(), 100, requestId);

        assertThat(findAccount(alice.getId(), AccountType.MAIN).getBalanceCents()).isEqualTo(100);
        assertThat(findExternalAccount().getBalanceCents()).isEqualTo(externalBefore - 100);
        assertThat(transferRepository.findTransfersByRequestId(requestId)).hasSize(1);
    }

    @Test
    void requestIdCannotBeReusedWithDifferentAmount() {
        User alice = userService.createUser("Alice");
        String requestId = UUID.randomUUID().toString();
        walletService.deposit(alice.getId(), 100, requestId);

        assertThatThrownBy(() -> walletService.deposit(alice.getId(), 200, requestId))
                .isInstanceOf(ConflictException.class);

        assertThat(findAccount(alice.getId(), AccountType.MAIN).getBalanceCents()).isEqualTo(100);
    }

    @Test
    void requestIdCannotBeReusedForDifferentUser() {
        User alice = userService.createUser("Alice");
        User bob = userService.createUser("Bob");
        String requestId = UUID.randomUUID().toString();
        walletService.deposit(alice.getId(), 100, requestId);

        assertThatThrownBy(() -> walletService.deposit(bob.getId(), 100, requestId))
                .isInstanceOf(ConflictException.class);

        assertThat(findAccount(bob.getId(), AccountType.MAIN).getBalanceCents()).isZero();
    }

    private Account findExternalAccount() {
        return findAccount(null, AccountType.EXTERNAL);
    }

    private Account findAccount(Long userId, AccountType type) {
        return accountRepository.findByUserIdAndAccountType(userId, type).orElseThrow();
    }
}
