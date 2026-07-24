package com.eventledger.gateway.api;

import com.eventledger.gateway.client.AccountBalanceResponse;
import com.eventledger.gateway.client.AccountDetailsResponse;
import com.eventledger.gateway.client.AccountServiceClient;
import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
public class AccountQueryController {

    private final AccountServiceClient accountServiceClient;

    public AccountQueryController(AccountServiceClient accountServiceClient) {
        this.accountServiceClient = accountServiceClient;
    }

    @GetMapping("/{accountId}/balance")
    public AccountBalanceResponse getBalance(@PathVariable String accountId) {
        return accountServiceClient.getBalance(accountId, MDC.get("traceId"));
    }

    @GetMapping("/{accountId}")
    public AccountDetailsResponse getAccount(@PathVariable String accountId) {
        return accountServiceClient.getAccount(accountId, MDC.get("traceId"));
    }
}