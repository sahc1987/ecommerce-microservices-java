# Database

Status: Complete

## Engine and hosting

- PostgreSQL 16, one container on the prod EC2 and in dev Docker Compose.
- One schema and one DB user per service (`user_svc`, `product_svc`, `inventory_svc`, `order_svc`, `payment_svc`, `notification_svc`). Each user has rights only on its own schema; no service reads another service's tables.
- Cart lives in Redis (key `cart:{userId|guestId}`, TTL 30 days for guests) with a snapshot table in `order_svc` at checkout.
- Data volume on a dedicated EBS volume.

## ORM / query layer

- Spring Data JPA (Hibernate 6) for normal CRUD.
- Native SQL for: full-text search (product), atomic stock reservation (inventory), outbox polling (`FOR UPDATE SKIP LOCKED`).
- `spring.jpa.open-in-view=false`; fetch joins or projections to avoid N+1; `ddl-auto=validate`.
- Optimistic locking (`@Version`) on aggregates that are updated concurrently (stock, orders, carts snapshot, payments).

## Entities with key fields

All IDs are UUID v7. All tables have `created_at`, `updated_at` (timestamptz). Money is `NUMERIC(12,2)` plus `currency CHAR(3)` (USD in v1).

**user_svc**
- `users`: id, email (unique, lowercased), password_hash (bcrypt), full_name, status (PENDING_VERIFICATION, ACTIVE, DISABLED), email_verified_at, failed_login_count, locked_until, totp_secret_encrypted (admins), totp_enabled, deleted_at
- `email_verification_tokens`: id, user_id, token_hash, expires_at, used_at
- `user_roles`: user_id, role (CUSTOMER, SELLER, ADMIN)
- `seller_profiles`: id, user_id, store_name (unique), status (PENDING, APPROVED, SUSPENDED), approved_at
- `refresh_tokens`: id, user_id, token_hash, family_id, expires_at, revoked_at

**product_svc**
- `categories`: id, name, slug (unique), parent_id
- `products`: id, seller_id, category_id, name, slug, description, status (DRAFT, ACTIVE, ARCHIVED), search_vector (tsvector, generated), deleted_at
- `product_variants`: id, product_id, sku (unique), attributes (jsonb, e.g. size/color), price, currency, deleted_at

**inventory_svc**
- `stock_items`: sku (PK), seller_id, on_hand, reserved, low_stock_threshold, version
- `reservations`: id, order_id, sku, quantity, status (ACTIVE, COMMITTED, RELEASED, EXPIRED), expires_at
- `stock_movements`: id, sku, delta, reason (RESTOCK, RESERVE, RELEASE, COMMIT, ADJUST), reference_id

**order_svc**
- `orders`: id, customer_id, status (PENDING, RESERVING, PAYING, CONFIRMED, FAILED, CANCELLED), total, currency, idempotency_key (unique per customer), version
- `seller_orders` (child orders): id, order_id, seller_id, status (CONFIRMED, SHIPPED, DELIVERED, CANCELLED, REFUNDED), subtotal, tracking_number
- `order_items`: id, seller_order_id, sku, product_name, unit_price, quantity (price and name snapshotted)
- `saga_instances`: order_id, step, status, last_error, retries, deadline_at

**payment_svc**
- `payments`: id, order_id (unique), stripe_payment_intent_id (unique), amount, currency, status (PENDING, AUTHORIZED, CAPTURED, FAILED, REFUNDED, PARTIALLY_REFUNDED)
- `refunds`: id, payment_id, seller_order_id, amount, status, stripe_refund_id, approved_by
- `seller_ledger_entries`: id, seller_id, seller_order_id, type (SALE, COMMISSION, REFUND, PAYOUT_SIMULATED), amount (signed). Append-only.
- `stripe_webhook_events`: stripe_event_id (PK), type, received_at

**notification_svc**
- `email_log`: id, event_id, recipient, template, status (SENT, FAILED), attempts, last_error

**Every service with Kafka**
- `outbox_events`: id, aggregate_type, aggregate_id, event_type, payload (jsonb), created_at, published_at
- `processed_messages`: message_id (PK), consumer, processed_at

## Relationships

Cross-service references (e.g. `orders.customer_id`, `products.seller_id`) are IDs only, no foreign keys across schemas.

```mermaid
erDiagram
  USERS ||--o{ USER_ROLES : has
  USERS ||--o| SELLER_PROFILES : "may be"
  USERS ||--o{ REFRESH_TOKENS : owns
  CATEGORIES ||--o{ CATEGORIES : parent
  CATEGORIES ||--o{ PRODUCTS : groups
  PRODUCTS ||--|{ PRODUCT_VARIANTS : has
  STOCK_ITEMS ||--o{ RESERVATIONS : holds
  STOCK_ITEMS ||--o{ STOCK_MOVEMENTS : logs
  ORDERS ||--|{ SELLER_ORDERS : "split into"
  SELLER_ORDERS ||--|{ ORDER_ITEMS : contains
  ORDERS ||--|| SAGA_INSTANCES : tracks
  PAYMENTS ||--o{ REFUNDS : has
  SELLER_ORDERS ||--o{ SELLER_LEDGER_ENTRIES : generates
```

## Indexes and constraints

- `users.email` unique (lowercased); `seller_profiles.store_name` unique.
- `products`: GIN on `search_vector`; btree on `(category_id, status)`, `(seller_id, status)`; partial indexes `WHERE deleted_at IS NULL`.
- `product_variants.sku` unique; index on `(product_id)` and `price` for range filters.
- `stock_items`: `CHECK (on_hand >= 0 AND reserved >= 0 AND reserved <= on_hand)`.
- `reservations`: index `(status, expires_at)` for the expiry job; unique `(order_id, sku)`.
- `orders`: unique `(customer_id, idempotency_key)`; index `(customer_id, created_at DESC)`.
- `seller_orders`: index `(seller_id, status, created_at DESC)`.
- `payments.order_id` unique; `stripe_payment_intent_id` unique.
- `outbox_events`: partial index `WHERE published_at IS NULL`.
- Every list endpoint uses keyset or offset pagination backed by an index.

Stock reservation (no long locks):

```sql
UPDATE stock_items
SET reserved = reserved + :qty, version = version + 1
WHERE sku = :sku AND on_hand - reserved >= :qty;
-- 0 rows updated = insufficient stock
```

## Migrations strategy

- Flyway per service, `src/main/resources/db/migration/V{n}__{description}.sql`.
- Runs on service startup against that service's schema only.
- Forward-only; never edit an applied migration. Breaking changes use expand/contract over two releases.
- CI runs migrations against a fresh Postgres (Testcontainers) on every PR.
- Never touch prod data manually without asking first.

## Seed data

- Spring profile `seed` (on in dev, enabled on first prod boot only).
- 1 admin, 3 approved sellers, 5 customers, ~60 products across 6 categories with 1 to 4 variants each, stock levels including a few low-stock SKUs for demoing.
- Demo credentials documented in README (demo-only passwords).
- Idempotent: skips if data already present.

## Soft delete / audit trail

- Soft delete (`deleted_at`) on users, products, variants. Queries filter with `@SQLRestriction("deleted_at IS NULL")`.
- `created_at`, `updated_at`, `created_by`, `updated_by` on all mutable tables via JPA auditing.
- Append-only, never deleted or updated: orders' status history via events, `stock_movements`, `seller_ledger_entries`, `stripe_webhook_events`, `processed_messages`.
- `outbox_events` older than 7 days and published are purged by a scheduled job.

## Backups and retention

- Prod: nightly `pg_dump` (all schemas) to S3 at 21:30 before the scheduled EC2 stop.
- S3 lifecycle rule keeps 7 days.
- Restore procedure documented in `infra/aws/RESTORE.md` and tested once before v1.
- Dev: no backups; reseed with the `seed` profile.
