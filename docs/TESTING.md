# Testing

Status: Complete

## Test levels

| Level | Scope | Real dependencies? |
|---|---|---|
| Unit | Domain and application classes in isolation | No. Mocks/fakes only (Mockito, in-memory fakes) |
| Integration | One service with its real Postgres, Kafka, Redis | Yes, via Testcontainers (throwaway, per test class, reused across a module run) |
| Contract | Shape of Kafka events/commands and inter-service REST DTOs | No; JSON schema snapshots of `common-events` records |
| API (black-box) | All services through the gateway on the full Docker Compose stack | Yes |
| E2E | Browser flows on the full stack | Yes |
| Resilience / chaos | Saga behavior when services fail mid-flow | Yes (Testcontainers stop/pause) |
| Load | Oversell gate and latency under concurrency | Yes (compose stack or prod-like EC2) |
| Frontend unit | Components and hooks | No; MSW mocks the gateway |

## Tools per level

| Level | Tools |
|---|---|
| Unit | JUnit 5, AssertJ, Mockito |
| Integration | Spring Boot Test, Testcontainers (PostgreSQL 16, Kafka KRaft, Redis 7), Awaitility for async assertions, WireMock for Stripe API |
| Contract | JSON schema generated from records + snapshot comparison test in `common-events` |
| API | REST Assured |
| E2E | Playwright (TypeScript) + @axe-core/playwright |
| Chaos | Testcontainers + Awaitility inside order-service integration suite |
| Load | k6 (scripts in `load-tests/`) |
| Frontend unit | Vitest, React Testing Library, MSW |
| Coverage | JaCoCo (Java), Vitest coverage (frontend, report only) |

## What must always be tested

- **Checkout saga**: happy path; inventory shortage; payment failure; payment timeout; inventory service down (circuit open); duplicate command delivery; reservation TTL expiry. Each asserts final order status, stock levels and payment state.
- **Oversell**: concurrent reservations never exceed available stock (integration test with parallel threads + k6 gate).
- **Idempotency**: duplicate `POST /orders` with same key returns the same order; duplicate Kafka messages processed once; duplicate Stripe webhooks ignored.
- **Outbox**: event published only if the DB transaction commits; relay retries after Kafka outage.
- **Security**: every endpoint's role rules (allowed and denied); ownership checks (seller A cannot touch seller B's products or orders, returns 404); JWT expiry and tampering; refresh token rotation and reuse detection; lockout; rate limit returns 429.
- **Validation**: every request DTO rejects invalid input with ProblemDetail 400 and field errors.
- **Money**: totals, per-seller splits, commission and refund ledger math with `BigDecimal` edge cases.
- **Migrations**: every service starts on an empty DB and Flyway applies cleanly.
- **Notification retries**: 3 failures land in DLT.
- **Frontend**: saga status panel states, cart behavior, form errors, loading/error states, a11y (axe) on every E2E page.

Key E2E flows (Playwright):
1. Register, verify (Mailpit), login, logout.
2. Search with filters and pagination.
3. Guest cart → login → cart merge.
4. Multi-seller checkout with Stripe test card, saga panel reaches done.
5. Checkout with Stripe decline card, saga panel shows compensation.
6. Seller adds product and stock, marks child order shipped.
7. Customer requests refund, admin approves, ledger updated.

## Coverage target

- **80% line coverage on `domain` and `application` packages** per service, enforced by JaCoCo in CI (build fails below).
- Controllers, config and generated code excluded from the gate (covered by integration/API tests instead).
- Frontend coverage reported, not gated.
- Coverage is a floor, not the goal: every bug fix starts with a failing test.

## Test data and fixtures

- **Builders** per aggregate in each service's `src/test/.../fixtures` (`aProduct().withSeller(id).withStock(2).build()`); no shared mutable static data.
- **SQL fixtures** for integration tests (`src/test/resources/sql/*.sql`) loaded with `@Sql`, cleaned per test.
- E2E, API and load tests use the `seed` profile data (DATABASE.md) plus data created by the test itself with unique emails/SKUs.
- Stripe: test mode keys and documented test cards (success `4242...`, decline `4000 0000 0000 0002`); WireMock in integration tests.
- Email: Mailpit API to read verification and order emails in E2E.
- No production data in any test, ever.

## CI pipeline and when tests run

| Trigger | Runs |
|---|---|
| Every PR | Spotless check, Checkstyle, Error Prone, ESLint/Prettier, unit, integration (Testcontainers), contract, JaCoCo gate, frontend Vitest, OWASP Dependency-Check, Docker build + Trivy |
| Merge to `main` | All of the above + full compose stack in CI: REST Assured suite + Playwright E2E; then build/push images to GHCR and deploy to EC2 |
| Nightly (scheduled, 02:00 ET) and before a release tag | k6 oversell/load test + chaos suite against the compose stack |
| Locally | `./mvnw verify` (unit + integration), `npm test` in frontend, `make e2e` for the full stack |

Target PR pipeline time: under 10 minutes (Maven build cache, Testcontainers reuse, modules in parallel via matrix).

## Definition of done for tests

A change is done when:
- New or changed behavior has unit tests; anything touching DB, Kafka or Redis also has an integration test.
- Bug fixes include a test that failed before the fix.
- Event or DTO contract changes update the schema snapshot intentionally (reviewed in the PR).
- All PR pipeline checks are green and the JaCoCo gate passes.
- Touched E2E flows still pass on main.
- No flaky tests: a test that fails intermittently is fixed or quarantined with an issue the same day.
- Tested by hand locally before merge.
