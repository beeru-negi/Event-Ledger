package com.eventledger.account.domain;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionSummary(
        String eventId,
        TransactionType type,
        BigDecimal amount,
        String currency,
        Instant eventTimestamp
) {
}