# AGENTS.md

Status: Complete

## Project summary

Marketplace e-commerce backend (Customer, Seller, Admin) built as 7 Java 21 / Spring Boot 3.4 microservices behind Spring Cloud Gateway, with Kafka, Redis and PostgreSQL, plus a minimal React frontend.
The core of the project is an orchestrated checkout saga (order → inventory → payment) with outbox, idempotent consumers, DLTs and Resilience4j.
Portfolio project: v1 is done when the saga survives failures with zero oversold stock under load, deployed on one EC2 in us-east-2.

## Commands

All commands go through the root `Makefile`.

| Command | Does |
|---|---|
| `make install` | `mvn -q install -DskipTests` (+ `npm ci` once `frontend/` exists) |
| `make up` | Full dev stack via `docker compose -f infra/docker-compose.yml up -d` (Postgres, Kafka, Redis, Mailpit, Zipkin, Prometheus, Grafana, all services) |
| `make down` | Stop the dev stack |
| `make dev-<service>` | Run one service locally with the `dev` profile against the compose infra |
| `make frontend` | `npm run dev` in `frontend/` |
| `make build` | `mvn verify -DskipTests` (+ frontend build and Docker images later) |
| `make test` | Format check, unit + integration tests, coverage gate (`mvn verify`) |
| `make test-<service>` | `mvn verify -pl services/<service> -am` |
| `make lint` | `spotless:check` + compile with Error Prone (ESLint/Prettier once frontend exists) |
| `make format` | `spotless:apply` |
| `make api-test` | REST Assured suite against the running stack |
| `make e2e` | Playwright against the running stack |
| `make load` | k6 oversell/load test |
| `make chaos` | Saga chaos suite |
| `make seed` | Restart services with the `seed` profile |

## Project map

```
pom.xml                 parent POM
common/                 shared code: ProblemDetail error handler (events, pagination, security helpers added when first needed)
gateway/                Spring Cloud Gateway: JWT validation, rate limits, routing
services/               user, product, inventory, cart, order (saga orchestrator), payment, notification
frontend/               React 18 + TS + Vite + Tailwind + shadcn/ui
infra/                  docker-compose (dev, prod), prometheus, grafana dashboards, aws scripts
load-tests/             k6 scripts
docs/                   PRD, ARCHITECTURE, DATABASE, SECURITY, DESIGN_SYSTEM, CODE_STYLE, TESTING, adr/, RUNBOOK
TASKS.md                project-manager agent's task list
REVIEW.md               reviewer findings (gitignored)
```

Service internals: `api` → `application` → `domain` ← `infrastructure`. Business logic only in `application` and `domain`.

## Rules (from the other 7 docs)

**Product** ([PRD](docs/PRD.md))
- Build services in order: user → product → inventory → cart → order → payment → notification. Finish one (tests, docs, metrics) before starting the next.
- Respect out of scope: no real payments, carriers, reviews/wishlists/coupons, mobile, non-English UI.

**Architecture** ([ARCHITECTURE](docs/ARCHITECTURE.md))
- Commands/events over Kafka via transactional outbox; every consumer idempotent; 3 retries then `<topic>.DLT`.
- Sync REST only for request-time reads, always with Resilience4j timeout + circuit breaker.
- Saga is orchestrated in order-service; compensations run in reverse.
- No Eureka or Config Server; config by env vars and Spring profiles.

**Database** ([DATABASE](docs/DATABASE.md))
- One schema per service; never query another service's schema; cross-service references are IDs only.
- Flyway forward-only; UUID v7 keys; `BigDecimal` money; `timestamptz`.
- Stock reservation via atomic conditional UPDATE; `@Version` on concurrently updated aggregates.
- No N+1: fetch joins or projections; `open-in-view=false`.

**Security** ([SECURITY](docs/SECURITY.md))
- Validate every input; check ownership in the application layer; unowned resources return 404.
- Never log passwords, tokens, secrets, TOTP data or unmasked emails.
- No secrets in code or commits; `.env.example` only.
- Card data never reaches the backend (Stripe Elements).

**Design** ([DESIGN_SYSTEM](docs/DESIGN_SYSTEM.md))
- Use tokens and shadcn components; WCAG 2.2 AA; every data view has loading and error states; saga status panel on checkout and order detail.

**Code style** ([CODE_STYLE](docs/CODE_STYLE.md))
- Java 21, no Lombok, records for DTOs/events, manual mappers, ProblemDetail errors with stable codes.
- Conventional Commits; branches `feat/<scope>-<name>`; squash merge; protected main.
- Comments only for why; OpenAPI annotations on controllers; ADR for architecture changes.

**Testing** ([TESTING](docs/TESTING.md))
- Unit tests use mocks only; integration tests use Testcontainers.
- Saga, oversell, idempotency and authz paths must always be tested.
- 80% line coverage on domain + application; bug fixes start with a failing test.

## Agent workflow

Run features with `/feature <description>`:
1. **Plan**: project-manager agent writes the plan in `TASKS.md`; wait for Saúl's OK.
2. **Build**: main session implements on a feature branch.
3. **Simplify**: run `/ponytail` after every code change.
4. **Review**: code-reviewer and ui-ux-reviewer in parallel (skip UI review if no frontend files changed); findings in `REVIEW.md`.
5. **Fix**: Critical and Should-fix items; list nitpicks.
6. **Verify**: `make lint` and `make test` green. Max 2 review rounds.

Saúl reviews all AI-written code; nothing is pushed that he hasn't understood.

## Do / Don't

**Do**
- Read the relevant doc in `docs/` before changing an area.
- Keep controllers and listeners thin.
- Add or update tests in the same change.
- Update OpenAPI, service README and `.env.example` when endpoints, topics or env vars change.
- Keep PRs to one service, unless the change is a cross-service contract.
- Prefer the simplest solution and the fewest dependencies.

**Don't**
- Don't edit an applied Flyway migration; add a new `V{n}` file.
- Don't change `common.events` contracts without updating schema snapshots and every consumer in the same PR.
- Don't touch `infra/aws/`, deploy workflows or prod secrets without asking first.
- Don't touch production data without asking.
- Don't add a dependency without a reason stated in the PR.
- Don't write code for features listed as out of scope.
- Don't disable tests, lint rules or the coverage gate to get green.

## Definition of done for any change

- Feature branch, Conventional Commit PR title, PR template checklist filled.
- `make lint` and `make test` pass locally; CI green.
- Tests cover the new behavior (see TESTING.md); coverage gate passes.
- Security checks done: authz, ownership, validation, no secrets, nothing sensitive logged.
- Performance checked: no N+1, indexes for new query filters.
- Docs updated: OpenAPI, service README, env vars, ADR if architecture changed.
- `/ponytail` run, reviews resolved.
- Tested by hand on the local stack.
