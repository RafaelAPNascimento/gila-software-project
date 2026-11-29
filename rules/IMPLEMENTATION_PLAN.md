# Implementation plan

This is a proposed sequence, not a new approved architecture. Five business days; prioritize working end-to-end features and high-risk invariants. Confirm unresolved decisions before affected implementation, without blocking unrelated work.

## 1. Bootstrap and contracts

- Verify compatible versions for the approved stack. Confirm the internal backend package structure and remaining implementation details when they affect the work. JDK 25 and pragmatic backend DDD are fixed; tactical patterns and layering remain open.
- Use the proposed `gila-software-project` repository layout in ARCHITECTURE.md. Keep backend and payment-mock scaffolding basic; do not pre-create speculative packages. Verify local Node/npm and Docker build compatibility before pinning versions.
- Initialize database migrations, local configuration and basic Compose services. Establish module boundaries and test setup. Avoid generic abstractions and speculative layers.

## 2. Catalog, inventory and customer

- Implement schema constraints, catalog CRUD, soft deletion, search/pagination/sorting/filtering, atomic product/inventory creation.
- Expose Inventory business operations; implement atomic decrement/increment and rollback behavior. Coordinate product deletion and purchase locks.
- Implement normalized email customer lookup/create and concurrent uniqueness handling.

## 3. CSV import

- Parse provided example with a real CSV parser; pre-parse before DB writes. Validate rows, track duplicate SKUs, record errors independently.
- Implement row transaction orchestration; new/existing/deleted SKU rules. Ensure transaction proxy boundaries actually work (avoid self-invocation traps).
- Test partial success, structural corruption, duplicate rows, existing stock increment, deleted products and repeated uploads. Follow approved API validation policy.

## 4. Checkout and payment mock

- Implement minimal mock REST endpoint with in-memory idempotency and approved configurable outcomes.
- Implement checkout preparation transaction, external HTTP outside transaction, guarded finalization transaction. Handle duplicate key races, stock failures, explicit decline and unknown outcomes.
- Do not implement reconciliation, outbox, reservation expiry or request hash.
- Build frontend CRUD/search/cart/checkout and pending/confirmed/declined screens using the proposed simple structure in ARCHITECTURE.md. Enforce the mandatory frontend simplicity and polish requirements in REQUIREMENTS.md; create only necessary components and state. Use same key on retry; disable repeated submission while processing. Distinguish no-response timeout from acknowledged pending. Implement approved CSV upload and summary UI.

## 5. Verification and delivery

Use the approved tools as needed. Prioritize end-to-end happy paths and essential failures that protect business invariants. Defer exhaustive edge-case exploration. Use real PostgreSQL for concurrency tests. Prioritize:

| Priority | Scenarios |
|---|---|
| Critical | Concurrent buyers of last unit; multi-item rollback; payment decline restores exactly once; concurrent duplicate checkout keys; unknown outcome preserves stock; no open transaction across payment |
| High | CSV partial success/duplicate SKU/increment/deleted SKU/structural corruption; CRUD/search; customer deduplication; soft-delete race; immutable order price snapshots |
| Medium | Module boundary checks, API validation/error contracts, mock duplicate requests |
| Lower | Extensive frontend automation, coverage reporting, CI polish |

Use deterministic concurrency coordination and payment outcomes where possible. Verify actual Docker Compose build/run, health/readiness and data persistence. Multi-stage Dockerfiles with conventional runtime images, no advanced optimization. Proposed CI: basic build/tests via GitHub Actions. Run tests and report actual results.

README: preserve the confirmed CSV download date, November 25, 2026, and document setup/run/test commands, architecture diagram, decisions and alternatives, purchase/import semantics, trade-offs and limitations. BUGS.md: known defects/limitations, distinguish intentional scope exclusions from actual bugs. Remove code comments as challenge requires. Submit GitHub repository within deadline.

## Definition of done

Required features demonstrable through UI/API as applicable; reproducible Docker execution; critical consistency tests pass; no invented payment success on timeout; documented limitations; no unapproved scope expansion. All eight endpoint contracts are approved; YAML generation and internal implementation layer structure remain pending.

Before API implementation, generate and validate both OpenAPI YAML files against API_CONTRACTS.md; serve original specifications in Swagger UI and test contract conformance.
