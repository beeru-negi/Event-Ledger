package com.eventledger.account.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<TransactionEntity, Long> {

    Optional<TransactionEntity> findByEventId(String eventId);

    List<TransactionEntity> findTop10ByAccountIdOrderByEventTimestampDescIdDesc(String accountId);

    long countByAccountId(String accountId);

    @Query("select coalesce(sum(t.amount), 0) from TransactionEntity t where t.accountId = :accountId and t.type = com.eventledger.account.domain.TransactionType.CREDIT")
    BigDecimal sumCredits(@Param("accountId") String accountId);

    @Query("select coalesce(sum(t.amount), 0) from TransactionEntity t where t.accountId = :accountId and t.type = com.eventledger.account.domain.TransactionType.DEBIT")
    BigDecimal sumDebits(@Param("accountId") String accountId);
}