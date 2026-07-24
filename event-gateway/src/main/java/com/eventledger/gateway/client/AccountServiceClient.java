package com.eventledger.gateway.client;

import com.eventledger.gateway.domain.EventEntity;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class AccountServiceClient {

    public static final String TRACE_HEADER = "X-Trace-Id";

    private final RestClient restClient;

    public AccountServiceClient(RestClient accountServiceRestClient) {
        this.restClient = accountServiceRestClient;
    }

    @Retry(name = "account-service", fallbackMethod = "applyTransactionFallback")
    public AccountTransactionResponse applyTransaction(EventEntity event, String traceId) {
        try {
            return restClient.post()
                    .uri("/accounts/{accountId}/transactions", event.getAccountId())
                    .header(TRACE_HEADER, traceId)
                    .body(new AccountTransactionRequest(
                            event.getEventId(),
                            event.getType(),
                            event.getAmount(),
                            event.getCurrency(),
                            event.getEventTimestamp()
                    ))
                    .retrieve()
                    .onStatus(HttpStatusCode::is5xxServerError, (request, response) -> {
                        throw new AccountServiceUnavailableException("Account Service returned " + response.getStatusCode());
                    })
                    .body(AccountTransactionResponse.class);
        } catch (ResourceAccessException exception) {
            throw new AccountServiceUnavailableException("Account Service timed out or is unreachable", exception);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()) {
                throw new AccountServiceUnavailableException("Account Service returned " + exception.getStatusCode(), exception);
            }
            throw exception;
        }
    }

    @Retry(name = "account-service", fallbackMethod = "getBalanceFallback")
    public AccountBalanceResponse getBalance(String accountId, String traceId) {
        try {
            return restClient.get()
                    .uri("/accounts/{accountId}/balance", accountId)
                    .header(TRACE_HEADER, traceId)
                    .retrieve()
                    .onStatus(HttpStatusCode::is5xxServerError, (request, response) -> {
                        throw new AccountServiceUnavailableException("Account Service returned " + response.getStatusCode());
                    })
                    .body(AccountBalanceResponse.class);
        } catch (ResourceAccessException exception) {
            throw new AccountServiceUnavailableException("Account Service timed out or is unreachable", exception);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()) {
                throw new AccountServiceUnavailableException("Account Service returned " + exception.getStatusCode(), exception);
            }
            throw exception;
        }
    }

    @Retry(name = "account-service", fallbackMethod = "getAccountFallback")
    public AccountDetailsResponse getAccount(String accountId, String traceId) {
        try {
            return restClient.get()
                    .uri("/accounts/{accountId}", accountId)
                    .header(TRACE_HEADER, traceId)
                    .retrieve()
                    .onStatus(HttpStatusCode::is5xxServerError, (request, response) -> {
                        throw new AccountServiceUnavailableException("Account Service returned " + response.getStatusCode());
                    })
                    .body(AccountDetailsResponse.class);
        } catch (ResourceAccessException exception) {
            throw new AccountServiceUnavailableException("Account Service timed out or is unreachable", exception);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()) {
                throw new AccountServiceUnavailableException("Account Service returned " + exception.getStatusCode(), exception);
            }
            throw exception;
        }
    }

    @SuppressWarnings("unused")
    private AccountTransactionResponse applyTransactionFallback(EventEntity event, String traceId, Exception exception) {
        throw new AccountServiceUnavailableException("Account Service unavailable after retries", exception);
    }

    @SuppressWarnings("unused")
    private AccountBalanceResponse getBalanceFallback(String accountId, String traceId, Exception exception) {
        throw new AccountServiceUnavailableException("Account Service unavailable after retries", exception);
    }

    @SuppressWarnings("unused")
    private AccountDetailsResponse getAccountFallback(String accountId, String traceId, Exception exception) {
        throw new AccountServiceUnavailableException("Account Service unavailable after retries", exception);
    }
}