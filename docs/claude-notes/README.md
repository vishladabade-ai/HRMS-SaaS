# Claude working notes

Notes the AI assistant kept while building this project (moved here from its local memory on 2026-11-28 when switching Claude accounts). The full, up-to-date picture is in [`../HANDOFF.md`](../HANDOFF.md); these are the short rule cards behind it.

- [Build tool & repo layout](build-and-layout.md): Maven only (no Gradle); backend/ + frontend/ + docs/
- [HRMS project overview](hrms-project-overview.md): stack, sprint plan location, platform phasing
- [Coding standards](coding-standards.md): never change existing code/response format; use "coding strands.md" only for new work
- [Local dev gotchas](local-dev-gotchas.md): Vite empty-file cache on Windows, orphan node after stopping tasks, headless Edge UI smoke test, Ant Design in jsdom
- [Frontend UI standard](frontend-ui-standard.md): Ant Design 6 chosen; production-level UI; test every function in a real browser before done
