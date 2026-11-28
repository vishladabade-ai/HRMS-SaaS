---
name: local-dev-gotchas
description: "Windows local-dev traps: Vite caching a new file as empty, TaskStop leaving orphan node/java, how to smoke-test the UI headlessly"
metadata:
  type: project
  modified: 2026-11-28T06:11:39.490Z
---

Windows local-dev traps seen on this project (2026-11-28):

- **Vite can cache a newly created file as empty.** It reads the file at 0 bytes and the watcher misses the write that fills it. The browser then shows a blank page with "module does not provide an export named X". Tests and `npm run build` still pass. Check: `curl http://localhost:5173/src/<file>` for every new file. Fix: restart Vite.
- **Stopping a background `npm run dev` task kills only the shell wrapper.** The `node ...vite.js` process keeps port 5173. Find it with `netstat -ano | grep :5173`, then Stop-Process the PID. Java services can lock their jars the same way (see [[build-and-layout]]).
- **UI smoke test without a browser tool:** use headless Edge (`C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe --headless=new --remote-debugging-port=N`) plus a Node 22 DevTools-protocol script that signs in through identity-service and opens each route. `--dump-dom --enable-logging=stderr` is a quick way to catch "Uncaught" errors.

**Why:** the user saw a blank page that every automated check had missed.
**How to apply:** after adding frontend files while Vite is running, check the served modules or reload Vite. Run the headless smoke test before reporting UI work as done.

- **Ant Design in jsdom (vitest):** it is slow and flaky by default. `src/test/setup.ts` replaces `getComputedStyle` with a cheap version, and `theme.ts` turns animations off when Vite's mode is test; together they make it about 10× faster. Pagination clicks must target the link inside the page item. Use `desktopScreen()` from `src/test/screen.ts` for desktop layouts.
