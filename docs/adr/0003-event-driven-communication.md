# ADR 0003 — Kafka events with transactional outbox

**Status:** Proposed · **Date:** 2026-11-27

## Context
Many HR processes span services (an approved leave affects attendance and payroll; a resignation triggers asset, IT and finance clearance). Synchronous call chains are fragile.

## Decision
- **Kafka** is the event backbone. Every state change of business significance publishes a domain event.
- **Transactional outbox:** the event is written to an `outbox` table in the same DB transaction as the change; a relay publishes it to Kafka. (Polling relay first; Debezium CDC later if throughput requires.)
- **Envelope** (CloudEvents-style), JSON payload with JSON Schema in the schema registry:
  ```json
  {
    "id": "0193f2c4-...",            // UUIDv7, unique per event
    "type": "corehr.employee.created.v1",
    "source": "core-hr-service",
    "tenantId": "…",
    "subject": "employee/…",          // aggregate id
    "time": "2026-11-27T10:15:00Z",
    "correlationId": "…",
    "actorId": "…",
    "data": { … }
  }
  ```
- **Topics:** one per aggregate, `hrms.{service}.{aggregate}` (e.g., `hrms.corehr.employee`), key = aggregate id, so ordering is per record.
- **Consumers are idempotent:** `processed_event(event_id)` table checked in the same transaction as the side effect.
- **Versioning:** additive changes only within a version; breaking change → new `type` (`.v2`), both published during migration.
- **Failures:** retry with backoff, then dead-letter topic `…​.dlt` with alerting.
- **Sync calls** (REST) are allowed only for queries that need a live answer; always with timeout + circuit breaker (Resilience4j).

## Consequences
- ✅ Services are decoupled and resilient to each other's downtime.
- ⚠️ Eventual consistency: UI must tolerate a short delay (e.g., directory search).
- ⚠️ Event catalog must be maintained (`docs/architecture/event-catalog.md`, from Sprint 2).
