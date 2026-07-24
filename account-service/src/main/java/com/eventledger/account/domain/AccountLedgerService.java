package com.eventledger.account.domain;

import java.math.BigDecimal;
import java.util.List;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@Service
public class AccountLedgerService {

    private final TransactionRepository transactionRepository;
    private final Counter appliedTransactionsCounter;

    public AccountLedgerService(TransactionRepository transactionRepository, MeterRegistry meterRegistry) {
        this.transactionRepository = transactionRepository;
        this.appliedTransactionsCounter = meterRegistry.counter("account.transactions.applied");
    }

    @Transactional
    public AccountTransactionResponse applyTransaction(String accountId, AccountTransactionRequest request) {
        TransactionEntity existing = transactionRepository.findByEventId(request.eventId()).orElse(null);
        if (existing != null) {
            return toTransactionResponse(existing, true, calculateBalance(existing.getAccountId()));
        }

        TransactionEntity saved = transactionRepository.saveAndFlush(new TransactionEntity(
                request.eventId(),
                accountId,
                request.type(),
                request.amount(),
                request.currency(),
                request.eventTimestamp(),
                currentTraceId()
        ));
        appliedTransactionsCounter.increment();
        return toTransactionResponse(saved, false, calculateBalance(accountId));
    }

    @Transactional(readOnly = true)
    public AccountBalanceResponse getBalance(String accountId) {
        List<TransactionEntity> recentTransactions = transactionRepository.findTop10ByAccountIdOrderByEventTimestampDescIdDesc(accountId);
        String currency = recentTransactions.isEmpty() ? null : recentTransactions.get(0).getCurrency();
        return new AccountBalanceResponse(accountId, calculateBalance(accountId), currency, transactionRepository.countByAccountId(accountId));
    }

    @Transactional(readOnly = true)
    public AccountDetailsResponse getAccount(String accountId) {
        List<TransactionEntity> recentTransactions = transactionRepository.findTop10ByAccountIdOrderByEventTimestampDescIdDesc(accountId);
        String currency = recentTransactions.isEmpty() ? null : recentTransactions.get(0).getCurrency();
        return new AccountDetailsResponse(
                accountId,
                currency,
                calculateBalance(accountId),
                transactionRepository.countByAccountId(accountId),
                recentTransactions.stream().map(this::toSummary).toList()
        );
    }

    @Transactional(readOnly = true)
    public BigDecimal calculateBalance(String accountId) {
        return transactionRepository.sumCredits(accountId).subtract(transactionRepository.sumDebits(accountId));
    }

    private AccountTransactionResponse toTransactionResponse(TransactionEntity entity, boolean duplicate, BigDecimal balance) {
        return new AccountTransactionResponse(
                entity.getEventId(),
                entity.getAccountId(),
                entity.getType(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getEventTimestamp(),
                balance,
                duplicate
        );
    }

    private TransactionSummary toSummary(TransactionEntity entity) {
        return new TransactionSummary(
                entity.getEventId(),
                entity.getType(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getEventTimestamp()
        );
    }

    private String currentTraceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? "missing-trace-id" : traceId;
    }
}