# Requirements

## Source and delivery

The original challenge PDF requires an enterprise-grade e-commerce application with a local SQL or NoSQL database, product CRUD, CSV import, product search, purchase with fake payment, UI for CRUD/search/purchase, Docker execution, GitHub submission, local run instructions, and README documenting decisions, approach and alternatives. AI is allowed; remove comments from code. The evaluator values the questions asked and engineering judgment, not merely feature completion.

The accompanying email specifies five business days, maintainable corporate-style engineering and suggests documenting bugs/failures separately. Backend/frontend language choices are flexible; our chosen backend language is Java. Preserve the provided example CSV in `rules/` and its confirmed download date, November 25, 2026, in README. BUGS.md is the proposed separate limitations/bugs document.

## Approved functional behavior

### Catalog and search

- Product CRUD; deletion is soft, not physical. Deleted products are excluded from normal catalog access and cannot be purchased or imported. SKU remains reserved. Inventory and historical references survive deletion.
- Search by name, SKU and category; pagination, sorting and price range. Initial approach: PostgreSQL limit/offset, allowlisted sorting (name, price, created_at; ASC/DESC). Matching rules and defaults are approved in API_CONTRACTS.md.
- Product and inventory are distinct concepts; creation of both is atomic. Stock mutations belong to Inventory, with no direct administrative stock editing.

### CSV import

Input columns: `name` (string), `sku` (string), `description` (string), `category` (string/enum), `price` (decimal), `stock` (string/int in source; integer quantity in domain), `weight_kg` (decimal).

- Parse entire file before mutations; reject structurally corrupted/unparseable files without applying rows.
- Partial success for row-level errors; record errors and continue on recoverable failures.
- First occurrence of a SKU in the same file wins; subsequent occurrences rejected and recorded. The first occurrence claims the normalized SKU even if invalid.
- New SKU: create product and inventory. Existing active SKU: update catalog attributes and **add** imported stock to current inventory, never replace it. Deleted SKU: reject with PRODUCT_DELETED.
- Each valid row has its own transaction; catalog and inventory changes commit or roll back together. Error persistence is independent of failed row transactions.
- Record error type (enum), timestamp and row context; no FK required. Lightweight UUID import_id grouping is approved; no full import history or downloadable error report.
- Re-uploading the same file is allowed and adds stock again; no import idempotency/fingerprinting. Document this explicitly.
- Example CSV includes quoted fields and malformed business values (e.g. Wireless Mouse price `$29.99`, Yoga Mat price `free`, negative stock, duplicate SKUs and blank/missing data). Use actual supplied file for tests; do not assume every row is valid. Currency symbols are rejected; see API_CONTRACTS.md for approved validation.

### Checkout

- Multiple products per order; positive integer quantities, no overselling. Multiple buyers can succeed when sufficient stock exists; only one can buy the last unit.
- Minimal customer name/email, no registration or authentication. Normalize email (trim/lowercase), unique email, reuse existing customer. Do not overwrite existing name automatically. Email is a deduplication key, not verified identity; do not expose order history by email alone.
- Backend uses current DB price at checkout, calculates totals and snapshots purchase prices; no expected-price validation. Customer may see a changed price compared with cart; document limitation.
- Frontend sends customer and product IDs/quantities, plus UUID Idempotency-Key. Same logical attempt reuses key. Existing key returns existing order/current status, without payload comparison. New purchase gets new key.
- Persist order and items, reserve inventory before payment; payment approval confirms, explicit decline restores inventory, ambiguous outcome stays pending. See ARCHITECTURE.md.
- Frontend timeout is a UX boundary, not payment failure or intentional backend cancellation. Show pending screen rather than success/failure when outcome unknown. If backend acknowledged order, say order received/payment not confirmed; if no response, do not assert receipt. Do not promise email notification (not implemented). Avoid encouraging new purchase on timeout.

## Scope exclusions and accepted gaps

No authentication, email verification, notification delivery, automatic payment reconciliation, reservation expiry, refunds/cancellation, full import history, downloadable import error report, duplicate-upload prevention, idempotency payload comparison, or cart price guarantee. Order history UI/API and restoration of deleted products are not approved requirements (restoration out of scope). Single implicit currency, no taxes/discounts/shipping; price must be strictly positive. No order retrieval endpoint in scope.

## Mandatory frontend quality and scope

Build a clean, functional interface that demonstrates all required business operations without introducing unnecessary frontend architectural complexity.

The frontend should be polished enough to demonstrate those capabilities effectively, avoid overengineering in the frontend, and keep it as simple as possible. Prioritize backend correctness and delivery; do not add speculative UI features, layers or dependencies. See ARCHITECTURE.md for the proposed frontend structure.

## Quality and submission

Prioritize transaction correctness, failure handling, validation, maintainability and reproducible local execution. README must explain trade-offs and alternatives, actual CSV download date, run/test instructions and known gaps. Do not claim production readiness. No arbitrary coverage target. See IMPLEMENTATION_PLAN.md for proposed test priorities.

## API requirements

All eight endpoint contracts are approved; see API_CONTRACTS.md. Contract-first OpenAPI YAML is mandatory. CSV upload UI displays summary; checkout uses sessionStorage for the active attempt and a 15-second timeout. No automatic checkout or import retries.
