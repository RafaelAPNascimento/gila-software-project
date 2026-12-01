# Gila Commerce

A local e-commerce application with product management and search, CSV import, and checkout with simulated payments.

## Run locally

Install Docker with Compose v2, then run from the repository root:

```sh
docker compose up --build -d --wait
```

- `docker compose down` stops the stack and preserves the PostgreSQL data for the next startup.
- `docker compose down --volumes` stops the stack and deletes the PostgreSQL data volume. Use this only when you want a fresh database on the next startup.

Open [the storefront](http://localhost:8080) or [Swagger UI](http://localhost:8080/api-docs/). Swagger UI serves the original [commerce](contracts/ecommerce-api.yaml) and [payment](contracts/payment-api.yaml) contracts. The payment mock and backend are internal to the Compose network. For local tools such as pgAdmin, PostgreSQL is available at `127.0.0.1:5432` with `gila` as the default database, username, and password.

Compose waits for PostgreSQL health. The Java services can take a few more seconds to accept requests. If the storefront returns a gateway error during startup, check readiness and reload:

```sh
docker compose ps
docker compose exec -T frontend wget -qO- http://backend:8080/actuator/health
docker compose exec -T frontend wget -qO- http://payment-mock:8080/actuator/health
```

Both health endpoints return `UP` when ready. Copy [`.env.example`](.env.example) to `.env` to override local defaults, including the frontend port.

## Try the application

1. Open **Import CSV** and upload the [supplied sample](rules/Code%20Challenge%20E-Commerce.csv), downloaded on **November 25, 2026**. On an empty database, expect 97 records, 84 products created, and 13 failed records.
2. Open **Catalog**, search for a product, and add it to the cart. **Manage products** supports creation, editing, and soft deletion.
3. Open **Cart**, enter a name and email, and place the order. The mock approves by default. Checkout uses the current catalog prices, so the final amount can differ from the cart estimate.

To upload the same sample through the API:

```sh
curl -F 'file=@rules/Code Challenge E-Commerce.csv;type=text/csv' http://localhost:8080/api/v1/products/import
```

The importer checks file structure before saving any records, then commits each valid row independently. An interrupted import may leave earlier records committed. Uploading the same file again adds stock again for existing SKUs. Check inventory before retrying an interrupted upload.

### Simulate payment outcomes

| Setting | Expected outcome |
| --- | --- |
| `PAYMENT_MODE=APPROVED` | Confirmed order, reserved stock stays deducted |
| `PAYMENT_MODE=DECLINED` | Failed payment, reserved stock is restored |
| `PAYMENT_MODE=ERROR` | Pending order, stock remains reserved |
| `PAYMENT_MODE=APPROVED` with `PAYMENT_DELAY_MS=4500` | Pending order with the default 3000 ms backend read timeout |

Set the values in `.env` and apply them with `docker compose up -d payment-mock`. Use a new checkout attempt to exercise each outcome. The frontend saves an active attempt in the browser session. After an uncertain response, **Check with the same order attempt** resends the original request and UUID. An existing order returns its current status without starting a second payment.

## Architecture

```mermaid
flowchart LR
    Browser -->|HTTP| Frontend["Nginx / React"]
    Frontend -->|"/api/"| Backend["Spring Boot commerce backend"]
    Backend -->|Local transactions / Flyway| Database[("PostgreSQL 18")]
    Backend -->|"HTTP outside database transactions"| Payment["Spring Boot payment mock"]
```

- The Java 25 backend uses shared controller, application, domain, and infrastructure layers. Catalog, inventory, customer, checkout, payment, and CSV import use cases have distinct responsibilities. Shared PostgreSQL transactions keep related writes atomic.
- The catalog uses database-backed filters and pagination. Soft deletion keeps the SKU reserved and preserves inventory and order history. Catalog updates leave SKU and stock unchanged.
- Checkout commits the order, price snapshots, and inventory reservation before calling payment. A separate guarded transaction finalizes the order or restores stock on a definitive decline. A single local transaction across the whole flow would hold database locks during network I/O.
- CSV import parses the file first and uses per-row transactions. A single transaction for the full file would discard valid rows when individual records fail.
- The payment mock keeps results in memory. This makes approval, decline, and timeout behavior reproducible locally. Restarting the mock clears its results.

See [BUGS.md](BUGS.md) for known issues and accepted limitations.

## Tests and development

Run with JDK 25, Node 26.13.1, and Docker running. Backend tests use Testcontainers with real PostgreSQL.

```sh
(cd backend && ./mvnw verify)
(cd payment-mock && ./mvnw verify)
(cd frontend && npm ci --ignore-scripts && npm run build)
```

For frontend development, run `nvm use` and `npm run dev` from `frontend/` after installing dependencies. Vite proxies API calls to the running Compose storefront on the default port 8080.

### Verified results

Verified on commit `162558d`. All 20 unit tests and 17 integration tests passed. The integration suite included 15 commerce tests backed by PostgreSQL Testcontainers and 2 payment mock tests.

Browser verification used Chrome with an isolated Docker Compose stack:

- **Product management and search** — Created, edited, and deleted a product. Verified case-insensitive SKU search and confirmed deleted products no longer appear in results.
- **CSV import** — Uploaded the supplied sample and verified the summary of 84 created and 13 failed records, along with the expected stock on an imported product. The UI rejected an unterminated quoted field. The stray-quote case in [BUGS.md](BUGS.md) was reproduced.
- **Cart** — Added and removed products, changed quantities, and verified the updated total.
- **Checkout** — Completed a purchase with the mock set to approve. Verified the confirmed total, cart clearing, and stock deduction.
