# Code Style

Status: Complete

## Language and strictness

**Backend**
- Java 21. Use records, sealed interfaces for event/command hierarchies, pattern matching, `var` only when the type is obvious.
- Compiler: `-Xlint:all -Werror`; Error Prone enabled.
- No Lombok. Records for DTOs, events and value objects; plain classes for JPA entities (explicit constructors, no public setters for invariants).
- Nullability: `Optional` only as a return type; never null collections (return empty).
- Money as `BigDecimal` with explicit scale 2 and `RoundingMode.HALF_EVEN`; never `double`.
- Time as `Instant` (UTC) in code and `timestamptz` in DB.

**Frontend**
- TypeScript `strict: true`, `noUncheckedIndexedAccess: true`. No `any`.

## Lint and format tools

| Area | Tools | Enforced |
|---|---|---|
| Java format | Spotless + google-java-format | `mvn spotless:check` in CI, `spotless:apply` locally |
| Java lint | Checkstyle (Google config, adjusted), Error Prone | Build fails on violations |
| Frontend | ESLint (typescript-eslint, react-hooks, jsx-a11y) + Prettier | CI |
| SQL migrations | Reviewed by hand; lowercase snake_case | PR checklist |
| Commits | commitlint (Conventional Commits) on PR title, since squash merge uses it | CI |

## Naming conventions

**Java**
- Packages: `com.saulhernandez.ecommerce.<service>.<layer>` (e.g. `...order.application`).
- Classes PascalCase, methods and fields camelCase, constants UPPER_SNAKE_CASE. File name = class name (Java requirement).
- Suffixes: `*Controller`, `*Service` (application use cases), `*Repository`, `*Mapper`, `*Request` / `*Response` (DTOs), `*Event` (facts, past tense: `OrderConfirmedEvent`), `*Command` (`ReserveInventoryCommand`), `*Exception`.
- Kafka topics: `<domain>.<event-or-command>` kebab-case, commands end in `.cmd` (`inventory.reserve.cmd`); DLT `<topic>.DLT`.
- REST: `/api/v1/<plural-noun>` kebab-case (`/api/v1/seller-orders`), JSON fields camelCase.
- DB: snake_case tables (plural) and columns.

**Frontend**
- Files and folders kebab-case (`product-row.tsx`), components PascalCase, hooks `useX`, variables and functions camelCase.

## Folder structure

Repo layout is in ARCHITECTURE.md. Inside each service:

```
src/main/java/com/saulhernandez/ecommerce/<service>/
├── api/                 # controllers, request/response records, API mappers
├── application/         # use-case services (business logic lives here)
├── domain/              # entities, value objects, domain rules, domain exceptions
├── infrastructure/
│   ├── persistence/     # JPA repositories, native queries
│   ├── messaging/       # Kafka producers, consumers, outbox relay
│   └── client/          # RestClient adapters with Resilience4j
└── config/
src/main/resources/db/migration/
src/test/java/...        # mirrors main
```

Frontend: `src/features/<feature>/` (components, hooks, api), `src/components/ui/` (shadcn), `src/lib/`, `src/i18n/`.

Rules: controllers and Kafka listeners are thin adapters that call application services. Domain classes never depend on `api` or `infrastructure`; dependencies point inward. Multi-step writes in one `@Transactional` application method.

## Error handling pattern

- RFC 9457 `ProblemDetail` for every error, via one `@RestControllerAdvice` in `common` (`common.web` package).
- Extra properties: `code` (stable, e.g. `INSUFFICIENT_STOCK`), `traceId`, `errors` (field validation list).
- Mapping: validation → 400, auth → 401, forbidden → 403, not found or not owned → 404, conflict/optimistic lock/duplicate idempotency key → 409, business rule → 422, rate limit → 429, downstream circuit open → 503, unknown → 500 (generic message, details only in logs).
- Domain exceptions extend a base `DomainException` with a `code`; no checked exceptions in application code.
- Never swallow exceptions; log once at the boundary with context, not at every layer.
- Kafka consumers: retryable vs non-retryable exceptions declared explicitly; non-retryable go straight to DLT.
- Frontend: TanStack Query errors mapped from `ProblemDetail.code` to user messages in `en.ts`; raw messages never shown.

## Commit convention

- Conventional Commits, English: `feat(order): add saga compensation for payment failure`.
- Types: feat, fix, refactor, test, docs, chore, ci, perf, build.
- Scope = service or area (`user`, `gateway`, `frontend`, `infra`, `docs`).
- One logical change per commit; squash merges produce one commit per PR.

## Branching and PR rules

- Trunk-based. `main` is protected and always deployable; deploys to prod on merge.
- Short-lived branches: `feat/<scope>-<short-name>`, `fix/...`, `chore/...`, `docs/...`.
- Squash merge only; branch deleted after merge.
- Required to merge: CI green (build, tests, lint, format, Dependency-Check, Trivy), PR template filled.
- PR template self-review checklist: tests added/updated, lint clean, security reviewed (authz, validation, secrets), performance (N+1, indexes), migrations forward-only, docs/OpenAPI updated, tested by hand locally.
- AI-written code is reviewed and understood line by line before merge.

## Comments and docs rules

- Comments explain why, never what.
- Javadoc on public types and methods in `common/*` modules only.
- springdoc OpenAPI annotations on every controller; Swagger UI aggregated at the gateway.
- Each service has a README: purpose, endpoints, topics produced/consumed, env vars.
- Root README: architecture diagram, saga diagram, how to run, demo credentials, progress table.
- Architecture decisions recorded as ADRs in `docs/adr/NNNN-title.md` (context, decision, consequences).
- Short functions that do one thing; as few dependencies as possible.
