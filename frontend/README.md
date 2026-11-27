# HRMS Frontend

React 18 + TypeScript + Vite.

```bash
npm install
npm run dev        # http://localhost:5173 (proxies /api to localhost:8081)
npm test
npm run lint
npm run build
```

Commit `package-lock.json` after the first `npm install` so CI uses `npm ci`.

## Folder structure

```
src/
  app/          # app shell, providers, routing, global styles
  features/     # one folder per business feature (employees, leave, payroll, ...)
  shared/       # reusable UI components, hooks, API client, utils (Sprint 3)
  test/         # test setup
```

Coming in Sprint 3: routing, Keycloak OIDC login, TanStack Query, generated API client (orval), UI kit, i18n.
