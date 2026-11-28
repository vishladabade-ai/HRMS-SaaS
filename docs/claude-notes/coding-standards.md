---
name: coding-standards
description: "Do not change what is already built; use \"coding strands.md\" only for new work/gaps"
metadata:
  type: feedback
  modified: 2026-11-28T05:06:44.377Z
---

User rules (2026-11-28, two corrections in a row):
1. "always follow coding strands.md" (repo root) — then
2. "keep your existing response" and "if you want something, take from coding strands.md; otherwise what you created, don't change."

So: **existing code and conventions stay as they are** (ADR 0004 response `{data, meta, traceId}` / `{error, traceId}`, camelCase, page/size/sort/filter=field:op:value, existing status codes, plain logs, libraries' behaviour). Do not refactor existing code to match the doc.
Use `coding strands.md` as the source for **new** things not yet decided — e.g. test scenarios §11.3 (valid, invalid, missing, unauthorized, forbidden, cross-tenant, duplicate, not-found, concurrency, boundary), audit/history, DB constraints/indexes, never logging secrets/PII, background-job rules, the §20 PR checklist.

**Why:** explicit user instruction after I started changing the response contract (they rejected it).
**How to apply:** before modifying any existing file's behaviour, ask; new modules follow existing patterns first, the doc second. See [[hrms-project-overview]].
