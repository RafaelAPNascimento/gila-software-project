# Architecture

## Approved direction

Modular monolith for e-commerce, separate frontend and extremely small standalone mock payment application. One PostgreSQL database for e-commerce; no database per module. Four Docker Compose services: frontend, backend, PostgreSQL, payment mock. Payment mock is an external dependency simulation, not a reason to split the commerce backend into microservices.

Modules: product (catalog/CRUD/search), inventory (stock/reserve/release/increase), customer (deduplication), order (checkout/order state), payment (external HTTP integration), productimport (CSV parsing/validation/orchestration/errors). Each owns its persistence; other modules call exposed business operations, not repositories. Same transaction manager permits atomic cross-module operations. Do not introduce separate transactions merely because a module boundary is crossed. Interfaces are optional; a concrete public service is sufficient. DDD (Domain-Driven Design) is required for the commerce backend. Use business language, domain responsibilities, explicit invariants and business-oriented module contracts. Apply DDD pragmatically; do not equate it with a mandatory framework, elaborate aggregate hierarchy, or a separate service per domain. Exact internal package layout, tactical DDD patterns, Clean/Hexagonal layering and enforcement tooling remain unresolved. The payment mock remains deliberately minimal.

## Proposed repository layout

The repository name is `gila-software-project` (confirmed). The following is the recommended initial layout, not a requirement to create empty directories or placeholder files. Backend and payment mock internals intentionally remain unspecified.

```text
gila-software-project/
├── AGENTS.md
├── rules/
│   ├── REQUIREMENTS.md
│   ├── ARCHITECTURE.md
│   ├── DOMAIN_MODEL.md
│   ├── DATABASE.md
│   ├── IMPLEMENTATION_PLAN.md
│   ├── DECISIONS.md
│   └── API_CONTRACTS.md
├── contracts/
│   ├── ecommerce-api.yaml
│   └── payment-api.yaml
├── backend/
│   ├── .mvn/
│   ├── mvnw
│   ├── mvnw.cmd
│   ├── pom.xml
│   ├── Dockerfile
│   ├── .dockerignore
│   └── src/
│       ├── main/
│       └── test/
├── frontend/
│   ├── .nvmrc
│   ├── .dockerignore
│   ├── package.json
│   ├── package-lock.json
│   ├── tsconfig.json
│   ├── vite.config.ts
│   ├── index.html
│   ├── Dockerfile
│   ├── nginx.conf
│   └── src/
│       ├── api/
│       │   ├── products.ts
│       │   └── orders.ts
│       ├── components/
│       ├── pages/
│       │   ├── ProductListPage.tsx
│       │   ├── ProductManagementPage.tsx
│       │   ├── CheckoutPage.tsx
│       │   └── OrderResultPage.tsx
│       ├── context/
│       │   └── CartContext.tsx
│       ├── types/
│       ├── App.tsx
│       └── main.tsx
├── payment-mock/
│   ├── .mvn/
│   ├── mvnw
│   ├── mvnw.cmd
│   ├── pom.xml
│   ├── Dockerfile
│   ├── .dockerignore
│   └── src/
│       ├── main/
│       └── test/
├── docs/
│   └── diagrams/
├── .github/
│   └── workflows/
│       └── ci.yml
├── docker-compose.yml
├── .env.example
├── .gitignore
├── README.md
└── BUGS.md
```

Independent Maven projects, exact frontend file names, CI and Nginx reverse proxy remain proposals. Vite may generate additional standard configuration files; retain them when useful. The frontend API directory owns HTTP calls, pages own screens, components are reusable UI, context holds cart state, and types holds API models. Grow these only as needed.

## Frontend engineering constraints

Follow the mandatory frontend principle in REQUIREMENTS.md. Use conventional React components, native state/context, Fetch and Material UI. Avoid Redux, Next.js, Axios, Storybook, micro-frontends, Atomic Design, frontend Clean Architecture, custom design systems and complex state management unless a concrete need is established and approved. A simple Nginx SPA fallback and same-origin `/api/` reverse proxy to the backend remain proposals. Local development may use Vite; Docker execution must remain self-contained.

Local tooling reported by the user: NVM-managed Node v26.13.1, npm/npx 11.20.0. Proposed `.nvmrc` pins 26.13.1; align Docker build version after verifying image availability, LTS status and dependency compatibility. Do not assume these have been verified. No global frontend libraries required.

## Checkout protocol

1. Local transaction: resolve customer, validate active products, obtain current prices, reserve all requested stock, persist order with unique idempotency key and PENDING_PAYMENT, persist items/snapshots. Commit before payment. Sort product IDs ascending for stock updates; rollback all reservations and order on any failure. Duplicate key must not result in committed duplicate reservations; handle uniqueness conflicts after rollback and retrieve winning order. Exact claim/insert sequence is implementation detail to settle.
2. Outside any DB transaction, call mock payment over HTTP using persisted order total and order ID as payment idempotency key. Use bounded network timeouts. Never hold locks across HTTP.
3. New local transaction: approved -> CONFIRMED (stock already consumed); explicit decline -> PAYMENT_FAILED and restore stock atomically. Guard transitions by current PENDING_PAYMENT state; restore only if transition succeeds, exactly once. Unknown outcome (timeout, connection loss, ambiguous error) -> leave PENDING_PAYMENT and stock reserved. Never assume timeout means decline.

A crash after transaction 1, after external payment, or before final status commit may leave pending orders indefinitely. No scheduled reconciliation, outbox, webhook, automatic expiration or recovery flow in this scope. Do not automatically release stock on timeout. Frontend timeout does not change backend state. Repeated checkout key returns existing status, not a new payment attempt. No automatic payment retries. Only the request creating the order initiates payment.

## Mock payment

Separate container, real REST integration, minimal application, no DB/broker/auth/elaborate layers. In-memory idempotency map keyed by order ID; concurrent duplicate requests must not process twice within a running instance. Simulate approval, explicit decline, delay and timeout/unknown outcomes; deterministic environment-configured modes are approved. POST /api/v1/payments uses order ID, amount and matching idempotency header; see API_CONTRACTS.md. In-memory state is lost on restart; do not claim durable payment idempotency.

## Technology status

Approved: Java/JDK 25, PostgreSQL, modular monolith, REST/HTTP payment integration, Docker Compose, multi-stage builds for all three application images, conventional base images, .dockerignore, non-root runtime users, explicit image versions, basic layer caching. BigDecimal and NUMERIC(19,2).

Approved stack and tooling: Spring Boot 4.x, Spring MVC, Spring Data JPA/Hibernate, Jakarta Bean Validation, RestClient, Apache Commons CSV, Maven Wrapper, Flyway, Actuator, SLF4J/Logback, HikariCP, PostgreSQL JDBC driver, PostgreSQL 18; React/TypeScript/Vite/React Router/MUI/Fetch/npm, native React state/context; Java 25/Spring Boot MVC mock; JUnit Jupiter, Mockito, AssertJ, Testcontainers, MockMvc, WireMock; GitHub Actions; Nginx serving frontend. ArchUnit and JaCoCo are approved options. Use tooling only where needed and verify exact compatible versions before pinning. Git/GitHub required for submission.

Rationale: blocking JDBC and transactional workload favor MVC over reactive stack; JPA accelerates CRUD while native SQL supports atomic updates; RestClient fits synchronous HTTP; PostgreSQL avoids separate search engine; conventional UI library reduces frontend effort. Test real PostgreSQL rather than H2 for locking semantics.

## Containerization

Use multi-stage build for backend and mock (standard JDK 25 build -> standard JRE 25 runtime, executable artifact only) and frontend (Node LTS build -> standard Nginx runtime, compiled assets only). Temurin and Nginx Alpine are proposed base choices; verify availability. Official PostgreSQL image, no custom build. Avoid custom jlink runtimes, GraalVM native images, advanced BuildKit customization and size optimization at all costs. Proposed operational defaults: health checks, persistent DB volume, env configuration, internal network, npm ci, one-command `docker compose up --build`. Do not expose unnecessary internal services. Simplicity takes precedence over marginal image savings.

## Rejected/deferred infrastructure

No Kafka/RabbitMQ, Redis, Elasticsearch, Kubernetes, Terraform, WebFlux, Spring Batch, distributed tracing stack or speculative microservices. Spring Modulith, Lombok and advanced architecture frameworks were proposed unnecessary; do not add without approval. No Spring Security authentication subsystem in current scope. These exclusions reflect current requirements, not universal technology judgments.

## Contract-first API

Use two authoritative OpenAPI YAML specifications, manually implemented Java DTOs/controllers and TypeScript types/clients, Swagger UI displaying the original YAML, and lightweight contract tests. No code generation. See API_CONTRACTS.md. YAML generation remains a separate deliverable.
