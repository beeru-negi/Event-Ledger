# Event Ledger

Event Ledger is a Java 21 Spring Boot multi-module project with two independently runnable microservices:

- `event-gateway`: the public API that validates incoming events, stores them locally, enforces idempotency, and proxies account queries.
- `account-service`: the internal ledger service that applies transactions and computes balances from its own database.

## Architecture

The gateway and account service use separate in-memory H2 databases and communicate synchronously over HTTP.

- `POST /events` persists an event in the gateway as `PENDING`, then calls the account service.
- On success, the gateway marks the event `APPLIED`.
- If the account service is unavailable, the gateway returns `503 Service Unavailable` while keeping event reads available from local storage.
- The account service deduplicates by `eventId`, so gateway retries are safe.

## How The System Works

This implementation follows the original specification in these ways:

- The `event-gateway` is the public entry point for financial events.
- The `account-service` owns account balances and transaction history.
- The two services do not share a database or in-memory state.
- Each service uses its own in-memory H2 database.
- Communication between services is synchronous REST over HTTP.

### Event submission flow

1. A client sends `POST /events` to the gateway.
2. The gateway validates the payload.
3. The gateway checks whether `eventId` already exists.
4. If the event is new, the gateway stores it locally as `PENDING`.
5. The gateway calls the account service to apply the transaction.
6. If the account service succeeds, the gateway marks the event as `APPLIED`.
7. If the account service is unavailable, the gateway returns `503` and keeps the event stored locally so reads still work.

### Idempotency

- Duplicate submissions of the same `eventId` do not create duplicate events.
- Duplicate submissions do not change account balance a second time.
- Idempotency is enforced in both services using `eventId` as a unique key.

### Out-of-order events

- Events may arrive out of chronological order.
- Event listings are ordered by `eventTimestamp`.
- Balances remain correct because the account service computes balance as total credits minus total debits, independent of arrival order.

### Tracing and observability

- The gateway creates or accepts an `X-Trace-Id` header.
- The same trace ID is propagated to the account service.
- Both services log structured JSON including the trace ID and service name.
- Both services expose `GET /health`.
- Both services expose OpenAPI and Swagger UI endpoints.

### Resiliency and graceful degradation

- The gateway uses timeout plus retry with exponential backoff for calls to the account service.
- If the account service is down, `POST /events` returns `503 Service Unavailable`.
- Gateway read endpoints such as `GET /events/{eventId}` and `GET /events?account=...` still work because they depend only on the gateway database.
- Balance and account-detail queries fail clearly when the account service is unreachable.

## Design Notes

- Idempotency is enforced in both services using `eventId` as the unique key.
- Out-of-order arrival is handled by ordering event listings by `eventTimestamp`, while balances are computed as `sum(CREDIT) - sum(DEBIT)` and therefore do not depend on arrival order.
- Trace propagation uses the `X-Trace-Id` header. Each service writes the trace ID into MDC and emits structured JSON logs via Logstash Logback Encoder.
- A custom Micrometer counter is exposed in each service (`gateway.events.accepted`, `gateway.events.account_service_failures`, `account.transactions.applied`).
- The resiliency pattern is timeout plus retry with exponential backoff on gateway calls to the account service using Resilience4j. This keeps the failure mode simple and observable while avoiding hung requests.

## Endpoints

### Event Gateway

- `POST /events`
- `GET /events/{id}`
- `GET /events?account={accountId}`
- `GET /accounts/{accountId}/balance`
- `GET /accounts/{accountId}`
- `GET /health`
- `GET /event-gateway/swagger-ui.html`
- `GET /event-gateway/v3/api-docs`

### Account Service

- `POST /accounts/{accountId}/transactions`
- `GET /accounts/{accountId}/balance`
- `GET /accounts/{accountId}`
- `GET /health`
- `GET /account-service/swagger-ui.html`
- `GET /account-service/v3/api-docs`

## Prerequisites

- Java 21+
- Maven 3.9+

## Run Locally

This is the recommended way to run the application if you want to avoid Docker. It only requires Java 21 and Maven, and the two services communicate over `localhost`.

Set Java once in each terminal session if needed:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="/opt/homebrew/opt/openjdk@21/bin:/opt/homebrew/bin:$PATH"
```

### Step 1: Start account-service

Run:

```bash
mvn -pl account-service spring-boot:run
```

The account service starts on `http://localhost:8081`.

### Step 2: Start event-gateway

Open another terminal and run:

```bash
mvn -pl event-gateway spring-boot:run
```

The gateway listens on `http://localhost:8080` and the account service on `http://localhost:8081`.

### Step 3: Verify the services are running

Check account-service health:

```bash
curl http://localhost:8081/health
```

Check event-gateway health:

```bash
curl http://localhost:8080/health
```

Swagger endpoints after startup:

- Gateway UI: `http://localhost:8080/event-gateway/swagger-ui.html`
- Gateway OpenAPI JSON: `http://localhost:8080/event-gateway/v3/api-docs`
- Account service UI: `http://localhost:8081/account-service/swagger-ui.html`
- Account service OpenAPI JSON: `http://localhost:8081/account-service/v3/api-docs`

## Run With Docker Compose

Docker Compose is optional. It is included only as a convenience for environments where containerized startup is preferred.

```bash
docker compose up --build
```

## Run Tests

```bash
mvn test
```

Test coverage includes:

- account-service balance and idempotency behavior
- gateway validation
- gateway resiliency when the account service fails
- trace ID propagation on outbound gateway calls
- an integration test that boots a real account-service instance and exercises the full gateway-to-account flow

## Sample Requests For Testing

These examples let you manually test each endpoint in the current implementation.

### Event Gateway: `POST /events`

```bash
curl -X POST http://localhost:8080/events \
  -H 'Content-Type: application/json' \
  -H 'X-Trace-Id: demo-trace-001' \
  -d '{
    "eventId": "evt-001",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 150.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:02:11Z",
    "metadata": {
      "source": "mainframe-batch",
      "batchId": "B-9042"
    }
  }'
```

### Event Gateway: duplicate `POST /events`

Send the same request again. The event should not be applied twice.

```bash
curl -X POST http://localhost:8080/events \
  -H 'Content-Type: application/json' \
  -d '{
    "eventId": "evt-001",
    "accountId": "acct-123",
    "type": "CREDIT",
    "amount": 150.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:02:11Z"
  }'
```

### Event Gateway: out-of-order `POST /events`

Submit an older event after a newer one to confirm balance stays correct and listing remains chronological.

```bash
curl -X POST http://localhost:8080/events \
  -H 'Content-Type: application/json' \
  -d '{
    "eventId": "evt-000",
    "accountId": "acct-123",
    "type": "DEBIT",
    "amount": 25.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T13:00:00Z"
  }'
```

### Event Gateway: `GET /events/{eventId}`

```bash
curl http://localhost:8080/events/evt-001
```

### Event Gateway: `GET /events?account={accountId}`

```bash
curl "http://localhost:8080/events?account=acct-123"
```

### Event Gateway: `GET /accounts/{accountId}/balance`

This call goes through the gateway to the account service.

```bash
curl http://localhost:8080/accounts/acct-123/balance
```

### Event Gateway: `GET /accounts/{accountId}`

```bash
curl http://localhost:8080/accounts/acct-123
```

### Event Gateway: `GET /health`

```bash
curl http://localhost:8080/health
```

### Event Gateway: Swagger and OpenAPI

```bash
curl http://localhost:8080/event-gateway/v3/api-docs
```

Open in a browser:

```text
http://localhost:8080/event-gateway/swagger-ui.html
```

### Account Service: `POST /accounts/{accountId}/transactions`

This is the internal write API used by the gateway. You can still call it directly for testing.

```bash
curl -X POST http://localhost:8081/accounts/acct-direct/transactions \
  -H 'Content-Type: application/json' \
  -H 'X-Trace-Id: direct-trace-001' \
  -d '{
    "eventId": "evt-direct-001",
    "type": "CREDIT",
    "amount": 100.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T16:00:00Z"
  }'
```

### Account Service: `GET /accounts/{accountId}/balance`

```bash
curl http://localhost:8081/accounts/acct-direct/balance
```

### Account Service: `GET /accounts/{accountId}`

```bash
curl http://localhost:8081/accounts/acct-direct
```

### Account Service: `GET /health`

```bash
curl http://localhost:8081/health
```

### Account Service: Swagger and OpenAPI

```bash
curl http://localhost:8081/account-service/v3/api-docs
```

Open in a browser:

```text
http://localhost:8081/account-service/swagger-ui.html
```

## Expected Manual Test Outcomes

- The first `POST /events` should return a created event and eventually show status `APPLIED`.
- Reposting the same `eventId` should not create a second transaction.
- Posting an older debit after a newer credit should still produce a correct net balance.
- `GET /events?account=acct-123` should return events ordered by `eventTimestamp`.
- `GET /accounts/acct-123/balance` should reflect credits minus debits.
- If `account-service` is stopped, `POST /events` should return `503`, while existing gateway event reads should still work.