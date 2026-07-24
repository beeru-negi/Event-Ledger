package com.eventledger.account.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountTransactionResponse(
        String eventId,
        String accountId,
        TransactionType type,
        BigDecimal amount,
        String currency,
        Instant eventTimestamp,
        BigDecimal balance,
        boolean duplicate
) {
}