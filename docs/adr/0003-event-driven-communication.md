# ADR 0003 — Events with a transactional outbox (no broker yet)

**Status:** Proposed · **Date:** 2026-11-27 · **Revised:** 2026-11-28 (no Kafka; broker deferred)

## Context
Many HR processes span modules (an approved leave affects attendance and payroll; a resignation
triggers asset, IT and finance clearance; every change must reach the audit trail). Synchronous call
chains are fragile, and an event that is lost, or sent for a change that was rolled back, corrupts
downstream data.

The original plan used Kafka. **Decision 2026-11-28: no Kafka for now** (cost, operational weight, no
Windows support for local development). A broker can be added later without changing service code.

## Decision
1. **Transactional outbox in each service's MySQL database** (`common-events`):
   - `EventPublisher.publish(type, subject, data)` inserts into `outbox_event` **in the caller's
     transaction**, via JDBC on the same connection. Committed change ⇔ stored event. Publishing
     outside a transaction is refused.
   - Schema: `docs/design/events-schema.sql` (also shipped in the jar), copied into each service's
     Flyway migrations. Startup fails with instructions when the tables are missing.
2. **Envelope** (`EventEnvelope`): `id` (UUIDv7), `type`, `source`, `tenantId`, `subject`, `time`,
   `correlationId`, `actorId`, `data` (JSON).
   - `type` = `<service>.<aggregate>.<event>.v<n>`, e.g. `corehr.employee.created.v1` (validated).
   - Compatible changes (new fields) keep the version; readers ignore unknown fields. Breaking change → `.v2`.
3. **Delivery inside the service** (`OutboxDispatcher` + background `OutboxWorker`):
   - claim due events with `SELECT … FOR UPDATE SKIP LOCKED` and a lease → safe with many instances;
   - each `EventHandler` runs in its own transaction **as the event's tenant**, and its
     `processed_event(handler, event_id)` row commits with its work → **exactly-once effect per handler**;
   - failure → retry with exponential backoff (5 s doubling, max 1 h); after `max-attempts` (10) the
     event is `DEAD` (the dead-letter queue), kept for inspection and `retryDead(id)`;
   - expired lease (worker crashed) → event reclaimed; delivered events purged after 30 days.
4. **Audit** uses it: every `AuditEvent` becomes `audit.entity.changed.v1` in the same transaction as
   the change (common-audit → common-events).
5. **Across services: HTTP push (decided 2026-11-28, implemented Sprint 3).**
   - Sender: each `hrms.events.http.subscriptions` entry (name, url, event-types patterns, secret) is one
     more outbox handler (`http:<name>`), so pushes get the same retries, backoff, DEAD letters and
     exactly-once-per-subscriber tracking. Only the service's own events are forwarded (no loops).
   - Wire: `POST /internal/events`, body = envelope JSON, headers `X-HRMS-Source`, `X-HRMS-Timestamp`,
     `X-HRMS-Signature: sha256=HMAC(secret, timestamp + "." + body)`; requests older than 5 min are
     rejected. `/internal/**` is never routed by the gateway and is listed in `hrms.security.public-paths`.
   - Receiver (`hrms.events.http.receiver`): verifies the signature for the claimed source, stores the
     event in its own outbox under the same id (a duplicate delivery is acknowledged and stored once),
     returns 202; local handlers then run it as the event's tenant.
   - Backfill / new subscriber: set old events back to PENDING; only handlers that have not processed
     them yet run.
   - A broker (RabbitMQ, SQS/SNS, Kafka) can replace the HTTP plug-in later without touching services.

## Consequences
- ✅ No broker to run or pay for; events are never lost and never sent for rolled-back work.
- ✅ The same code works unchanged when a broker is added.
- ⚠️ No replay/fan-out across services yet; a new service cannot rebuild state from history until a
  transport exists (bulk-sync APIs fill the gap).
- ⚠️ Outbox tables grow with traffic; retention purge and the `(status, next_attempt_at)` index keep
  polling cheap. Monitor `DEAD` events.
