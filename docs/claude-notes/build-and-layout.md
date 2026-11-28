---
name: build-and-layout
description: "HRMS project uses Maven (not Gradle); backend code under backend/, React under frontend/"
metadata:
  type: feedback
  modified: 2026-11-27T17:21:48.249Z
---

Use **Maven** for the Spring Boot backend — the user rejected Gradle files and asked to remove Gradle entirely (2026-11-27).
Repo layout chosen by the user: `backend/` (Maven multi-module: services + shared libs) and `frontend/` (React + TS) at the repo root; `docs/` holds plans/ADRs/FRDs.

**Why:** explicit user preference; they created the backend/ and frontend/ folders themselves.
**How to apply:** never introduce Gradle files; add new services/libs as Maven modules in backend/pom.xml. See [[hrms-project-overview]].
