package com.eventledger.account.domain;

import java.math.BigDecimal;

public record AccountBalanceResponse(
        String accountId,
        BigDecimal balance,
        String currency,
        long transactionCount
) {
}