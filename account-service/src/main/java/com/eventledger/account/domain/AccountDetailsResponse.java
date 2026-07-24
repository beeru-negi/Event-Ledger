package com.eventledger.account.domain;

import java.math.BigDecimal;
import java.util.List;

public record AccountDetailsResponse(
        String accountId,
        String currency,
        BigDecimal balance,
        long transactionCount,
        List<TransactionSummary> recentTransactions
) {
}