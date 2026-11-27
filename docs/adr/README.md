# Architecture Decision Records

Each ADR records one significant decision: context, decision, consequences. ADRs are immutable once **Accepted**; to change a decision, write a new ADR that supersedes the old one.

| # | Title | Status |
|---|---|---|
| [0001](0001-multi-tenancy.md) | Multi-tenancy: shared schema + `tenant_id` (MySQL) | Proposed |
| [0002](0002-database-per-service.md) | Database per service | Proposed |
| [0003](0003-event-driven-communication.md) | Events with a transactional outbox (no broker yet) | Proposed |
| [0004](0004-api-standard.md) | REST API standard | Proposed |
| [0005](0005-effective-dating.md) | Effective-dated records | Proposed |
| [0006](0006-service-boundaries.md) | Service boundaries (40 modules → ~17 services) | Proposed |
| [0007](0007-identifiers.md) | Identifiers: UUIDv7 + business codes | Proposed |
| [0008](0008-build-and-runtime-stack.md) | Build & runtime stack (Maven, Java 21, Spring Boot, AWS) | Proposed |
| [0009](0009-authentication-hrms-issued-tokens.md) | Authentication: HRMS-issued JWT tokens (no Keycloak) | Accepted |

Template: copy any ADR and keep the headings **Status / Context / Decision / Consequences**.
