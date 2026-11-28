---
name: hrms-project-overview
description: "HRMS SaaS project goals, chosen stack (MySQL, Spring Boot microservices, no Kafka, no Keycloak), sprint progress, repo origin"
metadata:
  type: project
  modified: 2026-11-27T22:54:56.903Z
---

Multi-tenant HRMS SaaS, 40 modules, India-first payroll. Stack: Spring Boot microservices (Java 21), **MySQL 8.4 — one database + one user per service** (user chose MySQL over Postgres 2026-11-27; no RLS, tenant isolation is app-level per ADR 0001), Flyway, React+TS, Kubernetes on AWS ap-south-1.
Decisions 2026-11-28: **no Kafka** (events via MySQL outbox + in-service delivery, ADR 0003; broker plug-in later) and **no Keycloak** — HRMS issues its own JWTs via identity-service on Spring Authorization Server (ADR 0009); locally tokens come from tools/dev-token/DevToken.java.
Sprint 2 done except S2-09 observability (needs Docker) and S2-10 Boot 4 spike. Next: Sprint 3 (identity-service, platform tenants/plans). Plan in docs/sprint-plan.md. Origin: https://github.com/vishladabade-ai/HRMS-SaaS.git (main); user pushes themselves.
Machine has no system Java/Node/Docker; portable JDK/Node/MySQL in git-ignored `.tools/` (MySQL root/root_local; tests use HRMS_TEST_DB_URL to local MySQL).

**Why:** user-approved decisions from planning/build conversations.
**How to apply:** follow sprint order; new services get a DB+user in deploy/local/mysql/init, the outbox migration, and common-security. See [[build-and-layout]].
