# ADR 0008 — Build and runtime stack

**Status:** Proposed · **Date:** 2026-11-27

## Decision

| Area | Choice |
|---|---|
| Language | Java 21 (LTS) |
| Framework | Spring Boot 3.5.6 + Spring Cloud 2025.0.0 |
| Build | **Maven** multi-module (`backend/pom.xml` parent), Maven Wrapper 3.3.2 → Maven 3.9.11 |
| Code quality | Spotless (palantir-java-format), Checkstyle (non-formatting rules), ArchUnit (layering), JaCoCo |
| Package layout per service | `com.hrms.{service}.{feature}.{api,application,domain,infrastructure}` |
| Frontend | React 18 + TypeScript 5.8 + Vite 6, ESLint 9, Vitest |
| Containers | Eclipse Temurin 21 JRE (Alpine), layered Spring Boot jars, non-root UID 10001 |
| Database | **MySQL 8.4 LTS**, one database + one user per service (`hrms_{service}` / `{service}_svc`), Flyway migrations (`flyway-mysql`), UUIDs stored as `BINARY(16)` |
| Cloud | AWS `ap-south-1` (Mumbai) for India data residency: EKS, RDS for MySQL 8.4, ElastiCache Redis, S3, MSK (Sprint 2), OpenSearch Service (Sprint 5) |
| IaC / delivery | Terraform, Helm (one generic chart), ArgoCD (GitOps), GitHub Actions, GHCR |
| Local dev | Docker Compose: MySQL 8.4, Kafka (KRaft), Schema Registry, Redis, Keycloak, SeaweedFS (S3 API), OpenSearch, Mailpit |

## Notes
- **MySQL instead of PostgreSQL** (decided 2026-11-27): no Row-Level Security and no exclusion constraints, so tenant isolation (ADR 0001) and effective-date overlap rules (ADR 0005) are enforced in the application with compensating controls.
- **Spring Boot 4.x upgrade:** Boot 4 / Spring Framework 7 / Jackson 3 is available. We start on 3.5.x because it's the most widely documented baseline for the libraries we add in Sprint 2 (Flowable, springdoc, Testcontainers); a time-boxed spike in Sprint 2 evaluates moving to 4.x before services multiply. Decide before Sprint 3.
- **Terraform module versions** are pinned to VPC 5.x / EKS 20.x / RDS 6.x / AWS provider 5.x. Newer majors exist (VPC 6, EKS 21, RDS 7, AWS 6) with renamed inputs; upgrade as a dedicated task.
- **MinIO** no longer publishes public images, so local S3 uses SeaweedFS. Application code uses the AWS S3 SDK only, so this is invisible to services.

## Consequences
- ✅ Standard, well-supported tools; easy hiring.
- ⚠️ Version upgrades tracked monthly (Dependabot/Renovate, Sprint 2).
