# Domain model

## Modeling approach

Use Domain-Driven Design (DDD) in the commerce backend, preserving the agreed business vocabulary, domain ownership and invariants. Keep the model proportional to the challenge; database entities do not automatically imply separate aggregates or elaborate domain classes. Aggregate boundaries, value objects, repository abstractions and internal layering are not yet finalized. See ARCHITECTURE.md.

## Approved relationships

```mermaid
erDiagram
    PRODUCT ||--|| INVENTORY : has
    PRODUCT ||--o{ ORDER_ITEM : referenced_by
    CUSTOMER ||--o{ ORDERS : places
    ORDERS ||--|{ ORDER_ITEM : contains
    IMPORT_ERROR {
        uuid id PK
    }
```

ImportError is independent (no FK). A product has exactly one inventory record; each inventory belongs to one product. Product and Inventory are distinct domain concepts, not separate services. Customer may have zero or more orders; each order belongs to one customer. Order contains at least one item; each item references one product and one order. No cascading deletion of historical purchases.

## Responsibilities and fields

| Entity | Working fields (exact schema in DATABASE.md) | Responsibility |
|---|---|---|
| Product | id, sku, name, description, category, price, weight_kg, deleted_at | Catalog identity and attributes |
| Inventory | id, product_id, available_quantity, updated_at | Available stock and atomic adjustments |
| Customer | id, name, email, created_at, updated_at | Minimal checkout customer, email deduplication |
| Order | id, customer_id, status, total_amount, idempotency_key, created_at | Purchase lifecycle |
| OrderItem | id, order_id, product_id, product_name, product_sku, unit_price, quantity, subtotal | Immutable purchase-time snapshots |
| ImportError | id, import_id, row_number, sku, error_type, error_message, created_at | Row-level failures |

Product and Order IDs are database-generated BIGINT; API IDs are positive int64. Other internal IDs remain proposed. Import grouping and payment IDs are UUIDs. Product and Order expose creation/update timestamps. No request_hash. No separate payment, warehouse, supplier or import-history table. Product name/SKU snapshots preserve history even if catalog changes; product reference retained. Price snapshot is authoritative after initial transaction. Subtotal = unit price × quantity; total = sum of subtotals. Payment uses persisted total. BigDecimal, not float/double.

## Order state machine

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: initial transaction committed
    PENDING_PAYMENT --> CONFIRMED: explicit approval
    PENDING_PAYMENT --> PAYMENT_FAILED: explicit decline and stock restoration
```

Unknown outcomes leave state unchanged. Terminal transitions guarded; no cancellation/refund state in scope. Available stock is decremented at reservation, not again at confirmation. No separate reserved_quantity ledger required in initial model. Inventory restoration only once on explicit decline. Pending stock can remain unavailable indefinitely (accepted limitation).

## Product lifecycle

Active -> soft deleted (`deleted_at`). Keep SKU uniqueness and inventory. No purchase/import/update of deleted product; historical order unaffected. Restore operation out of scope. Approved HTTP defaults: 404 for deleted retrieval, 409 for SKU collision. Concurrent deletion, checkout and import must not bypass active-product rules; see DATABASE.md.

## Customer and import errors

Email normalized by trim/lowercase; no identity verification. Reuse existing customer; retain existing name. ImportError stores enum/timestamp and row context; approved error types VALIDATION_ERROR, INVALID_COLUMN_COUNT, DUPLICATE_SKU_IN_FILE, PRODUCT_DELETED, PERSISTENCE_ERROR. One error per failed record, grouped by UUID import_id without parent table.

SKU is immutable; stock is not directly editable via catalog PUT. Product deletion is idempotent and allowed with stock or pending orders. Compensation restores stock even for deleted products.
