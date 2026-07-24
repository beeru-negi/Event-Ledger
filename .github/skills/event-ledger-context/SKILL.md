---
name: event-ledger-context
description: "Use when modifying, extending, reviewing, or debugging the Event Ledger microservices; includes architecture, API contracts, persistence boundaries, resiliency behavior, tracing, tests, and local run commands for the gateway and account-service modules."
---

# Event Ledger Context

## Purpose

This workspace contains a Java 21 Spring Boot multi-module microservices project named Event Ledger.

- `event-gateway` is the public-facing API.
- `account-service` is the internal ledger service.
- Both services are independently runnable.
- Each service has its own in-memory H2 database.
- Services communicate synchronously over REST.

Use this skill before making future changes that affect service contracts, transaction flow, resiliency, observability, tests, or startup behavior.

## Modules

### Root

- Maven aggregator: `pom.xml`
- Standard full test command: `mvn test`

### Gateway

- Module path: `event-gateway`
- Main class: `event-gateway/src/main/java/com/eventledger/gateway/EventGatewayApplication.java`
- Default port: `8080`
- Local DB: H2 in-memory `eventdb`

### Account Service

- Module path: `account-service`
- Main class: `account-service/src/main/java/com/eventledger/account/AccountServiceApplication.java`
- Default port: `8081`
- Local DB: H2 in-memory `accountdb`

## Core Behavior

### Event submission

The main public write path is `POST /events` in the gateway.

Flow:

1. Validate the request.
2. Persist the event in the gateway database with status `PENDING` if it is new.
3. Call the account service to apply the transaction.
4. If the downstream call succeeds, mark the event `APPLIED`.
5. If the downstream call fails due to account-service unavailability, keep the event stored as `PENDING` and return `503`.

This behavior is implemented in:

- `event-gateway/src/main/java/com/eventledger/gateway/domain/EventLedgerService.java`

### Idempotency

- Gateway deduplicates by `eventId` in its own event store.
- Account service also deduplicates by `eventId` in its own transaction store.
- Dual deduplication makes gateway retries safe.

### Out-of-order events

- Event listings must be chronological by `eventTimestamp`.
- Balance correctness must not depend on arrival order.
- The account service computes balance as total credits minus total debits.

This behavior is implemented in:

- `event-gateway/src/main/java/com/eventledger/gateway/domain/EventRepository.java`
- `account-service/src/main/java/com/eventledger/account/domain/TransactionRepository.java`
- `account-service/src/main/java/com/eventledger/account/domain/AccountLedgerService.java`

## Public and Internal APIs

### Gateway endpoints

- `POST /events`
- `GET /events/{eventId}`
- `GET /events?account={accountId}`
- `GET /accounts/{accountId}/balance`
- `GET /accounts/{accountId}`
- `GET /health`

### Account-service endpoints

- `POST /accounts/{accountId}/transactions`
- `GET /accounts/{accountId}/balance`
- `GET /accounts/{accountId}`
- `GET /health`

## Tracing and Logging

- Trace header: `X-Trace-Id`
- Each service has a `TraceIdFilter` that reads or generates the trace ID, stores it in MDC, and echoes it in the response.
- Structured logs are JSON via `logback-spring.xml` in each module.
- Service name is embedded in log output.

Relevant files:

- `event-gateway/src/main/java/com/eventledger/gateway/infra/TraceIdFilter.java`
- `account-service/src/main/java/com/eventledger/account/infra/TraceIdFilter.java`
- `event-gateway/src/main/resources/logback-spring.xml`
- `account-service/src/main/resources/logback-spring.xml`

## Resiliency

The current resiliency choice is timeout plus retry with exponential backoff on gateway calls to the account service.

- Implemented with Resilience4j annotations in the gateway client.
- Failures surface as `503 Service Unavailable`.
- `GET /events/{id}` and `GET /events?account=...` continue to work during account-service outages because they depend only on gateway local storage.

Relevant files:

- `event-gateway/src/main/java/com/eventledger/gateway/client/AccountServiceClient.java`
- `event-gateway/src/main/resources/application.yml`

## Metrics and Health

- Gateway custom counters:
  - `gateway.events.accepted`
  - `gateway.events.account_service_failures`
- Account-service custom counter:
  - `account.transactions.applied`
- Both services expose `GET /health`.

## Test Strategy

Current tests cover:

- account-service idempotency and balance computation
- gateway request validation
- gateway resiliency behavior when account-service fails
- trace propagation from gateway to downstream service
- full integration path from gateway to a live account-service instance

Key test files:

- `account-service/src/test/java/com/eventledger/account/AccountControllerTest.java`
- `event-gateway/src/test/java/com/eventledger/gateway/EventControllerValidationTest.java`
- `event-gateway/src/test/java/com/eventledger/gateway/TraceAndResiliencyTest.java`
- `event-gateway/src/test/java/com/eventledger/gateway/integration/GatewayToAccountIntegrationTest.java`

## Local Run Commands

Use local Maven startup if Docker is not desired.

On this macOS environment, Maven may require unsandboxed execution because it writes to `~/.m2` and temp locations. If Jansi temp-file creation fails, create `.tmp/jansi` in the repo and set `MAVEN_OPTS="-Djansi.tmpdir=$PWD/.tmp/jansi -Djansi.passthrough=true"` before running Maven.

Account service:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="/opt/homebrew/opt/openjdk@21/bin:/opt/homebrew/bin:$PATH"
mvn -pl account-service spring-boot:run
```

Gateway:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="/opt/homebrew/opt/openjdk@21/bin:/opt/homebrew/bin:$PATH"
mvn -pl event-gateway spring-boot:run
```

Run all tests:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="/opt/homebrew/opt/openjdk@21/bin:/opt/homebrew/bin:$PATH"
mvn test
```

Stop locally running services before full test runs so bootstrapped server tests do not collide with already-bound processes.

## OpenAPI Endpoints

Gateway:

- Swagger UI: `http://localhost:8080/event-gateway/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/event-gateway/v3/api-docs`

Account service:

- Swagger UI: `http://localhost:8081/account-service/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8081/account-service/v3/api-docs`

## Docker Position

- `docker-compose.yml` exists only as an optional convenience.
- Docker is not required for development or testing.
- For security-sensitive environments, prefer local Maven execution.

## Change Guidance

When modifying this project, preserve these boundaries unless explicitly changing architecture:

- Do not share state or databases between services.
- Keep idempotency enforced independently in both services.
- Keep trace propagation on every gateway-to-account-service HTTP call.
- Keep graceful degradation for event reads when account-service is unavailable.
- Keep the gateway event lifecycle `PENDING -> APPLIED` and preserve the no-rollback behavior for account-service unavailability.
- Validate changes with focused tests first, then `mvn test`.