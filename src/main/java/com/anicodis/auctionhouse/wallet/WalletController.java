package com.anicodis.auctionhouse.wallet;

import com.anicodis.auctionhouse.common.CurrentUserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
class WalletController {

    private final WalletService walletService;

    @GetMapping
    WalletBalance getBalance(@CurrentUserId Long userId) {
        return walletService.getBalance(userId);
    }

    @PostMapping("/deposits")
    WalletBalance deposit(@CurrentUserId Long userId,
                          @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String requestId,
                          @Valid @RequestBody DepositRequest request) {
        walletService.deposit(userId, request.amountCents(), requestId);
        return walletService.getBalance(userId);
    }

    record DepositRequest(@Positive @Max(100_000_000) long amountCents) {
    }
}
