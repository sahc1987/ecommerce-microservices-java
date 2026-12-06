# PRD: Scalable E-Commerce Backend System

Status: Complete

## Problem

Recruiters and interviewers for Java backend roles want proof of distributed-systems skill, not tutorials. This project is a marketplace backend built as Java/Spring Boot microservices that shows, with running code and a live demo: event-driven communication over Kafka, a checkout saga with compensation, resilience patterns, caching, observability and cloud deployment.

## Target users and roles

| Role | What they do |
|---|---|
| Customer | Browses catalog, manages cart, checks out across multiple sellers, tracks orders, requests refunds |
| Seller | Onboards, manages own products and stock, sees and ships only own child orders, sees balance and commission ledger |
| Admin | Manages users and sellers, categories, platform commission, views all orders, approves refunds |

Secondary audience: recruiters and interviewers reading the README, Swagger docs and Grafana dashboards.

## Goals and success metrics

Primary metric for v1 done:
- Checkout saga survives failures: payment failure, inventory shortage and service timeouts each trigger correct compensation (stock released, payment refunded or voided, order marked FAILED/CANCELLED).
- Zero oversold stock in a concurrent load test (k6, 200 virtual users buying the same low-stock SKUs).

Supporting goals (tracked, not gating):
- Live demo on AWS within budget.
- Every service exposes Prometheus metrics; Grafana dashboard per service.

## MVP features (prioritized, in build order)

1. **User Service**: registration, login, JWT access + refresh tokens, roles (CUSTOMER, SELLER, ADMIN), seller onboarding, role-based authorization.
2. **Product Service**: catalog with categories, product variants (SKU, price), seller ownership, PostgreSQL full-text search, filtering (category, price range, seller), pagination on every list, Redis cache for reads.
3. **Inventory Service**: stock per SKU, reservations with TTL, stock updates, events on low stock.
4. **Cart Service**: add, remove, update quantity, persistence in Redis with durable backup, cart for guest and logged-in users, merge on login.
5. **Order Service**: order creation from cart, one parent order split into child orders per seller, validation, status lifecycle, order history, saga orchestration.
6. **Payment Service**: Stripe PaymentIntents in test mode, payment status via webhooks, failure handling, refund workflow, seller balance and commission ledger (payouts simulated).
7. **Notification Service**: Kafka consumers, email via AWS SES (Mailpit locally), retry with backoff, dead letter topics.

Cross-cutting (built alongside): API Gateway, circuit breakers, Redis caching, Docker, AWS deployment, CI/CD, Prometheus + Grafana.

Minimal web frontend (English): catalog, search, cart, checkout, order history, seller product/stock/order pages, admin basics.

## Out of scope (v1)

- Real money and real seller payouts (Stripe test mode only)
- Shipping carrier integration (sellers enter tracking numbers manually)
- Reviews, wishlists, coupons
- Mobile app
- Languages other than English
- SMS and in-app notifications
- OpenSearch/Elasticsearch

## Key user stories / flows

1. Customer registers, logs in, gets JWT; refresh rotates tokens.
2. Seller onboards, admin approves, seller creates products with variants and stock.
3. Customer searches "shoes" filtered by price, pages through cached results.
4. Customer adds items from two sellers to cart, logs in, guest cart merges.
5. **Checkout saga**: Order created PENDING → Inventory reserves stock → Payment authorizes → Order CONFIRMED, split into child orders per seller → Notification emails customer and sellers.
6. **Compensation**: payment fails → Inventory releases reservation → Order FAILED → customer emailed. Reservation TTL expires → stock released automatically.
7. Seller marks child order shipped with tracking number; customer is emailed.
8. Customer requests refund → admin approves → Payment refunds → seller ledger adjusted → emails sent.
9. Notification send fails 3 times → message goes to DLT, visible in Grafana and re-drivable.

## Constraints

- Platforms: backend services + minimal web frontend.
- Stack: Java 21, Spring Boot 4.1, Kafka, Redis, PostgreSQL, Docker, AWS (us-east-2).
- Deadline: v1 deployed by early April 2027 (16 weeks from Dec 2026).
- Budget: under $30/month AWS for the live demo.
- Language: English only.
- Solo developer, studying Java in parallel (30-day plan in progress).

## Risks

| Risk | Mitigation |
|---|---|
| Full spec + marketplace + frontend overruns 16 weeks | Strict build order; each service must be done (tests, docs, metrics) before the next starts |
| 7 services + Kafka + Redis + Postgres + Prometheus + Grafana exceed a $30 box's RAM | Tune JVM heap per service, single Postgres with one schema per service, single-node Kafka (KRaft); measure early in week 2 |
| Saga bugs cause overselling or orphaned payments | Idempotency keys, outbox pattern, reservation TTL, concurrent load test as v1 gate |
| Stripe webhooks unreachable locally | Stripe CLI forwarding in dev |
| Repo looks like a duplicate of the Node Ecommerce repo | README states the purpose: same domain, rebuilt as distributed Java system |
| Half-finished repo hurts portfolio | Each service shipped and documented independently; README shows progress table |
