# API contracts

## Authority and conventions

All eight endpoints below are approved. Generate `contracts/ecommerce-api.yaml` (seven operations) and `contracts/payment-api.yaml` (one operation) before implementation. These YAML files are the authoritative wire contracts once generated and reviewed. This document records approved semantics and implementation guidance. No changes without user approval. Manual Java DTOs/controllers and TypeScript types/clients; no code generation. Swagger UI displays original YAML. Lightweight conformance tests. OpenAPI version and validation tooling remain to be selected.

All paths use `/api/v1`; JSON camelCase, UTC ISO 8601 timestamps, decimal JSON numbers for money, positive int64 product/order IDs. Separate DTOs from entities. JSON requests use application/json except CSV multipart. Reject unexpected fields in PUT and checkout. Errors use RFC 9457 application/problem+json: type (about:blank), title, status, detail, instance, code; validation adds errors array of {field,message}. Do not leak internal exceptions. Unexpected internal failures return 500.

## Product contracts

Shared create fields:

| Field | Validation |
|---|---|
| name | Required nonblank, max 255 |
| sku | Required nonblank, max 100, trim and uppercase, unique including deleted |
| description | Optional, max 2000 |
| category | Required nonblank string, max 100 |
| price | Required positive decimal, max 2 fractional digits, NUMERIC(19,2) |
| stock | Required nonnegative int32 |
| weightKg | Required positive decimal, max 3 fractional digits, NUMERIC(10,3) |

ProductResponse contains id, all seven fields above, createdAt, updatedAt. Stock means available quantity; zero-stock products remain visible. Server generates IDs and timestamps.

| Operation | Request | Success | Errors besides 500 |
|---|---|---|---|
| POST /products | All create fields | 201 ProductResponse, Location: /api/v1/products/{id} | 400, 409 SKU_ALREADY_EXISTS, 415 |
| GET /products/{id} | Positive int64 path ID | 200 ProductResponse | 400, 404 PRODUCT_NOT_FOUND |
| PUT /products/{id} | name, description, category, price, weightKg | 200 ProductResponse | 400, 404 PRODUCT_NOT_FOUND, 415 |
| DELETE /products/{id} | Positive int64 path ID | 204 no body | 400, 404 PRODUCT_NOT_FOUND |

POST creates product and inventory atomically. No creation idempotency key. Map only relevant unique violation to 409. GET is informational, read-only, no lock/cache. PUT fully replaces editable attributes; omitted/null description clears; SKU immutable and stock read-only. Reject unexpected fields. Preserve createdAt; update updatedAt. Last-write-wins catalog edits, no ETag/version. Historical snapshots unaffected. DELETE sets deleted_at and updated_at; repeat deletion returns 204 without changing timestamps; never-existing ID returns 404. Deleted products cannot be read, updated, purchased or imported; SKU remains reserved. Preserve inventory and history. Delete allowed even with stock/pending orders; existing pending orders may finish and compensation restores stock even if deleted. No restore endpoint. Coordinate product lifecycle locks with checkout and import; exact strategy pending.

## GET /api/v1/products

All query parameters optional:

| Parameter | Default | Rule |
|---|---|---|
| search | absent | max 255, trim, blank means absent; case-insensitive literal substring across name OR SKU OR category |
| category | absent | max 100, exact case-insensitive match |
| minPrice, maxPrice | absent | nonnegative decimals, max 2 fractional digits, inclusive, min <= max |
| limit | 20 | integer 1–100 |
| offset | 0 | nonnegative integer |
| sortBy | name | name, price, createdAt |
| sortDirection | asc | asc, desc |

Combine filters with AND. Escape wildcard characters; parameterize SQL and allowlist sort. Secondary sort id ASC. Exclude deleted, include zero stock; no description search. 200 response `{items: ProductResponse[], total: int64, limit: int32, offset: int32}`. Empty or out-of-range page returns empty items and actual total. Invalid parameters 400 VALIDATION_ERROR; 500 unexpected. Read-only READ COMMITTED; count and page can observe different snapshots; offset drift accepted. Avoid N+1 via join projection or batch inventory lookup respecting module boundaries. No search engine/cache.

## POST /api/v1/products/import

Multipart/form-data field `file`, nonempty CSV max 5 MB. UTF-8 optional BOM, comma delimiter, double quotes, mandatory exact seven headers in any order: name,sku,description,category,price,stock,weight_kg. Reject missing/extra/duplicate headers, header-only files, invalid encoding and malformed syntax before any mutation. Ignore empty lines. Decimal period; no currency symbols. Same product validation as create. Wrong column count is row error if boundaries remain reliable.

Parse entire file before writes. First normalized SKU occurrence claims it even if invalid; subsequent occurrences fail. New SKU creates product/inventory; existing active SKU updates catalog and atomically adds stock; deleted SKU rejected. One transaction per valid record, independent error persistence, continue recoverable errors. Fatal infrastructure failure aborts, earlier commits remain. No permanent file storage. Synchronous processing with Apache Commons CSV; frontend uploads original file, no parsing.

200 response: `{importId: UUID, totalRecords: int32, created: int32, updated: int32, failed: int32}`. Counts exclude empty lines; totalRecords = created + updated + failed. 200 even if all records fail when processing completes. 400 missing/empty/corrupted CSV (INVALID_CSV for structural errors), 413 oversized, 415 unsupported upload media/format, 500 unexpected. One ImportError per failed record with id, importId, logical rowNumber (header=1), nullable sku, errorType, errorMessage, createdAt. Types: VALIDATION_ERROR, INVALID_COLUMN_COUNT, DUPLICATE_SKU_IN_FILE, PRODUCT_DELETED, PERSISTENCE_ERROR. Combine validation messages. No import history, error retrieval/download or idempotency. Reupload adds stock again; no automatic retries, especially after timeout/500. UI shows summary. Document partial commits and duplicate upload limitation.

## POST /api/v1/payments (mock only)

JSON `{orderId: int64, amount: decimal}`; both positive, amount max 2 fractional digits. Required Idempotency-Key header is string representation of orderId and must match. Single implicit currency. 200 for both APPROVED and DECLINED: `{paymentId: UUID, orderId: int64, amount: decimal, status: APPROVED|DECLINED, processedAt: timestamp}`. 400 invalid request/key, 415 unsupported media, 500 unexpected. No customer/card details.

Atomic ConcurrentHashMap keyed by order ID (e.g. computeIfAbsent); store both definitive outcomes; replay original result including amount and timestamp, no payload comparison. No expiry, single running instance, state lost on restart. Environment PAYMENT_MODE=APPROVED (default), DECLINED or ERROR (HTTP 500); PAYMENT_DELAY_MS=0 default, nonnegative integer. Delay after storing definitive result to simulate lost/late response. No random outcomes, database, webhooks, refund/status/admin endpoints or elaborate DDD.

Backend uses RestClient; PAYMENT_BASE_URL=http://payment-mock:8080, PAYMENT_CONNECT_TIMEOUT_MS=1000, PAYMENT_READ_TIMEOUT_MS=3000 (configurable). Verify response orderId and amount and valid response schema. Only valid APPROVED confirms and valid DECLINED compensates. Any timeout, connection failure, unexpected HTTP status or invalid body leaves order pending. No automatic retries.

## POST /api/v1/orders

Required UUID Idempotency-Key. JSON request `{customer: {name, email}, items: [{productId, quantity}]}`. Customer name nonblank max255, valid email max254; trim/lowercase email, reuse existing customer without overwriting name. Items 1–100 distinct positive int64 product IDs, positive int32 quantities. Reject duplicate IDs and unexpected fields, including prices/total. Backend authoritative current prices, no cart price guarantee. BigDecimal and NUMERIC(19,2); reject overflow before payment. No taxes, discounts, shipping or currency conversion.

OrderResponse: id int64, status PENDING_PAYMENT|CONFIRMED|PAYMENT_FAILED, items array of {productId,name,sku,unitPrice,quantity,subtotal}, total decimal, createdAt, updatedAt. No customer PII/internal customer ID/provider payment ID. 201 for newly persisted order regardless of payment outcome; 200 for existing key/current status. No Location header pointing to nonexistent retrieval endpoint. 400 VALIDATION_ERROR; 404 PRODUCT_NOT_FOUND for missing/deleted product; 409 INSUFFICIENT_STOCK; 415 unsupported media; 500 unexpected. Product-specific errors include productId extension; no exact available quantity. First business failure sufficient.

Transaction 1: customer resolution, active product validation and locking, price snapshots, atomic stock reservation in ascending product ID order, order/items persisted PENDING_PAYMENT; commit all or rollback all. Missing inventory is internal integrity failure. HTTP payment outside transaction using order ID as key. Transaction 2: guarded pending-to-confirmed or pending-to-failed transition; explicit decline restores all stock exactly once atomically. Unknown leaves pending and reserved. No orchestration-wide transaction; avoid Spring self-invocation. No recovery, reconciliation or reservation expiry. Crashes and finalization failures can leave pending indefinitely.

Unique orders.idempotency_key UUID NOT NULL. Existing valid key returns original order even with changed valid payload; no payload hash/expiry. Only creator invokes payment. Losing concurrent transaction rolls back before fetching winner in fresh transaction; handle insufficient-stock race before insert too. Rolled-back attempt may reuse key. Exact acquisition strategy unresolved. Customer email unique; concurrent upsert strategy unresolved. Module operations, not cross-module repository access.

Frontend generates UUID per logical attempt, disables submit while in flight, persists active key and original payload in sessionStorage. No automatic retries; manual retry same key/payload retrieves existing order or starts original attempt if not committed. 15-second checkout timeout is UX only. Confirmed clears cart; declined preserves cart and allows new UUID; insufficient stock preserves cart and refreshes availability. Pending prevents accidental new purchase. Acknowledged pending: “Your order has been received, but your payment has not yet been confirmed.” No response: “We haven't received confirmation of your purchase yet. Please do not submit a new order.” No email promise. No order history/status endpoint.

## Verification

Test HTTP schemas/statuses/errors, pagination/filtering, CSV structural rejection and partial commits, mock replay and deterministic delay, concurrent last-unit purchase, multi-item rollback, decline restoration exactly once, unknown payment, concurrent duplicate checkout including last-unit race, customer deduplication, deletion/checkout race, price snapshots, compensation after deletion, monetary overflow and no active transaction during payment. Use real PostgreSQL for concurrency. Exact test tooling remains to be confirmed.
