package com.anicodis.auctionhouse.user;

import com.anicodis.auctionhouse.TestcontainersConfiguration;
import com.anicodis.auctionhouse.wallet.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class UserServiceTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private WalletService walletService;

    @Test
    void userIsNotSavedWhenOpeningAccountsFails() {
        doThrow(new IllegalStateException("Could not open accounts"))
                .when(walletService).openAccounts(anyLong());
        long usersBefore = userRepository.count();

        assertThatThrownBy(() -> userService.createUser("Alice"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.count()).isEqualTo(usersBefore);
    }
}
