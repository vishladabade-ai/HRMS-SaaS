---
name: frontend-ui-standard
description: "HRMS frontend uses Ant Design 6 (user's choice); the user expects production-level UI and wants every function tested in a real browser before work is called done"
metadata:
  type: feedback
  modified: 2026-11-28T11:14:11.752Z
---

- **UI library:** Ant Design 6 (antd 6.7.0, @ant-design/icons 6.3.4), chosen by the user on 2026-11-28 over shadcn/ui. Build every module's screens from it, using the shared pieces in `frontend/src/shared/ui`, the theme in `src/app/theme.ts` and `Providers`. Do not hand-roll tables, pagination, forms or dialogs.
- **The user's standard:** they rejected the first hand-made UI as "not good" and its pagination as poor, and asked for a production-level design that is not simple.
  - Data tables need numbered pagination, rows per page, jump-to-page and an "x–y of N" total, all handled on the server.
  - Every screen needs loading, empty and error states with retry.
- **Testing expectation:** the user asked me to test each function myself. Before reporting UI work as done:
  - drive every function in headless Edge with real mouse and keyboard, and take screenshots to review the design;
  - also run the vitest component tests.
  
  Testing found real bugs that unit tests alone had missed: a native `type=email` check silently blocked submit (antd Form needs `noValidate`), and Clear left the form marked as dirty.

**Why:** the user judges the work by how it looks and works in the browser, not by passing unit tests.
**How to apply:** for new screens, use antd components and include a browser test pass with screenshots in the report. Coding standards name Playwright for end-to-end tests, so move the browser checks into Playwright in the repo when practical. See [[local-dev-gotchas]] and [[coding-standards]].
