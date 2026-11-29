# gila-software-project

## Run locally

With Docker and Docker Compose installed, run:

```sh
docker compose up --build -d
```

Open [http://localhost:8080](http://localhost:8080) for the frontend. It serves the app and forwards `/api/` to the backend. PostgreSQL and the Java services are reachable within the Compose network. Copy `.env.example` to `.env` to override the local defaults, including the frontend port.

The frontend supports catalog search, product management, CSV import, and checkout. Product creation initializes stock. Stock and SKU cannot be edited through catalog updates. Inventory and customer operations are internal.

Swagger UI at `/api-docs/` serves the original [commerce](contracts/ecommerce-api.yaml) and [payment](contracts/payment-api.yaml) contracts. The backend uses Flyway for PostgreSQL migrations and Hibernate for schema validation.

To check the Java services once startup completes and then stop the stack:

```sh
docker compose exec -T frontend wget -qO- http://backend:8080/actuator/health
docker compose exec -T frontend wget -qO- http://payment-mock:8080/actuator/health
docker compose down
```

For frontend development, run `nvm use`, `npm ci --ignore-scripts`, and `npm run dev` from `frontend/`. Run `npm run build` there to type-check and bundle. Each Java project has its own Maven Wrapper. With JDK 25, run `./mvnw verify` from `backend/` or `payment-mock/`. The backend integration tests require Docker to start PostgreSQL through Testcontainers.

## Example CSV

The [supplied example CSV](rules/Code%20Challenge%20E-Commerce.csv) was downloaded on November 25, 2026.

Upload it from the frontend or send it directly to the API:

```sh
curl -F 'file=@rules/Code Challenge E-Commerce.csv;type=text/csv' http://localhost:8080/api/v1/products/import
```

The importer checks the file structure before saving any records. Each valid record commits independently. The response counts created, updated, and failed records. An unexpected interruption may leave earlier records committed. Uploading the same file again adds stock again for existing products. Check inventory before retrying an interrupted upload.

## Checkout and simulated payments

Checkout calculates totals from current catalog prices and reserves stock before contacting the mock. An explicit decline returns the reserved stock. A timeout or other unverified outcome leaves the order pending and stock reserved. An order may stay pending indefinitely because there is no automatic reconciliation or expiry.

The frontend saves the active checkout in the browser session. After an uncertain response, use the checkout screen to check the same attempt. That sends the original request and UUID without starting another payment for an existing order.

The mock defaults to `PAYMENT_MODE=APPROVED`. Set `PAYMENT_MODE=DECLINED` to test stock restoration, or `PAYMENT_MODE=ERROR` to test a pending order. Set `PAYMENT_DELAY_MS` above the backend read timeout (3000 ms by default) to simulate a late response. Apply changes with `docker compose up -d payment-mock`. The mock stores results in memory, which is cleared on restart.
