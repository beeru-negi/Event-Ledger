package com.eventledger.gateway.integration;

import com.eventledger.account.AccountServiceApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayToAccountIntegrationTest {

    private static final ConfigurableApplicationContext ACCOUNT_CONTEXT = new SpringApplicationBuilder(AccountServiceApplication.class)
            .properties(
                    "server.port=0",
                    "spring.datasource.url=jdbc:h2:mem:account-integration-db;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
            )
            .run();

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int gatewayPort;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("account.service.base-url", () -> "http://localhost:" + ACCOUNT_CONTEXT.getEnvironment().getProperty("local.server.port"));
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:gateway-integration-db;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
    }

    @AfterAll
    static void stopAccountService() {
        ACCOUNT_CONTEXT.close();
    }

    @Test
    void processesOutOfOrderEventsAndPreservesIdempotencyAcrossServices() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<Map<String, Object>> laterCredit = restTemplate.exchange(
                gatewayUrl("/events"),
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "eventId", "evt-301",
                        "accountId", "acct-42",
                        "type", "CREDIT",
                        "amount", 100.00,
                        "currency", "USD",
                        "eventTimestamp", "2026-05-15T14:02:11Z"
                ), headers),
                new ParameterizedTypeReference<>() {
                }
        );

        ResponseEntity<Map<String, Object>> earlierDebit = restTemplate.exchange(
                gatewayUrl("/events"),
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "eventId", "evt-300",
                        "accountId", "acct-42",
                        "type", "DEBIT",
                        "amount", 30.00,
                        "currency", "USD",
                        "eventTimestamp", "2026-05-15T13:02:11Z"
                ), headers),
                new ParameterizedTypeReference<>() {
                }
        );

        ResponseEntity<Map<String, Object>> duplicateCredit = restTemplate.exchange(
                gatewayUrl("/events"),
                HttpMethod.POST,
                new HttpEntity<>(Map.of(
                        "eventId", "evt-301",
                        "accountId", "acct-42",
                        "type", "CREDIT",
                        "amount", 100.00,
                        "currency", "USD",
                        "eventTimestamp", "2026-05-15T14:02:11Z"
                ), headers),
                new ParameterizedTypeReference<>() {
                }
        );

        ResponseEntity<List<Map<String, Object>>> events = restTemplate.exchange(
                gatewayUrl("/events?account=acct-42"),
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<>() {
                }
        );

        ResponseEntity<Map<String, Object>> balance = restTemplate.exchange(
                gatewayUrl("/accounts/acct-42/balance"),
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<>() {
                }
        );

        List<Map<String, Object>> eventBody = events.getBody();
        Map<String, Object> balanceBody = balance.getBody();

        assertThat(laterCredit.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(earlierDebit.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(duplicateCredit.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(eventBody).isNotNull().hasSize(2);
        assertThat(balanceBody).isNotNull();
        assertThat(eventBody.get(0).get("eventId")).isEqualTo("evt-300");
        assertThat(eventBody.get(1).get("eventId")).isEqualTo("evt-301");
        assertThat(new BigDecimal(balanceBody.get("balance").toString())).isEqualByComparingTo("70.0");
    }

    private String gatewayUrl(String path) {
        return "http://localhost:" + gatewayPort + path;
    }
}