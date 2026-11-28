// Real mouse and keyboard input through the DevTools protocol (what a user's hardware would send).

/** Clicks the centre of the element the JS expression returns. */
export async function clickAt(b, elementExpr) {
  const rect = await b.evaluate(`(() => { const e = (${elementExpr}); if (!e) return null;
    e.scrollIntoView({ block: 'center' }); const r = e.getBoundingClientRect();
    return { x: r.left + r.width / 2, y: r.top + r.height / 2 }; })()`);
  if (!rect) return false;
  for (const type of ['mouseMoved', 'mousePressed', 'mouseReleased']) {
    await b.send('Input.dispatchMouseEvent', { type, x: rect.x, y: rect.y, button: 'left', clickCount: 1 });
  }
  await b.sleep(150);
  return true;
}

/** An element by its visible text (exact), optionally within a CSS selector. */
export const byText = (text, selector = '*') =>
  `[...document.querySelectorAll(${JSON.stringify(selector)})].filter(e => e.offsetParent !== null && e.children.length === 0 && e.textContent.trim() === ${JSON.stringify(text)}).pop()?.closest('button,a,li,[role=option],.ant-select-item,label,th,div') ?? null`;

export async function typeReal(b, elementExpr, text, { clear = true } = {}) {
  await b.evaluate(`(() => { const e = (${elementExpr}); e.focus(); ${clear ? 'e.select && e.select();' : ''} return true; })()`);
  if (clear) await key(b, 'Backspace');
  await b.send('Input.insertText', { text });
  await b.sleep(100);
}

const KEYS = { Enter: 13, Backspace: 8, Escape: 27, Tab: 9 };
export async function key(b, name) {
  const code = KEYS[name];
  await b.send('Input.dispatchKeyEvent', { type: 'keyDown', key: name, code: name, windowsVirtualKeyCode: code, ...(name === 'Enter' ? { text: '\r' } : {}) });
  await b.send('Input.dispatchKeyEvent', { type: 'keyUp', key: name, code: name, windowsVirtualKeyCode: code });
  await b.sleep(100);
}

/** Chooses an option in an antd Select identified by the aria-label of its input. */
export async function chooseOption(b, ariaLabel, optionText) {
  await clickAt(b, `document.querySelector('[aria-label=${JSON.stringify(ariaLabel)}]')?.closest('.ant-select')`);
  await b.waitFor(`!!document.querySelector('.ant-select-dropdown:not(.ant-select-dropdown-hidden)')`, 5000);
  return clickAt(
    b,
    `[...document.querySelectorAll('.ant-select-dropdown:not(.ant-select-dropdown-hidden) .ant-select-item-option')].find(o => o.textContent.trim() === ${JSON.stringify(optionText)})`,
  );
}
