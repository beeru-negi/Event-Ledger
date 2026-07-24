package com.eventledger.account.api;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.eventledger.account.domain.TransactionRepository;

@RestController
public class HealthController {

    private final TransactionRepository transactionRepository;

    public HealthController(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "service", "account-service",
                "status", "UP",
                "database", "UP",
                "transactionCount", transactionRepository.count()
        );
    }
}