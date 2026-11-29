# Database

## Approved guarantees

PostgreSQL, READ COMMITTED, shared local transactions, strong inventory consistency. Monetary values Java BigDecimal / PostgreSQL NUMERIC(19,2). Unique SKU (including deleted products), normalized customer email and checkout idempotency key. Nonnegative stock, positive requested quantities. Referential integrity for historical orders. Product and inventory creation atomic. Per-valid-row import transactions. No network calls inside checkout transactions.

## Working schema (proposal where not explicitly approved)

| Table | Columns / constraints |
|---|---|
| product | id BIGINT generated PK; sku UNIQUE NOT NULL; name, description, category; price NUMERIC(19,2); weight_kg NUMERIC(10,3); deleted_at nullable; created_at/updated_at required |
| inventory | id UUID PK; product_id BIGINT NOT NULL UNIQUE FK product; available_quantity integer NOT NULL CHECK >= 0; updated_at |
| customer | id UUID PK; name NOT NULL; email UNIQUE NOT NULL (normalized); created_at, updated_at |
| orders | id BIGINT generated PK; customer_id NOT NULL FK customer; status NOT NULL; total_amount NUMERIC(19,2); idempotency_key UUID UNIQUE NOT NULL; created_at, updated_at |
| order_item | id UUID PK; order_id BIGINT NOT NULL FK orders; product_id BIGINT NOT NULL FK product; product_name, product_sku, unit_price NUMERIC(19,2), quantity positive integer, subtotal NUMERIC(19,2) |
| import_error | id UUID PK; import_id UUID (approved grouping); row_number; sku nullable; error_type; error_message; created_at; no FK |

Use orders rather than SQL keyword order. TIMESTAMPTZ proposed for timestamps. Approved API lengths, nullability, decimal scales and status values are in API_CONTRACTS.md; remaining internal schema details, inventory overflow handling and indexes beyond uniqueness remain unresolved. Ensure monetary overflow/scale policy is defined before implementing validation; do not silently round invalid prices. Unique inventory FK ensures at most one per product; application transaction ensures existence (not enforced by uniqueness alone). No cascade deleting order history.

## Atomic stock reservation

```sql
UPDATE inventory
SET available_quantity = available_quantity - :quantity,
    updated_at = CURRENT_TIMESTAMP
WHERE product_id = :productId
  AND available_quantity >= :quantity;
```

Validate positive quantity. One affected row = success; zero = insufficient stock if inventory exists; missing inventory is an internal integrity failure. PostgreSQL READ COMMITTED concurrent updates wait and re-evaluate the predicate on the updated row, preventing overselling. No separate read-then-write or explicit inventory SELECT FOR UPDATE needed for this operation. Reserve multiple products in ascending ID order in one transaction; any failure rolls back all. Deadlocks remain possible; handling policy open. Ensure ORM bulk/native updates do not leave stale managed state.

## Import stock increment

```sql
UPDATE inventory
SET available_quantity = available_quantity + :importedStock,
    updated_at = CURRENT_TIMESTAMP
WHERE product_id = :productId;
```

Validate nonnegative imported stock. Product update and stock increment in same row transaction. New SKU creates both. Concurrent creation of same SKU must respect unique constraint and approved existing-SKU semantics; exact upsert/conflict strategy unresolved. Do not swallow a PostgreSQL transaction-aborting error and continue inside the failed transaction. Persist row error outside failed transaction. Fatal infrastructure failure aborts import; earlier committed rows remain.

## Concurrency across product lifecycle

Checking active product then reserving stock without coordination can race with soft delete or catalog update. Proposed strategy: acquire product shared row lock (e.g. PostgreSQL FOR SHARE) while validating active status/reading prices, hold through initial checkout commit; product updates/deletion conflict. Coordinate import similarly and use consistent lock order across operations. Exact SQL/JPA locking strategy not finalized; verify with real PostgreSQL tests. Existing pending order may finish after deletion; no new purchase of deleted product. Define precise semantics with user if needed.

## Idempotency and finalization

Unique orders.idempotency_key prevents duplicate committed orders. Handle concurrent duplicate insertion by rolling back losing transaction (including stock) and retrieving existing order in a fresh transaction. No payload hash or expiry. Customer creation likewise uses unique normalized email and proposed upsert.

Guard status transition with conditional update, e.g. `UPDATE orders SET status = 'PAYMENT_FAILED' WHERE id = :id AND status = 'PENDING_PAYMENT'`. Only if affected row count is one, restore stock within same transaction; rollback transition if restoration fails. Confirmation similarly guarded. No restoration for ambiguous payment.

## Migrations and search

Flyway proposed as sole schema migration owner; Hibernate ddl-auto=validate and open-in-view=false proposed. Search in PostgreSQL, limit/offset and allowlisted sort fields/directions; parameterize filters, never interpolate arbitrary user SQL. Approved search matching, limits and ID ascending tie-breaker are in API_CONTRACTS.md; additional indexes remain open. No external search engine.

Checkout must resolve duplicate-key races even if the losing request encounters insufficient stock before insert. Exact key acquisition strategy remains open. Product locks must be acquired consistently; deletion first rejects checkout, checkout commit first permits existing order to finish.
