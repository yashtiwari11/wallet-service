package com.wallet.controller;

import com.wallet.dto.WalletOperationRequest;
import com.wallet.dto.WalletResponse;
import com.wallet.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    /**
     * POST /api/v1/wallet
     * Performs a DEPOSIT or WITHDRAW
     */
    @PostMapping("/wallet")
    public ResponseEntity<WalletResponse> processOperation(@Valid @RequestBody WalletOperationRequest request) {
        WalletResponse response = walletService.processOperation(request);
        return ResponseEntity.ok(response);
    }

    /**
     * PUT /api/v1/wallets/{walletId}
     * Creates a wallet with the given UUID
     */
    @PutMapping("/wallets/{walletId}")
    public ResponseEntity<WalletResponse> createWallet(@PathVariable UUID walletId) {
        WalletResponse response = walletService.createWallet(walletId);
        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/v1/wallets/{WALLET_UUID}
     * Returns the current balance of the specified wallet
     */
    @GetMapping("/wallets/{walletId}")
    public ResponseEntity<WalletResponse> getBalance(@PathVariable UUID walletId) {
        WalletResponse response = walletService.getBalance(walletId);
        return ResponseEntity.ok(response);
    }
}
