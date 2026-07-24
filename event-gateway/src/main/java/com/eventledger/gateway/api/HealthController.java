package com.eventledger.gateway.api;

import com.eventledger.gateway.config.AccountServiceProperties;
import com.eventledger.gateway.domain.EventLedgerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    private final EventLedgerService eventLedgerService;
    private final AccountServiceProperties accountServiceProperties;

    public HealthController(EventLedgerService eventLedgerService, AccountServiceProperties accountServiceProperties) {
        this.eventLedgerService = eventLedgerService;
        this.accountServiceProperties = accountServiceProperties;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "service", "event-gateway",
                "status", "UP",
                "database", "UP",
                "eventCount", eventLedgerService.totalEvents(),
                "accountServiceBaseUrl", accountServiceProperties.baseUrl()
        );
    }
}