## Mandatory project context

Before starting the first development task in a new
session, read the following documents:

- rules/REQUIREMENTS.md
- rules/ARCHITECTURE.md
- rules/DOMAIN_MODEL.md
- rules/DATABASE.md
- rules/IMPLEMENTATION_PLAN.md
- rules/DECISIONS.md
- rules/API_CONTRACTS.md

These documents constitute the project's source of truth.

Follow all approved architectural decisions, business
rules, technical constraints and implementation guidelines.

Do not introduce changes that contradict these documents
without explicit user approval.

If inconsistencies or ambiguities are identified,
request clarification before proceeding.

Consult the relevant documents again when implementing
or modifying their corresponding functionality.

## Working principles

- Five-business-day senior backend take-home challenge: correctness, simplicity and maintainability before speculative extensibility or optimization.
- Implement incrementally; prioritize business invariants and real PostgreSQL integration tests.
- Do not silently promote proposals to approved decisions. See rules/DECISIONS.md for status and open questions.
- Keep I/O implementations in infrastructure, expose use cases through application services, and use shared local transactions.
- Do not add infrastructure or abstractions without a concrete current need.
- Remove comments from application code as required by the challenge; explain rationale in documentation and use expressive names.
- Keep README.md and BUGS.md accurate; distinguish implemented behavior from planned features and known limitations.
- Never claim tests passed unless executed. Report blockers, assumptions and deviations.

Read the applicable OpenAPI YAML in contracts/ before implementing or changing an API. Contracts are authoritative; do not change them without user approval.
