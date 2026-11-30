# Decision register

Status: APPROVED = explicitly agreed or established in discussion; PROPOSED = suggested but not individually confirmed; REJECTED/DEFERRED = not to implement in current scope. Original challenge requirements are mandatory regardless of status. Later decisions supersede earlier alternatives.

| ID | Status | Decision and rationale |
|---|---|---|
| D01 | APPROVED | Small production-minded application; five-day deadline; simplicity and maintainability over speculative complexity. |
| D02 | APPROVED | Single commerce backend, separate frontend, one PostgreSQL database, and shared local transactions. See D47 for the backend layout. |
| D03 | APPROVED | Product and Inventory have distinct responsibilities and a 1:1 relationship. Use one transaction manager. D47 supersedes feature-module packaging. |
| D04 | APPROVED | Orders and items persisted; multiple items, product reference and historical name/SKU/price snapshots. |
| D05 | APPROVED | Reserve stock before payment; atomic conditional UPDATE under READ COMMITTED; ascending product IDs; rollback entire preparation on failure. |
| D06 | APPROVED | External HTTP payment outside DB transaction; separate finalization; guarded terminal transitions and exactly-once stock restoration on explicit decline. |
| D07 | APPROVED | Separate tiny mock payment app/container; in-memory payment idempotency using order ID; no durable mock DB. |
| D08 | APPROVED | Unknown payment remains PENDING_PAYMENT; inventory remains reserved; no automatic reconciliation or expiration. Safer than releasing possibly paid stock. |
| D09 | APPROVED | Frontend timeout shows pending, not false failure/success; do not block user indefinitely. No email notification implementation. |
| D10 | APPROVED | Checkout UUID idempotency key persisted uniquely on order; same key returns existing status; no request_hash/payload comparison. |
| D11 | APPROVED | Minimal Customer, no auth/registration; normalized unique email reused; not proof of identity. |
| D12 | APPROVED | Soft delete product, preserve inventory/history/SKU; reject CSV references to deleted product. |
| D13 | APPROVED | CSV partial success; structural corruption rejects whole file; first duplicate SKU wins, later errors persisted; enum/timestamp error records. |
| D14 | APPROVED | Existing active SKU updates catalog and adds imported stock; never overwrite stock; new SKU creates product/inventory. |
| D15 | APPROVED | One transaction per valid CSV row; errors independently persisted; parse entire file before writes. |
| D16 | APPROVED | Same CSV can be uploaded twice and adds stock again; no import history/downloadable error report; document gaps. |
| D17 | APPROVED | Current DB price at checkout; no expected price comparison; backend calculates total; BigDecimal and NUMERIC(19,2). |
| D18 | APPROVED | Java 25; Docker Compose and multi-stage builds; standard images, non-root, explicit versions, .dockerignore, basic caching; no aggressive customization. |
| D19 | APPROVED | Initial search by name/SKU/category, price range, pagination and sorting; PostgreSQL limit/offset and allowlisted sort. |
| D20 | APPROVED | Application stack and tooling listed in ARCHITECTURE.md, including PostgreSQL 18, frontend tooling, test tools and GitHub Actions. Exact versions and tool usage remain to be verified or scoped. |
| D21 | PROPOSED | Remaining internal IDs and schema details; superseded where D37–D45 specify approved fields. |
| D22 | PROPOSED | Product shared locking for checkout/delete/import coordination; exact locking/upsert implementation not finalized. |
| D23 | APPROVED | Existing customer name retained; deleted product retrieval 404, SKU collision 409; restoration out of scope. |
| D24 | APPROVED | Single currency, no tax/discount/shipping; positive-only price rule. |
| D25 | PROPOSED | CI scope, package structure, health checks, volume/env/network defaults and standard base image choices; see ARCHITECTURE.md. |
| D26 | REJECTED | Hard delete (restrict/set-null alternatives), auto-reactivation or updating deleted SKU on import; soft delete/reject chosen. |
| D27 | REJECTED | All-file transaction or chunking for valid CSV rows; per-row isolation chosen. |
| D28 | REJECTED | Cart price guarantee or rejection on changed price; current DB price chosen for simplicity. |
| D29 | REJECTED | Idempotency payload hash/comparison; user explicitly declined extra edge-case handling. |
| D30 | DEFERRED | Scheduled reconciliation, transactional outbox, webhook, automatic reservation expiry, email delivery; pending screen chosen instead. |
| D31 | DEFERRED | Microservices, broker, cache, search engine, Kubernetes, advanced Docker optimization; no current justification. |
| D32 | APPROVED | Repository renamed to `gila-software-project`. |
| D33 | APPROVED | Use DDD in the commerce backend, pragmatically and without unnecessary abstractions. See D47 for internal layers. |
| D34 | APPROVED | Frontend must be clean, functional, sufficiently polished and as simple as possible; no unnecessary architectural complexity. See REQUIREMENTS.md. |
| D35 | PROPOSED | Updated repository/frontend layout in ARCHITECTURE.md; keep backend and payment-mock initial scaffolding basic. Independent Maven projects, Nginx reverse proxy, exact frontend file organization and CI remain proposals. |
| D36 | PROPOSED | Pin local Node version in .nvmrc and align Docker build after compatibility checks. User reports Node 26.13.1 and npm/npx 11.20.0. |

| D37 | APPROVED | Contract-first OpenAPI; two YAML files, manual DTOs/types, Swagger UI, lightweight conformance tests, no code generation. |
| D38 | APPROVED | Product creation contract, normalized unique SKU, positive price/weight, BIGINT ID, atomic inventory creation. |
| D39 | APPROVED | Product retrieval and PUT contracts; immutable SKU, no direct stock editing, last-write-wins catalog updates. |
| D40 | APPROVED | Idempotent soft deletion, preserve timestamps on repeat, allow pending orders to finish. |
| D41 | APPROVED | Search filters, matching, pagination, deterministic sorting and response metadata. |
| D42 | APPROVED | Synchronous CSV upload, validation, summary, error taxonomy and first occurrence claims SKU even if invalid. |
| D43 | APPROVED | Mock payment contract, deterministic modes, in-memory atomic idempotency, response delay after result storage, no automatic retries. |
| D44 | APPROVED | Checkout contract, status mapping, max 100 distinct items, snapshots, UUID replay, guarded compensation and product-specific errors. |
| D45 | APPROVED | Checkout sessionStorage, 15-second frontend timeout, manual same-key retry, no automatic checkout/import retries. |
| D46 | APPROVED | Prioritize working end-to-end happy paths and essential error handling that protects business invariants. Defer exhaustive edge-case exploration. |
| D47 | APPROVED | Replace feature-package modules with shared controller, application, domain, and infrastructure layers in the commerce backend. Preserve public contracts, schema, and transaction semantics. |

## Accepted limitations to document

- Repeated CSV uploads add stock again; no import deduplication/history or downloadable error report.
- Unresolved payment may hold inventory indefinitely; backend crash can leave pending even before payment is sent. No reconciliation or automatic release. Mock idempotency is in-memory and lost on restart.
- Frontend timeout does not prove order receipt; no promised email. No auth/email verification; customer deduplication is not authorization.
- Same checkout key with different payload returns original order; no payload comparison or key expiration.
- Current checkout price may differ from cart display; no price guarantee.
- Soft-deleted SKU remains reserved. Restoration out of scope.

## Open questions / blockers before affected implementation

1. Resolved. The supplied CSV is in `rules/` and the confirmed download date, November 25, 2026, is recorded in README.
2. Verify exact compatible versions for the approved stack before pinning.
3. Layering is resolved in D47. Architectural enforcement tooling remains optional.
4. Remaining internal schema constraints and numeric overflow handling; approved external validation is in API_CONTRACTS.md.
5. Generate and validate OpenAPI YAML specifications; exact OpenAPI version and validation tooling remain open.
6. Precise locking and lock ordering for delete/import/checkout; concurrent SKU/customer upsert and duplicate order acquisition; deadlock policy.
7. Exact internal payment implementation and frontend sessionStorage lifecycle details; approved timeout and retry policies are fixed.
8. Exact test/CI scope, frontend tooling compatibility and proposed layout details; see ARCHITECTURE.md and plan. No implementation or tests have been performed by this documentation package.

When an open question materially affects a task, ask the user before deciding. Do not reopen settled decisions merely to add sophistication. Prefer minimal conventional implementation details consistent with approved rules.
