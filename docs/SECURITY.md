# Security

Status: Complete

## Authentication method

- Email + password, issued by user-service.
- Passwords: bcrypt cost 12, minimum 10 characters, checked against an offline breached-password list (top 100k) at signup and change.
- Email verification required on signup (token valid 24 h, stored hashed). Until SES production access is granted, seeded demo accounts are pre-verified.
- JWT access token: RS256, 15 min, claims `sub`, `roles`, `sellerId` (if seller), `jti`.
- Refresh token: opaque, 7 days, stored hashed, rotated on every use; reuse of an old token revokes the whole token family.
- Browser storage: access token in memory only; refresh token in `httpOnly; Secure; SameSite=Strict` cookie scoped to `/api/v1/auth/refresh`.
- Lockout: 5 failed logins locks the account for 15 min; also counted per IP at the gateway.
- Admins must enroll TOTP 2FA (RFC 6238); secret stored AES-GCM encrypted with a key from SSM.
- Gateway validates JWT signature and expiry via the JWKS endpoint, strips any incoming `X-User-*` headers, then sets them from the token.

## Roles and permissions matrix

| Action | Customer | Seller | Admin |
|---|---|---|---|
| Register / login / manage own profile | ✓ | ✓ | ✓ |
| Browse and search catalog | ✓ | ✓ | ✓ |
| Manage own cart, checkout | ✓ | | |
| View own orders, request refund | ✓ | | |
| Create/edit/archive own products and variants | | ✓ | ✓ (any) |
| Manage own stock | | ✓ | ✓ (any) |
| View and ship own seller orders | | ✓ | ✓ (any) |
| View own ledger and balance | | ✓ | ✓ (any) |
| Approve/suspend sellers | | | ✓ |
| Manage categories, commission % | | | ✓ |
| Approve refunds | | | ✓ |
| Manage users and roles | | | ✓ |

Ownership is enforced in the application layer (e.g. a seller can only update products where `seller_id` matches the token), not only by role. Unauthorized access to another user's resource returns 404 to avoid leaking existence.

## Sensitive data inventory and how it is protected

| Data | Where | Protection |
|---|---|---|
| Passwords | user_svc | bcrypt hash only |
| Refresh / verification tokens | user_svc | SHA-256 hash only |
| TOTP secrets | user_svc | AES-GCM encrypted, key in SSM |
| Email, name, shipping address | user_svc, order_svc | DB on encrypted EBS; never in logs; TLS in transit |
| Card data | Stripe only | Stripe Elements in frontend; backend sees PaymentIntent IDs only (PCI SAQ A) |
| Stripe secret and webhook secret | payment-service env | SSM Parameter Store (SecureString) |
| JWT private key | user-service env | SSM SecureString, rotated with key ID (`kid`) |
| Backups | S3 | SSE-S3 encryption, private bucket, 7-day lifecycle |

## Secrets management

- Never committed. `.env` in dev (gitignored, `.env.example` committed with dummy values).
- Prod: AWS SSM Parameter Store SecureString, loaded into the EC2 at container start via an instance role (no long-lived AWS keys on the box).
- GitHub Actions: repo secrets for SSH/SSM deploy only; GHCR via `GITHUB_TOKEN`.
- Key rotation steps documented in `docs/RUNBOOK.md` (JWT keys, Stripe keys, DB passwords).

## Input validation

- Every request DTO validated with Jakarta Bean Validation (`@Valid`, size limits, patterns, enums).
- Kafka event payloads validated on consume; invalid messages go straight to DLT.
- Request body limit 1 MB at the gateway.
- JPA parameter binding only; native queries use named parameters, never string concatenation.
- Stripe webhooks: signature verified, event ID deduplicated.
- Sorting and filter fields whitelisted.
- Product description rendered as plain text in the frontend (no HTML injection).
- CORS: only the CloudFront origin (and localhost in dev).
- Security headers at gateway: HSTS, `X-Content-Type-Options`, `Referrer-Policy`, CSP on the frontend.

## Rate limiting and abuse

Spring Cloud Gateway `RequestRateLimiter` backed by Redis (token bucket):

| Route | Limit |
|---|---|
| General, per IP | 100 req/min |
| `POST /auth/login`, `/auth/register`, per IP | 10 req/min |
| `POST /orders` (checkout), per user | 5 req/min |
| `POST /auth/refresh`, per IP | 30 req/min |

Plus: account lockout (above), idempotency keys on checkout, 429 with `Retry-After`.

## Logging and monitoring (what is never logged)

- Structured JSON logs (Logback + logstash encoder) with `traceId`, `spanId`, `service`, `userId` (ID only).
- Security audit events logged at INFO with `event=audit`: login success/failure, lockout, refresh reuse detected, role change, seller approval/suspension, refund approval, admin 2FA changes.
- Retained 14 days on the EC2 EBS volume (Docker log rotation).
- **Never logged:** passwords, tokens (access, refresh, verification), TOTP codes or secrets, Stripe keys, full request bodies on auth and payment routes, emails or addresses in plain text (masked: `s***@gmail.com`).
- Prometheus + Grafana alerts (email): service down > 2 min, 5xx rate > 5%, DLT messages > 0, saga failure rate spike, login failure spike.

## Dependency scanning

- Dependabot for Maven, npm, GitHub Actions and Docker base images (weekly).
- OWASP Dependency-Check in CI; build fails on CVSS >= 7.
- Trivy scan on every image before push to GHCR; fails on HIGH/CRITICAL with a fix available.
- Base images: Eclipse Temurin 21 JRE (Alpine or distroless), non-root user.

## Compliance needs

- PCI DSS: SAQ A scope via Stripe Elements and test mode only. No real cards.
- No real customer data in v1 (demo only). Privacy note in README and frontend footer.
- Account deletion endpoint soft-deletes and anonymizes PII (GDPR-style good practice, not a legal requirement here).

## Incident response basics

1. Grafana alert email arrives.
2. Follow `docs/RUNBOOK.md`: check Grafana dashboards, Zipkin trace of failing requests, `docker compose logs <service>`.
3. Suspected secret leak: rotate the secret in SSM (steps in runbook), restart affected services, revoke all refresh tokens if JWT key leaked.
4. Data issue: restore from latest S3 `pg_dump` (procedure in `infra/aws/RESTORE.md`).
5. Write a short postmortem in `docs/incidents/YYYY-MM-DD.md`.
