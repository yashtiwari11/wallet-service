package com.wallet.service;

import com.wallet.dto.WalletOperationRequest;
import com.wallet.model.OperationType;
import com.wallet.model.Wallet;
import com.wallet.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency test: simulates 50 simultaneous deposits and 50 simultaneous withdrawals
 * on the same wallet and verifies the final balance is exactly correct.
 *
 * NOTE: This test uses H2 in PostgreSQL compatibility mode for the CI pipeline.
 * H2 supports basic row-level locking but full pessimistic lock verification
 * should be run against a real PostgreSQL instance (docker-compose up).
 *
 * Expected result:
 *   Starting balance:  1000.00
 *   50 deposits x 10: +500.00
 *   50 withdrawals x5: -250.00
 *   Final balance:     1250.00
 */
@SpringBootTest
@ActiveProfiles("test")
class WalletConcurrencyTest {

    @Autowired
    private WalletService walletService;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private UUID walletId;

    @BeforeEach
    void setUp() {
        walletId = UUID.randomUUID();
        transactionTemplate.execute(status -> {
            Wallet wallet = new Wallet(walletId);
            wallet.setBalance(new BigDecimal("1000.00"));
            walletRepository.saveAndFlush(wallet);
            return null;
        });
    }

    @Test
    void concurrent_depositsAndWithdrawals_shouldProduceCorrectBalance() throws InterruptedException {
        int depositCount = 50;
        int withdrawCount = 50;
        int totalThreads = depositCount + withdrawCount;
        BigDecimal depositAmount = new BigDecimal("10.00");
        BigDecimal withdrawAmount = new BigDecimal("5.00");

        ExecutorService executor = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalThreads);
        AtomicInteger errors = new AtomicInteger(0);

        List<Callable<Void>> tasks = new ArrayList<>();

        for (int i = 0; i < depositCount; i++) {
            tasks.add(() -> {
                try {
                    startLatch.await();
                    WalletOperationRequest req = new WalletOperationRequest();
                    req.setWalletId(walletId);
                    req.setOperationType(OperationType.DEPOSIT);
                    req.setAmount(depositAmount);
                    walletService.processOperation(req);
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
                return null;
            });
        }

        for (int i = 0; i < withdrawCount; i++) {
            tasks.add(() -> {
                try {
                    startLatch.await();
                    WalletOperationRequest req = new WalletOperationRequest();
                    req.setWalletId(walletId);
                    req.setOperationType(OperationType.WITHDRAW);
                    req.setAmount(withdrawAmount);
                    walletService.processOperation(req);
                } catch (Exception e) {
                    errors.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
                return null;
            });
        }

        // Submit all tasks first, then fire simultaneously
        for (Callable<Void> task : tasks) {
            executor.submit(task);
        }
        startLatch.countDown();

        boolean completed = doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).as("All threads should complete within 30 seconds").isTrue();
        assertThat(errors.get()).as("No operations should fail with errors").isZero();

        // 1000 + (50 * 10) - (50 * 5) = 1250
        BigDecimal expectedBalance = new BigDecimal("1250.00");
        BigDecimal actualBalance = walletRepository.findById(walletId)
                .orElseThrow()
                .getBalance();

        assertThat(actualBalance)
                .as("Balance must be exactly correct — no lost updates")
                .isEqualByComparingTo(expectedBalance);
    }
}
