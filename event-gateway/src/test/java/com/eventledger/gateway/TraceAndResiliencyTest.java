package com.eventledger.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TraceAndResiliencyTest {

        private static final StubHttpServer STUB_HTTP_SERVER = StubHttpServer.start();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

        @BeforeEach
        void resetStubServer() {
                STUB_HTTP_SERVER.reset();
        }

    @AfterAll
    static void afterAll() throws IOException {
                STUB_HTTP_SERVER.stop();
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
                registry.add("account.service.base-url", STUB_HTTP_SERVER::baseUrl);
        registry.add("account.service.timeout", () -> "100ms");
        registry.add("resilience4j.retry.instances.account-service.wait-duration", () -> "10ms");
    }

    @Test
    void propagatesTraceIdToAccountService() throws Exception {
                STUB_HTTP_SERVER.enqueue(201, "{\"eventId\":\"evt-200\",\"accountId\":\"acct-7\",\"type\":\"CREDIT\",\"amount\":150.0,\"currency\":\"USD\",\"eventTimestamp\":\"2026-05-15T14:02:11Z\",\"balance\":150.0,\"duplicate\":false}");

        mockMvc.perform(post("/events")
                        .header("X-Trace-Id", "trace-123")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "eventId", "evt-200",
                                "accountId", "acct-7",
                                "type", "CREDIT",
                                "amount", 150.00,
                                "currency", "USD",
                                "eventTimestamp", "2026-05-15T14:02:11Z"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPLIED"));

        assertThat(STUB_HTTP_SERVER.lastTraceId()).isEqualTo("trace-123");
    }

    @Test
    void returns503AndKeepsEventQueryableWhenAccountServiceIsUnavailable() throws Exception {
        STUB_HTTP_SERVER.enqueue(503, "");
        STUB_HTTP_SERVER.enqueue(503, "");
        STUB_HTTP_SERVER.enqueue(503, "");
        STUB_HTTP_SERVER.enqueue(503, "");
        STUB_HTTP_SERVER.enqueue(503, "");
        STUB_HTTP_SERVER.enqueue(503, "");

        mockMvc.perform(post("/events")
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "eventId", "evt-201",
                                "accountId", "acct-8",
                                "type", "DEBIT",
                                "amount", 5.00,
                                "currency", "USD",
                                "eventTimestamp", "2026-05-15T15:02:11Z"
                        ))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Account Service unavailable after retries"));

        mockMvc.perform(get("/events/evt-201"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(get("/accounts/acct-8/balance"))
                .andExpect(status().isServiceUnavailable());
    }

        private record StubResponse(int status, String body) {
        }

        private static final class StubHttpServer {

                private final HttpServer server;
                private final Queue<StubResponse> responses = new ConcurrentLinkedQueue<>();
                private final AtomicReference<String> lastTraceId = new AtomicReference<>();

                private StubHttpServer(HttpServer server) {
                        this.server = server;
                        this.server.createContext("/", this::handle);
                        this.server.start();
                }

                static StubHttpServer start() {
                        try {
                                HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
                                return new StubHttpServer(server);
                        } catch (IOException exception) {
                                throw new IllegalStateException("Unable to start stub HTTP server", exception);
                        }
                }

                void enqueue(int status, String body) {
                        responses.add(new StubResponse(status, body));
                }

                void reset() {
                        responses.clear();
                        lastTraceId.set(null);
                }

                String baseUrl() {
                        return "http://localhost:" + server.getAddress().getPort();
                }

                String lastTraceId() {
                        return lastTraceId.get();
                }

                void stop() {
                        server.stop(0);
                }

                private void handle(HttpExchange exchange) throws IOException {
                        try (InputStream inputStream = exchange.getRequestBody()) {
                                inputStream.readAllBytes();
                        }

                        lastTraceId.set(exchange.getRequestHeaders().getFirst("X-Trace-Id"));
                        StubResponse response = responses.poll();
                        if (response == null) {
                                response = new StubResponse(503, "");
                        }

                        byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
                        if (!response.body().isBlank()) {
                                exchange.getResponseHeaders().add("Content-Type", "application/json");
                        }
                        exchange.sendResponseHeaders(response.status(), body.length);
                        try (OutputStream outputStream = exchange.getResponseBody()) {
                                outputStream.write(body);
                        }
                }
                }
}