# Architecture

Status: Complete

## Platforms

- Backend: 7 Spring Boot microservices behind an API gateway.
- Web: minimal React SPA for Customer, Seller and Admin flows (English only).
- No mobile app in v1.

## Stack

| Layer | Choice |
|---|---|
| Language / runtime | Java 21 (virtual threads enabled) |
| Framework | Spring Boot 3.4, Spring Web, Spring Data JPA, Spring Security, Spring Kafka |
| Build | Maven multi-module |
| Gateway | Spring Cloud Gateway |
| Messaging | Apache Kafka (single node, KRaft mode) |
| Cache / cart store | Redis 7 |
| Database | PostgreSQL 16 (details in DATABASE.md) |
| Resilience | Resilience4j (circuit breaker, retry, timeout, bulkhead) |
| Sync HTTP between services | Spring RestClient with Resilience4j |
| API docs | springdoc-openapi (Swagger UI per service, aggregated at gateway) |
| Metrics | Micrometer + Prometheus + Grafana |
| Tracing | Micrometer Tracing + Zipkin |
| Email | AWS SES (prod), Mailpit (dev) |
| Payments | Stripe PaymentIntents, test mode |
| Frontend | React 18 + TypeScript + Vite + Tailwind |
| Containers | Docker, Docker Compose |
| CI/CD | GitHub Actions, images in GitHub Container Registry |

## Repo structure

Monorepo, Maven multi-module. GitHub: `sahc1987/ecommerce-microservices-java`.

```
ecommerce-microservices-java/
├── pom.xml                      # parent POM, dependency management
├── common/
│   ├── common-events/           # Kafka event/command records (shared contracts)
│   ├── common-web/              # error response shape, exception handlers, pagination
│   └── common-security/         # JWT header parsing, role checks
├── gateway/
├── services/
│   ├── user-service/
│   ├── product-service/
│   ├── inventory-service/
│   ├── cart-service/
│   ├── order-service/
│   ├── payment-service/
│   └── notification-service/
├── frontend/                    # React app
├── infra/
│   ├── docker-compose.yml       # full stack for dev
│   ├── docker-compose.prod.yml
│   ├── prometheus/
│   ├── grafana/                 # provisioned dashboards
│   └── aws/                     # EC2 setup scripts, start/stop schedule
├── load-tests/                  # k6 scripts
├── docs/                        # the 8 foundation docs
└── .github/workflows/
```

Each service follows the same internal layout: `api` (controllers, DTOs) → `application` (use cases, business logic) → `domain` (entities, rules) → `infrastructure` (JPA, Kafka, HTTP clients). Controllers stay thin.

## Hosting and environments

| Env | Where | Notes |
|---|---|---|
| dev | Docker Compose on the laptop | Full stack, Mailpit, Stripe CLI webhook forwarding |
| prod | One EC2 t4g.large (8 GB, ARM64), us-east-2 | Docker Compose, scheduled start/stop (~10 h/day) to stay under ~$25/mo |
| frontend prod | S3 + CloudFront | Static build |

No staging environment (budget). Images are built multi-arch (amd64 + arm64).

## Auth provider

User Service issues JWTs (RS256). Access token 15 min, refresh token 7 days with rotation. User Service publishes its public key at `/.well-known/jwks.json`. The gateway validates every token and forwards `X-User-Id` and `X-User-Roles`; services re-check roles with method security. Internal ports are not exposed outside the Docker network.

## External integrations and APIs

| Integration | Used by | Notes |
|---|---|---|
| Stripe (test mode) | payment-service | PaymentIntents, refunds, webhooks (signature verified) |
| AWS SES | notification-service | Sandbox until production access granted |
| GitHub Container Registry | CI/CD | Public images |

## Service responsibilities and communication

| Service | Owns | Publishes | Consumes |
|---|---|---|---|
| user | users, roles, seller profiles, refresh tokens | `user.registered`, `seller.approved` | none |
| product | products, variants, categories | `product.created`, `product.updated` | `seller.approved` |
| inventory | stock per SKU, reservations | `inventory.reserved`, `inventory.reservation-failed`, `inventory.released`, `stock.low` | `inventory.reserve.cmd`, `inventory.release.cmd`, `inventory.commit.cmd` |
| cart | carts (Redis) | `cart.checked-out` | `order.confirmed` (clear cart) |
| order | orders, child orders per seller, saga state | `order.*` status events, saga commands | inventory and payment replies |
| payment | payments, refunds, seller ledger | `payment.authorized`, `payment.failed`, `payment.refunded` | `payment.authorize.cmd`, `payment.refund.cmd` |
| notification | email log | none | order, payment, user events |

Rules:
- Commands and events go over Kafka. Every producer uses the transactional outbox (table in the same DB transaction, relay publishes to Kafka).
- Every consumer is idempotent (processed-message table keyed by event ID).
- Sync REST only for reads needed at request time (e.g. order-service reads current prices from product-service), always wrapped in a circuit breaker with a timeout.
- Failed consumption: 3 retries with exponential backoff, then `<topic>.DLT`.

## Checkout saga (orchestrated by order-service)

1. `POST /api/v1/orders` with idempotency key → order PENDING.
2. Send `inventory.reserve.cmd` → reply reserved or failed.
3. Send `payment.authorize.cmd` → reply authorized or failed.
4. Success: `inventory.commit.cmd`, order CONFIRMED, split into child orders per seller, `order.confirmed` emitted.
5. Failure at any step: compensations in reverse (`payment.refund.cmd` / void, `inventory.release.cmd`), order FAILED.
6. Timeouts: saga step timeout 30 s; reservation TTL 15 min as a safety net.

## Config and env vars

Spring profiles: `dev`, `prod`, `test`. Config via `application.yml` plus env vars; no Config Server. Secrets only via env vars from `.env` (dev, gitignored) and AWS SSM Parameter Store (prod).

| Var | Used by |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | each service (own schema and user) |
| `KAFKA_BOOTSTRAP_SERVERS` | all services |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | product, cart, gateway, user |
| `JWT_PRIVATE_KEY`, `JWT_PUBLIC_KEY` | user (private), gateway (public via JWKS) |
| `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET` | payment |
| `AWS_REGION`, `SES_FROM_ADDRESS` | notification |
| `ZIPKIN_ENDPOINT` | all |
| `PLATFORM_COMMISSION_PERCENT` | payment |

Service discovery: Docker DNS names (`http://product-service:8080`).

## Diagram

```mermaid
flowchart LR
  FE[React SPA<br/>S3 + CloudFront] --> GW[Spring Cloud Gateway<br/>JWT, rate limit]
  GW --> US[user-service]
  GW --> PS[product-service]
  GW --> CS[cart-service]
  GW --> OS[order-service<br/>saga orchestrator]
  GW --> PY[payment-service]
  GW --> IS[inventory-service]
  OS -- REST + CB --> PS
  OS <--> K[(Kafka)]
  IS <--> K
  PY <--> K
  CS <--> K
  NS[notification-service] --> K
  US --> K
  PS --> K
  PS --- R[(Redis)]
  CS --- R
  GW --- R
  US & PS & IS & OS & PY & NS --- DB[(PostgreSQL<br/>schema per service)]
  PY -- webhooks --> ST[Stripe test]
  NS --> SES[AWS SES]
  ALL[all services] -.metrics.-> PR[Prometheus] --> GF[Grafana]
  ALL -.traces.-> ZK[Zipkin]
```

## Key decisions with reasons

| Decision | Reason |
|---|---|
| Orchestrated saga in order-service | Explicit state machine is easier to debug, test and explain in interviews than choreography |
| Transactional outbox | Avoids dual-write bugs between DB and Kafka |
| Kafka for commands/events, REST only for sync reads | Shows both patterns; keeps the checkout path resilient |
| Monorepo multi-module | Solo developer, shared contracts, one README for recruiters |
| No Eureka / Config Server | Saves ~1 GB RAM on an 8 GB box; Docker DNS is enough |
| Gateway validates JWT, User Service issues it | Keeps auth logic in code (shows Spring Security skill), no Keycloak RAM cost |
| One EC2 with Docker Compose, scheduled start/stop | Fits the ~$25/mo budget while staying a real AWS deployment |
| Postgres full-text instead of OpenSearch | No extra infra; Redis cache covers read performance |
| Zipkin tracing | Lets one checkout be traced across 5 services |
| GitHub Actions (exception to default no-CI rule) | CI/CD is an explicit spec requirement |
