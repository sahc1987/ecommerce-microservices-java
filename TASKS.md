# TASKS.md

## Milestone 0: Repo skeleton (PR #2, `chore/skeleton`)

No business logic. Everything later services need.

- [ ] Maven wrapper + parent `pom.xml` (Java 21, Spring Boot 3.4 BOM, Spotless, Checkstyle, Error Prone, JaCoCo 80% gate on `domain` + `application`)
- [ ] `common/common-web`: ProblemDetail `@RestControllerAdvice`, `DomainException` with `code`, pagination response record
- [ ] `common/common-security`: read `X-User-Id` / `X-User-Roles` into a `CurrentUser`, method-security helpers
- [ ] `common/common-events`: empty module + JSON schema snapshot test harness
- [ ] `infra/docker-compose.yml`: Postgres 16 (init script creates one schema + user per service), Kafka KRaft, Redis 7, Mailpit, Zipkin, Prometheus, Grafana
- [ ] `Makefile` with the commands in AGENTS.md (targets for not-yet-built parts print "not available yet")
- [ ] `.env.example`, `.gitignore` (incl. `.env`, `REVIEW.md`)
- [ ] GitHub Actions PR workflow: lint, `./mvnw verify`, Dependency-Check, Dependabot config
- [ ] PR template with the self-review checklist
- [ ] Root README: purpose, architecture diagram, progress table
- [ ] Manual on GitHub (Saúl): protect `main`, require CI green, squash merge only

Done when: `make up` starts the infra, `make lint` and `make test` pass on the empty build, CI green on the PR.

## Milestone 1: User Service (PR #3, `feat/user-service`)

Endpoints (`/api/v1`):
- [ ] `POST /auth/register` (customer), `POST /auth/verify-email`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`
- [ ] `GET /users/me`, `PATCH /users/me`, `DELETE /users/me` (soft delete + anonymize)
- [ ] `POST /sellers/apply`, `GET /admin/sellers?status=PENDING`, `POST /admin/sellers/{id}/approve|suspend`
- [ ] `GET /admin/users` (paginated), `PATCH /admin/users/{id}/roles`
- [ ] Admin TOTP: `POST /auth/2fa/enroll`, `POST /auth/2fa/confirm`, login step requiring TOTP for admins
- [ ] `GET /.well-known/jwks.json`

Internals:
- [ ] Flyway `V1__init.sql`: users, user_roles, seller_profiles, refresh_tokens, email_verification_tokens, outbox_events, processed_messages
- [ ] RS256 JWT issuing (15 min) with `kid`; refresh token rotation + family revoke on reuse
- [ ] bcrypt 12, 10-char minimum, breached-password list check
- [ ] Lockout 5 fails / 15 min
- [ ] Outbox relay publishing `user.registered`, `seller.approved`
- [ ] Verification token sent via `user.registered` event (notification-service emails it later). Until notification-service exists, the `dev` profile only returns the token in the register response; never logged
- [ ] Seed profile: 1 admin, 3 approved sellers, 5 customers (pre-verified)
- [ ] Micrometer metrics + tracing, JSON logs with audit events
- [ ] OpenAPI annotations, service README, `.env.example` updated

Tests:
- [ ] Unit: password policy, lockout, token rotation and reuse detection, role changes, TOTP verify
- [ ] Integration (Testcontainers Postgres + Kafka): register to verify to login to refresh flow, outbox publishes once, authz matrix (customer/seller/admin allowed + denied), validation 400s
- [ ] Coverage gate 80%

Done when: all checkboxes, CI green, `/ponytail` run, review findings fixed, tested by hand with Postman/Swagger.

## Milestone 2: Gateway (PR #4, `feat/gateway`)

Built right after the User Service so every later service sits behind it.
- [ ] Routes, JWKS validation, header stripping and injection, Redis rate limits, CORS, security headers, aggregated Swagger UI

## Next

Product → Inventory → Cart → Order → Payment → Notification (per PRD build order).
