# Event Ledger Agent Guide

Use this file for always-on repository guidance. For implementation details and endpoint examples, read [README.md](README.md). For architecture and workflow context before deeper changes, load [event-ledger-context](.github/skills/event-ledger-context/SKILL.md).

## Project shape

- Maven multi-module Spring Boot repo on Java 21.
- Modules: `account-service` on port `8081`, `event-gateway` on port `8080`.
- Services must remain isolated: separate H2 databases, synchronous HTTP only, no shared state.
- Docker is optional. Prefer local Maven workflows unless the user explicitly asks for containers.

## Behavioral constraints

- Preserve idempotency in both services using `eventId`.
- Keep the gateway write flow as: persist `PENDING` event, call account-service, mark `APPLIED` on success.
- If account-service is unavailable, keep the event record in gateway storage and return `503`.
- Gateway read endpoints for stored events must continue to work during account-service outages.
- Preserve trace propagation via `X-Trace-Id` and structured JSON logging in both services.
- Keep event ordering by `eventTimestamp`; balance correctness must remain independent of arrival order.

## Practical workflow

- Start from the owning module and validate with the narrowest relevant test before broad runs.
- For account-service changes, prefer module tests such as `mvn -pl account-service test`.
- For gateway changes, prefer module tests such as `mvn -pl event-gateway test`.
- Run `mvn test` before closing larger changes.
- Stop locally running services before broad test runs to avoid port and process conflicts.

## Environment pitfalls seen in this repo

- On this macOS setup, Maven may need unsandboxed execution because it writes to `~/.m2` and native temp locations.
- If Maven output shows Jansi temp-file issues, set `MAVEN_OPTS="-Djansi.tmpdir=$PWD/.tmp/jansi -Djansi.passthrough=true"` and create the directory first.
- If running `event-gateway` alone fails due to missing local artifacts, install modules first with `mvn -DskipTests install`.

## API and docs notes

- Gateway Swagger UI: `/event-gateway/swagger-ui.html`
- Gateway OpenAPI: `/event-gateway/v3/api-docs`
- Account Swagger UI: `/account-service/swagger-ui.html`
- Account OpenAPI: `/account-service/v3/api-docs`

## When changing customizations

- Keep chat customization files concise and link to workspace docs instead of copying them.
- Prefer updating this file for repo-wide rules and the skill file for task-specific architecture context.