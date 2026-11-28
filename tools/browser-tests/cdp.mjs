// Minimal DevTools-protocol helper for headless Edge smoke tests.
import { writeFileSync } from 'node:fs';

export async function connect(port) {
  const targets = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  const page = targets.find((t) => t.type === 'page');
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((r) => ws.addEventListener('open', r, { once: true }));
  let nextId = 1;
  const pending = new Map();
  const handlers = new Map();
  const errors = [];
  ws.addEventListener('message', (m) => {
    const msg = JSON.parse(m.data);
    if (msg.id && pending.has(msg.id)) {
      pending.get(msg.id)(msg);
      pending.delete(msg.id);
      return;
    }
    if (msg.method === 'Runtime.exceptionThrown') {
      errors.push(msg.params.exceptionDetails.exception?.description ?? msg.params.exceptionDetails.text);
    }
    if (msg.method === 'Runtime.consoleAPICalled' && msg.params.type === 'error') {
      errors.push('console.error: ' + msg.params.args.map((a) => a.value ?? a.description).join(' ').slice(0, 300));
    }
    handlers.get(msg.method)?.(msg.params);
  });
  const send = (method, params = {}) =>
    new Promise((resolve) => {
      const id = nextId++;
      pending.set(id, resolve);
      ws.send(JSON.stringify({ id, method, params }));
    });
  const evaluate = async (expression) =>
    (await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })).result?.result?.value;
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const waitFor = async (expression, timeoutMs = 20000) => {
    const end = Date.now() + timeoutMs;
    while (Date.now() < end) {
      try {
        if (await evaluate(expression)) return true;
      } catch {
        // page navigating
      }
      await sleep(200);
    }
    return false;
  };
  const text = (max = 500) => evaluate(`document.body.innerText.replace(/\\s+/g,' ').slice(0, ${max})`);
  /** Clicks the first visible button/link/menu item whose text is exactly `label`. */
  const click = (label, selector = 'button, a, [role=menuitem], li, .ant-pagination-item, label') =>
    evaluate(`(() => {
      const els = [...document.querySelectorAll(${JSON.stringify(selector)})]
        .filter(e => e.offsetParent !== null && e.innerText.trim() === ${JSON.stringify(label)});
      if (!els.length) return false; els[0].click(); return true; })()`);
  const clickSelector = (selector) =>
    evaluate(`(() => { const e = document.querySelector(${JSON.stringify(selector)}); if (!e) return false; e.click(); return true; })()`);
  /** Types into a React-controlled input (native setter + input event). */
  const typeInto = (selector, value) =>
    evaluate(`(() => {
      const el = document.querySelector(${JSON.stringify(selector)}); if (!el) return false;
      const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, ${JSON.stringify(value)});
      el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true }));
      return true; })()`);
  const viewport = (width, height, mobile = false) =>
    send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile });
  const darkMode = (on) =>
    send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: on ? 'dark' : 'light' }] });
  const screenshot = async (file) => {
    const r = await send('Page.captureScreenshot', { format: 'png' });
    writeFileSync(file, Buffer.from(r.result.data, 'base64'));
  };
  const on = (method, handler) => handlers.set(method, handler);
  /** SPA navigation that keeps the in-memory session. */
  const go = (path) =>
    evaluate(`window.history.pushState({}, '', ${JSON.stringify(path)}); window.dispatchEvent(new PopStateEvent('popstate')); true`);
  await send('Runtime.enable');
  await send('Page.enable');
  return { send, evaluate, waitFor, text, click, clickSelector, typeInto, viewport, darkMode, screenshot, on, go, sleep, errors, close: () => ws.close() };
}

/** Signs in through the real identity-service login page; throws with the step that failed. */
export async function signIn(b, email, password, startUrl = "http://localhost:5173/") {
  const step = async (name, ok) => { if (!(await ok)) throw new Error("signIn failed at: " + name + " (" + (await b.evaluate("location.href")) + ")"); };
  await b.send("Page.navigate", { url: startUrl });
  await step("sign-in page", b.waitFor("document.body.innerText.includes(\"Sign in to HRMS\") && !!document.querySelector(\"main button.ant-btn-primary\")"));
  await b.sleep(300);
  const { clickAt } = await import("./real-input.mjs");
  await clickAt(b, "document.querySelector(\"main button.ant-btn-primary\")");
  await step("identity login form", b.waitFor("location.host === \"localhost:8083\" && !!document.querySelector(\"input[name=username]\")", 20000));
  await b.typeInto("input[name=username]", email);
  await b.typeInto("input[name=password]", password);
  await b.evaluate("document.querySelector(\"form\").submit(); true");
  await step("back in the app", b.waitFor("location.host === \"localhost:5173\" && !!document.querySelector(\".ant-layout-sider, button[aria-label=\\\"Open menu\\\"]\")", 25000));
  return true;
}
