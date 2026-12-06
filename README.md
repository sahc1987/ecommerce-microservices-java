# ecommerce-microservices-java

Marketplace e-commerce backend built as Java 21 / Spring Boot microservices with Kafka, Redis and PostgreSQL. Same domain as my Node.js [Ecommerce](https://github.com/sahc1987/Ecommerce) project, rebuilt to show distributed-systems skills: an orchestrated checkout saga with compensation, transactional outbox, idempotent consumers, circuit breakers, caching, observability and AWS deployment.

```mermaid
flowchart LR
  FE[React SPA] --> GW[API Gateway]
  GW --> US[user] & PS[product] & CS[cart] & OS[order<br/>saga] & PY[payment] & IS[inventory]
  OS <--> K[(Kafka)]
  IS <--> K
  PY <--> K
  NS[notification] --> K
  PS --- R[(Redis)]
  CS --- R
```

## Progress

| Part | Status |
|---|---|
| Foundation docs | Done |
| Repo skeleton | In progress |
| User service | Planned |
| Gateway | Planned |
| Product, Inventory, Cart, Order, Payment, Notification | Planned |
| Frontend | Planned |
| AWS deployment | Planned |

## Run locally

Requires Java 21, Maven 3.9+ and Docker.

```bash
make up      # Postgres, Kafka, Redis, Mailpit, Zipkin, Prometheus, Grafana
make test    # build, format check, tests, coverage gate
```

| Tool | URL |
|---|---|
| Mailpit | http://localhost:8025 |
| Zipkin | http://localhost:9411 |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 (admin/admin) |

## Docs

[PRD](docs/PRD.md) · [Architecture](docs/ARCHITECTURE.md) · [Database](docs/DATABASE.md) · [Security](docs/SECURITY.md) · [Design system](docs/DESIGN_SYSTEM.md) · [Code style](docs/CODE_STYLE.md) · [Testing](docs/TESTING.md) · [Agents](AGENTS.md)
