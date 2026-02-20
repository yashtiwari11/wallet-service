package com.wallet.service;

import com.wallet.dto.WalletOperationRequest;
import com.wallet.dto.WalletResponse;
import com.wallet.exception.InsufficientFundsException;
import com.wallet.exception.WalletNotFoundException;
import com.wallet.model.OperationType;
import com.wallet.model.Wallet;
import com.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @InjectMocks
    private WalletService walletService;

    private UUID walletId;
    private Wallet wallet;

    @BeforeEach
    void setUp() {
        walletId = UUID.randomUUID();
        wallet = new Wallet(walletId);
        wallet.setBalance(new BigDecimal("500.00"));
    }

    // ─── DEPOSIT Tests ───────────────────────────────────────────────

    @Test
    void deposit_shouldIncreaseBalance() {
        when(walletRepository.findByIdWithLock(walletId)).thenReturn(Optional.of(wallet));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletOperationRequest request = buildRequest(OperationType.DEPOSIT, new BigDecimal("200.00"));
        WalletResponse response = walletService.processOperation(request);

        assertThat(response.getBalance()).isEqualByComparingTo("700.00");
        assertThat(response.getWalletId()).isEqualTo(walletId);
    }

    @Test
    void deposit_shouldHandleDecimalAmounts() {
        when(walletRepository.findByIdWithLock(walletId)).thenReturn(Optional.of(wallet));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletOperationRequest request = buildRequest(OperationType.DEPOSIT, new BigDecimal("0.99"));
        WalletResponse response = walletService.processOperation(request);

        assertThat(response.getBalance()).isEqualByComparingTo("500.99");
    }

    // ─── WITHDRAW Tests ──────────────────────────────────────────────

    @Test
    void withdraw_shouldDecreaseBalance() {
        when(walletRepository.findByIdWithLock(walletId)).thenReturn(Optional.of(wallet));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletOperationRequest request = buildRequest(OperationType.WITHDRAW, new BigDecimal("100.00"));
        WalletResponse response = walletService.processOperation(request);

        assertThat(response.getBalance()).isEqualByComparingTo("400.00");
    }

    @Test
    void withdraw_exactBalance_shouldSucceed() {
        when(walletRepository.findByIdWithLock(walletId)).thenReturn(Optional.of(wallet));
        when(walletRepository.save(any(Wallet.class))).thenAnswer(inv -> inv.getArgument(0));

        WalletOperationRequest request = buildRequest(OperationType.WITHDRAW, new BigDecimal("500.00"));
        WalletResponse response = walletService.processOperation(request);

        assertThat(response.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void withdraw_insufficientFunds_shouldThrowException() {
        when(walletRepository.findByIdWithLock(walletId)).thenReturn(Optional.of(wallet));

        WalletOperationRequest request = buildRequest(OperationType.WITHDRAW, new BigDecimal("999.00"));

        assertThatThrownBy(() -> walletService.processOperation(request))
                .isInstanceOf(InsufficientFundsException.class);
        verify(walletRepository, never()).save(any());
    }

    // ─── GetBalance Tests ─────────────────────────────────────────────

    @Test
    void getBalance_shouldReturnCorrectBalance() {
        when(walletRepository.findById(walletId)).thenReturn(Optional.of(wallet));

        WalletResponse response = walletService.getBalance(walletId);

        assertThat(response.getBalance()).isEqualByComparingTo("500.00");
        assertThat(response.getWalletId()).isEqualTo(walletId);
    }

    @Test
    void getBalance_walletNotFound_shouldThrowException() {
        when(walletRepository.findById(walletId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> walletService.getBalance(walletId))
                .isInstanceOf(WalletNotFoundException.class);
    }

    @Test
    void processOperation_walletNotFound_shouldThrowException() {
        when(walletRepository.findByIdWithLock(walletId)).thenReturn(Optional.empty());

        WalletOperationRequest request = buildRequest(OperationType.DEPOSIT, BigDecimal.TEN);

        assertThatThrownBy(() -> walletService.processOperation(request))
                .isInstanceOf(WalletNotFoundException.class);
    }


    // ─── createWallet Tests ───────────────────────────────────────────

    @Test
    void createWallet_newWallet_shouldReturnZeroBalance() {
        Wallet saved = new Wallet(walletId);
        when(walletRepository.findById(walletId)).thenReturn(Optional.empty());
        when(walletRepository.saveAndFlush(any(Wallet.class))).thenReturn(saved);

        WalletResponse response = walletService.createWallet(walletId);

        assertThat(response.getWalletId()).isEqualTo(walletId);
        assertThat(response.getBalance()).isEqualByComparingTo("0.00");
        verify(walletRepository).saveAndFlush(any(Wallet.class));
    }

    @Test
    void createWallet_existingWallet_shouldReturnExistingBalance() {
        when(walletRepository.findById(walletId)).thenReturn(Optional.of(wallet));

        WalletResponse response = walletService.createWallet(walletId);

        assertThat(response.getBalance()).isEqualByComparingTo("500.00");
        verify(walletRepository, never()).saveAndFlush(any());
    }

    // ─── Helpers ─────────────────────────────────────────────────────

    private WalletOperationRequest buildRequest(OperationType type, BigDecimal amount) {
        WalletOperationRequest request = new WalletOperationRequest();
        request.setWalletId(walletId);
        request.setOperationType(type);
        request.setAmount(amount);
        return request;
    }
}

// NOTE: append before last closing brace - handled below
