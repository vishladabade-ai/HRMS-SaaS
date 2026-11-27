# ADR 0002 — Database per service

**Status:** Proposed · **Date:** 2026-11-27

## Context
With microservices, shared databases create hidden coupling: one service's schema change breaks another.

## Decision
- Each service owns **one MySQL 8.4 database** (`hrms_{service}`, utf8mb4) with its **own DB user** (`{service}_svc`) that has privileges on that database only. No service reads or writes another service's database.
- One MySQL server hosts all service databases in local/dev/QA (`deploy/local/mysql/init`); production can split heavy services (payroll, time, reporting) onto their own instances.
- Schema migrations with **Flyway**, stored in the owning service (`src/main/resources/db/migration`).
- Data needed from another service is obtained by (a) synchronous API call for live queries, or (b) a **local read copy** updated from that service's events (e.g., payroll keeps an employee snapshot).
- Reporting uses its own store fed by events (Sprint 36), never direct DB access.

## Consequences
- ✅ Services deploy and evolve independently.
- ⚠️ No cross-service joins or transactions; use events and sagas.
- ⚠️ Data duplication must be kept in sync; nightly reconciliation jobs detect drift.
