package com.wallet.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wallet.dto.WalletOperationRequest;
import com.wallet.dto.WalletResponse;
import com.wallet.exception.InsufficientFundsException;
import com.wallet.exception.WalletNotFoundException;
import com.wallet.model.OperationType;
import com.wallet.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(WalletController.class)
class WalletControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private WalletService walletService;

    private final UUID walletId = UUID.randomUUID();

    @Test
    void putWallet_createNew_returns200() throws Exception {
        WalletResponse response = new WalletResponse(walletId, BigDecimal.ZERO);
        when(walletService.createWallet(walletId)).thenReturn(response);

        mockMvc.perform(put("/api/v1/wallets/{walletId}", walletId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value(walletId.toString()))
                .andExpect(jsonPath("$.balance").value(0));
    }

    // ─── POST /api/v1/wallet ──────────────────────────────────────────

    @Test
    void postWallet_deposit_returns200() throws Exception {
        WalletOperationRequest request = buildRequest(OperationType.DEPOSIT, new BigDecimal("100.00"));
        WalletResponse response = new WalletResponse(walletId, new BigDecimal("600.00"));

        when(walletService.processOperation(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value(walletId.toString()))
                .andExpect(jsonPath("$.balance").value(600.00));
    }

    @Test
    void postWallet_withdraw_returns200() throws Exception {
        WalletOperationRequest request = buildRequest(OperationType.WITHDRAW, new BigDecimal("50.00"));
        WalletResponse response = new WalletResponse(walletId, new BigDecimal("450.00"));

        when(walletService.processOperation(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(450.00));
    }

    @Test
    void postWallet_walletNotFound_returns404() throws Exception {
        WalletOperationRequest request = buildRequest(OperationType.DEPOSIT, BigDecimal.TEN);
        when(walletService.processOperation(any())).thenThrow(new WalletNotFoundException(walletId));

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("WALLET_NOT_FOUND"));
    }

    @Test
    void postWallet_insufficientFunds_returns422() throws Exception {
        WalletOperationRequest request = buildRequest(OperationType.WITHDRAW, new BigDecimal("99999.00"));
        when(walletService.processOperation(any())).thenThrow(new InsufficientFundsException());

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void postWallet_missingWalletId_returns400() throws Exception {
        String body = """
                {
                    "operationType": "DEPOSIT",
                    "amount": 100.00
                }
                """;

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @Test
    void postWallet_invalidJson_returns400() throws Exception {
        String malformedJson = "{ invalid json }";

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(malformedJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_JSON"));
    }

    @Test
    void postWallet_invalidOperationType_returns400() throws Exception {
        String body = """
                {
                    "walletId": "%s",
                    "operationType": "INVALID_TYPE",
                    "amount": 100.00
                }
                """.formatted(walletId);

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void postWallet_negativeAmount_returns400() throws Exception {
        String body = """
                {
                    "walletId": "%s",
                    "operationType": "DEPOSIT",
                    "amount": -50.00
                }
                """.formatted(walletId);

        mockMvc.perform(post("/api/v1/wallet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    // ─── GET /api/v1/wallets/{walletId} ──────────────────────────────

    @Test
    void getBalance_returns200() throws Exception {
        WalletResponse response = new WalletResponse(walletId, new BigDecimal("500.00"));
        when(walletService.getBalance(walletId)).thenReturn(response);

        mockMvc.perform(get("/api/v1/wallets/{walletId}", walletId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value(walletId.toString()))
                .andExpect(jsonPath("$.balance").value(500.00));
    }

    @Test
    void getBalance_walletNotFound_returns404() throws Exception {
        when(walletService.getBalance(walletId)).thenThrow(new WalletNotFoundException(walletId));

        mockMvc.perform(get("/api/v1/wallets/{walletId}", walletId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("WALLET_NOT_FOUND"));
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
