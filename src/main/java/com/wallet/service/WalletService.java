package com.wallet.service;

import com.wallet.dto.WalletOperationRequest;
import com.wallet.dto.WalletResponse;
import com.wallet.exception.InsufficientFundsException;
import com.wallet.exception.WalletNotFoundException;
import com.wallet.model.OperationType;
import com.wallet.model.Wallet;
import com.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;

    /**
     * Processes a wallet operation (DEPOSIT or WITHDRAW).
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public WalletResponse processOperation(WalletOperationRequest request) {
        UUID walletId = request.getWalletId();
        log.debug("Processing {} of {} for wallet {}", request.getOperationType(), request.getAmount(), walletId);

        // Acquires a row-level lock (SELECT ... FOR UPDATE) — blocks concurrent writes for the same row
        Wallet wallet = walletRepository.findByIdWithLock(walletId)
                .orElseThrow(() -> new WalletNotFoundException(walletId));

        BigDecimal newBalance = calculateNewBalance(wallet.getBalance(), request.getOperationType(), request.getAmount());
        wallet.setBalance(newBalance);

        Wallet saved = walletRepository.save(wallet);
        log.debug("Wallet {} new balance: {}", walletId, saved.getBalance());

        return new WalletResponse(saved.getId(), saved.getBalance());
    }

    /**
     * Creates a new wallet with zero balance
     * Uses saveAndFlush to immediately persist and return the result
     * If a wallet with this UUID already exists, it is returned
     */
    @Transactional
    public WalletResponse createWallet(UUID walletId) {
        return walletRepository.findById(walletId)
                .map(existing -> new WalletResponse(existing.getId(), existing.getBalance()))
                .orElseGet(() -> {
                    Wallet wallet = new Wallet(walletId);
                    Wallet saved = walletRepository.saveAndFlush(wallet);
                    log.info("Created wallet {}", saved.getId());
                    return new WalletResponse(saved.getId(), saved.getBalance());
                });
    }

    /**
     * Retrieves the current balance of a wallet.
     */
    @Transactional(readOnly = true)
    public WalletResponse getBalance(UUID walletId) {
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException(walletId));
        return new WalletResponse(wallet.getId(), wallet.getBalance());
    }

    private BigDecimal calculateNewBalance(BigDecimal current, OperationType type, BigDecimal amount) {
        return switch (type) {
            case DEPOSIT -> current.add(amount);
            case WITHDRAW -> {
                if (current.compareTo(amount) < 0) {
                    throw new InsufficientFundsException();
                }
                yield current.subtract(amount);
            }
        };
    }
}
