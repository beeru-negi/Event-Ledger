package com.eventledger.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void appliesTransactionsIdempotentlyAndComputesBalance() throws Exception {
        Map<String, Object> credit = Map.of(
                "eventId", "evt-100",
                "type", "CREDIT",
                "amount", 100.00,
                "currency", "USD",
                "eventTimestamp", "2026-05-15T14:02:11Z"
        );
        Map<String, Object> debit = Map.of(
                "eventId", "evt-101",
                "type", "DEBIT",
                "amount", 30.00,
                "currency", "USD",
                "eventTimestamp", "2026-05-15T13:02:11Z"
        );

        mockMvc.perform(post("/accounts/acct-1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(credit)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(100.0));

        mockMvc.perform(post("/accounts/acct-1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(credit)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.balance").value(100.0));

        mockMvc.perform(post("/accounts/acct-1/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(debit)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balance").value(70.0));

        mockMvc.perform(get("/accounts/acct-1/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(70.0))
                .andExpect(jsonPath("$.transactionCount").value(2));
    }
}