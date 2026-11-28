# Browser tests (headless Edge, DevTools protocol)

The functional browser test used to verify the UI in Sprint 3: **60 checks of every function**, driven with real mouse and keyboard input. It passed 60/60 on repeated runs (2026-11-28). These scripts are a stop-gap; the plan is to port them to **Playwright** under `frontend/e2e/` (see `docs/HANDOFF.md` §9 and §12).

| Script | What it does |
|---|---|
| `cdp.mjs` | DevTools helper: connect, evaluate, wait, screenshot, viewport/dark mode, and a `signIn` helper that goes through the real identity-service login |
| `real-input.mjs` | Real mouse clicks, typing, keys and antd Select picking |
| `e2e-functions.mjs` | The 60-check functional test: auth, dashboard, tenant list (paging over 137 generated rows through request interception), sort, filter, search, empty and error states, detail edit/suspend/reactivate/resend, register validation and server errors, unsaved warning, plans, sidebar, phone drawer, sign-out, tenant-admin permissions |
| `ui-tour.mjs` | Screenshots of every screen (desktop, phone, dark) for design review |
| `invite-owner.mjs`, `invite-accept.mjs` | Invitation flow: the owner resends an invite; the invitee sets a password and lands signed in |

## Run

Prerequisites: MySQL, the services, the gateway and Vite running (`docs/HANDOFF.md` §11), with Node 22.

```bash
EDGE="/c/Program Files (x86)/Microsoft/Edge/Application/msedge.exe"
"$EDGE" --headless=new --disable-gpu --no-first-run --hide-scrollbars \
  --user-data-dir="$(mktemp -d)" --remote-debugging-port=9341 about:blank &
mkdir -p /tmp/shots
node tools/browser-tests/e2e-functions.mjs 9341 /tmp/shots     # prints PASS/FAIL per check, exit 1 on failure
node tools/browser-tests/ui-tour.mjs 9341 /tmp/shots           # screenshots
```

The invitation scripts take a tenant id and an invite link, from the identity-service log line `DEV ONLY - invitation for …`.

**Data note:** `e2e-functions.mjs` edits Umbrella Corporation's name and then restores it, and suspends and reactivates it, against the real local backend. It signs in with the local development accounts.
