package com.eventledger.account.api;

import com.eventledger.account.domain.AccountBalanceResponse;
import com.eventledger.account.domain.AccountDetailsResponse;
import com.eventledger.account.domain.AccountLedgerService;
import com.eventledger.account.domain.AccountTransactionRequest;
import com.eventledger.account.domain.AccountTransactionResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
public class AccountController {

    private final AccountLedgerService accountLedgerService;

    public AccountController(AccountLedgerService accountLedgerService) {
        this.accountLedgerService = accountLedgerService;
    }

    @PostMapping("/{accountId}/transactions")
    public ResponseEntity<AccountTransactionResponse> applyTransaction(@PathVariable String accountId,
                                                                       @Valid @RequestBody AccountTransactionRequest request) {
        AccountTransactionResponse response = accountLedgerService.applyTransaction(accountId, request);
        HttpStatus status = response.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/{accountId}/balance")
    public AccountBalanceResponse getBalance(@PathVariable String accountId) {
        return accountLedgerService.getBalance(accountId);
    }

    @GetMapping("/{accountId}")
    public AccountDetailsResponse getAccount(@PathVariable String accountId) {
        return accountLedgerService.getAccount(accountId);
    }
}