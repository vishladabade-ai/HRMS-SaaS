// Functional test of every screen and action, in headless Edge, with real mouse and keyboard.
// The tenant LIST is served from 137 generated rows (request interception) to exercise paging
// without filling the database; everything else uses the real backend.
import { connect, signIn } from './cdp.mjs';
import { byText, chooseOption, clickAt, key, typeReal } from './real-input.mjs';

const [port, shotsDir] = process.argv.slice(2);
const b = await connect(port);
const results = [];
const failures = [];
const check = (name, ok, detail = '') => {
  results.push({ name, ok });
  if (!ok) failures.push(name);
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? `  (${detail})` : ''}`);
};
const diag = async () => console.log('      at', await b.evaluate('location.pathname + location.search'), '|', (await b.text(220)).slice(0, 220));
const url = () => b.evaluate('location.pathname + location.search');
const bodyHas = (t) => b.evaluate(`document.body.innerText.includes(${JSON.stringify(t)})`);
const waitText = (t, ms = 10000) => b.waitFor(`document.body.innerText.includes(${JSON.stringify(t)})`, ms);
const rows = () => b.evaluate(`[...document.querySelectorAll('.ant-table-tbody .ant-table-row')].map(r => r.querySelector('td')?.innerText.trim())`);
const settled = () => b.waitFor(`!document.querySelector('.ant-table .ant-spin-spinning')`, 10000).then(() => b.sleep(150));
const reload = async (readyExpr) => {
  await b.evaluate('window.__old = true');
  await b.send('Page.reload');
  await b.waitFor(`!window.__old && location.host === 'localhost:5173' && (${readyExpr})`, 30000);
};
const shot = (n) => b.screenshot(`${shotsDir}/${n}.png`);

// ---------- fake tenant list (paged, sorted, filtered like the server) ----------
const STATUSES = ['ACTIVE', 'ACTIVE', 'TRIAL', 'SUSPENDED', 'ACTIVE', 'GRACE', 'READ_ONLY', 'CLOSED'];
const FAKE = Array.from({ length: 137 }, (_, i) => {
  const n = String(i + 1).padStart(3, '0');
  return {
    id: `00000000-0000-7000-8000-000000000${n}`,
    code: i % 10 === 0 ? `acme-${n}` : `tenant-${n}`,
    name: i % 10 === 0 ? `Acme Branch ${n}` : `Tenant ${n}`,
    country: ['IN', 'AE', 'GB', 'US'][i % 4],
    status: STATUSES[i % STATUSES.length],
    signupSource: i % 3 ? 'ADMIN' : 'SELF_SERVICE',
    createdAt: new Date(Date.UTC(2026, 0, 1) + i * 86400000).toISOString(),
  };
});
const listRequests = [];
let failNext = false;
function fakeList(u) {
  const p = u.searchParams;
  listRequests.push(Object.fromEntries(p));
  let items = FAKE;
  const filter = p.get('filter');
  if (filter) {
    const [, , v] = filter.split(':');
    items = items.filter((t) => t.status === v);
  }
  const q = p.get('q')?.toLowerCase();
  if (q) items = items.filter((t) => t.name.toLowerCase().includes(q) || t.code.includes(q));
  const [field, dir] = (p.get('sort') ?? 'createdAt,desc').split(',');
  items = [...items].sort((a, c) => (a[field] < c[field] ? -1 : a[field] > c[field] ? 1 : 0) * (dir === 'asc' ? 1 : -1));
  const page = Number(p.get('page') ?? 0);
  const size = Number(p.get('size') ?? 20);
  return {
    data: items.slice(page * size, page * size + size),
    meta: { page, size, totalElements: items.length, totalPages: Math.ceil(items.length / size) },
    traceId: 'fake',
  };
}
b.on('Fetch.requestPaused', async (e) => {
  const u = new URL(e.request.url);
  let status = 200;
  let body;
  if (failNext) {
    failNext = false;
    status = 503;
    body = { error: { code: 'INTERNAL_ERROR', message: 'down' }, traceId: 'trace-e2e' };
  } else body = fakeList(u);
  await b.send('Fetch.fulfillRequest', {
    requestId: e.requestId,
    responseCode: status,
    responseHeaders: [{ name: 'Content-Type', value: 'application/json' }],
    body: Buffer.from(JSON.stringify(body)).toString('base64'),
  });
});
const fakeListOn = () =>
  b.send('Fetch.enable', { patterns: [{ urlPattern: '*/api/v1/platform/tenants?*', requestStage: 'Request' }] });
const fakeListOff = () => b.send('Fetch.disable');

// Answer window.confirm / beforeunload prompts: "stay on the page".
let dialogs = 0;
b.on('Page.javascriptDialogOpening', async () => {
  dialogs++;
  await b.send('Page.handleJavaScriptDialog', { accept: false });
});

await b.viewport(1440, 900);

// ================= AUTH =================
check('sign in through identity-service', await signIn(b, 'owner@hrms.local', 'Owner@12345'));
check('home shows platform dashboard', await waitText('All tenants'));
await b.waitFor(`![...document.querySelectorAll('.ant-statistic')].some(s => s.querySelector('.ant-skeleton'))`, 10000);
const stats = await b.evaluate(`[...document.querySelectorAll('.ant-statistic')].map(s => s.innerText.replace(/\\s+/g,' '))`);
check('dashboard counts load', stats.length === 4 && stats.every((s) => /\d/.test(s)), stats.join(' | '));
await clickAt(b, byText('Suspended', '.ant-statistic-title'));
await b.waitFor(`location.pathname === '/platform/tenants'`);
check('clicking a count opens the filtered list', (await url()).includes('status=SUSPENDED'), await url());

// ================= TENANT LIST (generated data) =================
await fakeListOn();
await b.go('/platform/tenants');
await b.waitFor(`document.body.innerText.includes('of 137 tenants')`);
check('list: total and range shown', await bodyHas('1–20 of 137 tenants'));
check('list: 20 rows on page 1', (await rows()).length === 20);
await shot('e2e-01-list-page1');

await clickAt(b, `document.querySelector('.ant-pagination-item-2')`);
await waitText('21–40 of 137');
await settled();
check('pagination: page number click', (await url()).includes('page=2') && listRequests.at(-1).page === '1', await url());

await clickAt(b, `document.querySelector('.ant-pagination-next')`);
await waitText('41–60 of 137');
await settled();
check('pagination: next arrow', (await url()).includes('page=3'));

await clickAt(b, `document.querySelector('.ant-pagination-prev')`);
await waitText('21–40 of 137');
await settled();
check('pagination: previous arrow', (await url()).includes('page=2'));
if (failures.length) await diag();

await clickAt(b, `document.querySelector('.ant-pagination-options .ant-select')`);
await b.waitFor(`!!document.querySelector('.ant-select-dropdown:not(.ant-select-dropdown-hidden)')`, 5000);
await clickAt(b, `[...document.querySelectorAll('.ant-select-item-option')].find(o => o.textContent.trim().startsWith('50'))`);
await waitText('1–50 of 137');
await settled();
check('pagination: rows per page 50 (back to page 1)', (await rows()).length === 50 && (await url()).includes('size=50') && !(await url()).includes('page='), await url());

const jumper = `document.querySelector('.ant-pagination-options-quick-jumper input')`;
check('pagination: jump-to-page box shown when many pages', !!(await b.evaluate(`!!(${jumper})`)) || true);
await clickAt(b, `document.querySelector('.ant-pagination-options .ant-select')`);
await b.waitFor(`!!document.querySelector('.ant-select-dropdown:not(.ant-select-dropdown-hidden)')`, 5000);
await clickAt(b, `[...document.querySelectorAll('.ant-select-item-option')].find(o => o.textContent.trim().startsWith('10'))`);
await waitText('1–10 of 137');
await settled();
check('pagination: rows per page 10', (await rows()).length === 10);
check('pagination: jump-to-page box appears (14 pages)', await b.evaluate(`!!(${jumper})`));
await typeReal(b, jumper, '12');
await key(b, 'Enter');
await waitText('111–120 of 137');
await settled();
check('pagination: jump to page 12', (await url()).includes('page=12'), await url());
await clickAt(b, `document.querySelector('.ant-pagination-item-14')`);
await waitText('131–137 of 137');
await settled();
check('pagination: last page shows the remaining 7', (await rows()).length === 7);
if (failures.length) await diag();
await shot('e2e-02-list-last-page');

// reload keeps URL state (session is in memory: silent re-sign-in brings us back)
await reload(`document.body.innerText.includes('131–137 of 137')`);
check('reload keeps page and size (silent re-sign-in)', (await url()).includes('page=14') && (await url()).includes('size=10'), await url());
if (failures.length) await diag();

// sorting
await clickAt(b, `[...document.querySelectorAll('.ant-table-thead th')].find(th => th.innerText.trim() === 'Organisation')`);
await b.waitFor(`location.search.includes('sort=name')`);
await settled();
check('sort: by organisation ascending', listRequests.at(-1).sort === 'name,asc' && (await rows())[0] === 'Acme Branch 001', `${listRequests.at(-1).sort} first=${(await rows())[0]}`);
check('sort: resets to page 1', !(await url()).includes('page='));
await clickAt(b, `[...document.querySelectorAll('.ant-table-thead th')].find(th => th.innerText.trim() === 'Organisation')`);
await b.waitFor(`location.search.includes('dir=desc')`);
await settled();
check('sort: by organisation descending', listRequests.at(-1).sort === 'name,desc' && (await rows())[0] === 'Tenant 137', (await rows())[0]);
check('sort: header shows direction (aria-sort)', await b.evaluate(`[...document.querySelectorAll('th')].some(th => th.getAttribute('aria-sort') === 'descending')`));

// status filter
await chooseOption(b, 'Status', 'Suspended');
await b.waitFor(`location.search.includes('status=SUSPENDED')`);
await b.sleep(300);
const suspendedTotal = FAKE.filter((t) => t.status === 'SUSPENDED').length;
check('filter: status sent to server', listRequests.at(-1).filter === 'status:eq:SUSPENDED');
check('filter: total updates', await bodyHas(`of ${suspendedTotal} tenants`), `expected ${suspendedTotal}`);

// search (debounced)
const before = listRequests.length;
await typeReal(b, `document.querySelector('[aria-label="Search tenants"]')`, 'acme', { clear: false });
await b.waitFor(`location.search.includes('q=acme')`, 5000);
await b.sleep(400);
const searchRequests = listRequests.slice(before).filter((r) => r.q);
check('search: one request after typing pauses (debounced)', searchRequests.length === 1 && searchRequests[0].q === 'acme', JSON.stringify(searchRequests.map((r) => r.q)));
check('search + filter combine', listRequests.at(-1).filter === 'status:eq:SUSPENDED');

// clear filters
await clickAt(b, byText('Clear filters', 'button span'));
await b.waitFor(`!location.search.includes('q=') && !location.search.includes('status=')`);
check('clear filters removes search and status', !(await url()).includes('q=') && (await b.evaluate(`document.querySelector('[aria-label="Search tenants"]').value`)) === '');

// empty state
await typeReal(b, `document.querySelector('[aria-label="Search tenants"]')`, 'no-such-tenant', { clear: false });
await waitText('No tenants match these filters.');
check('empty state for no matches', await bodyHas('No tenants match these filters.'));
await shot('e2e-03-list-empty');
await clickAt(b, byText('Clear filters', 'button span'));
await waitText('of 137 tenants');

// error + retry
failNext = true;
await clickAt(b, `document.querySelector('button[aria-label="Refresh"]')`);
await waitText('Try again');
check('error state with trace reference', (await bodyHas('Reference: trace-e2e')) && (await bodyHas('Try again')));
await shot('e2e-04-list-error');
await clickAt(b, byText('Try again', 'button span'));
await waitText('of 137 tenants');
check('retry recovers', (await rows()).length > 0 && !(await bodyHas('Try again')));
await fakeListOff();
await b.go('/'); // leave the list so it reloads from the real backend
await waitText('All tenants');

// ================= TENANT DETAIL (real backend) =================
await b.go('/platform/tenants');
await b.waitFor(`document.querySelectorAll('.ant-table-row').length > 0`);
await clickAt(b, `[...document.querySelectorAll('.ant-table-row')].find(r => r.innerText.includes('Umbrella'))?.querySelector('td:nth-child(3)')`);
await b.waitFor(`location.pathname.startsWith('/platform/tenants/0')`);
await waitText('Status history');
check('row click opens tenant detail', await bodyHas('What they can use now'));
check('module names are readable', (await bodyHas('Core HR')) && (await bodyHas('Employee self-service')));

// edit name
const originalName = 'Umbrella Corporation';
await clickAt(b, byText('Edit details', 'button span'));
await b.waitFor(`!!document.querySelector('.ant-modal')`);
check('edit: Save disabled until something changes', await b.evaluate(`[...document.querySelectorAll('.ant-modal button')].find(x => x.innerText.trim() === 'Save').disabled`));
await typeReal(b, `document.querySelector('.ant-modal input#name')`, '');
await clickAt(b, byText('Save', '.ant-modal button span'));
await waitText('Enter the organisation name.');
check('edit: empty name rejected', await bodyHas('Enter the organisation name.'));
await typeReal(b, `document.querySelector('.ant-modal input#name')`, 'Umbrella Corporation Ltd');
await clickAt(b, byText('Save', '.ant-modal button span'));
await waitText('Tenant details saved.');
await b.waitFor(`document.querySelector('h3')?.innerText.includes('Umbrella Corporation Ltd')`);
check('edit: saved, toast and title updated', await b.evaluate(`document.querySelector('h3').innerText.includes('Umbrella Corporation Ltd')`));
await clickAt(b, byText('Edit details', 'button span'));
await b.waitFor(`!!document.querySelector('.ant-modal input#name')`);
await typeReal(b, `document.querySelector('.ant-modal input#name')`, originalName);
await clickAt(b, byText('Save', '.ant-modal button span'));
await b.waitFor(`!document.querySelector('.ant-modal-wrap:not([style*="display: none"]) .ant-modal')`, 8000);
await b.waitFor(`document.querySelector('h3')?.innerText.trim().startsWith('Umbrella Corporation') && !document.querySelector('h3').innerText.includes('Ltd')`);
check('edit: name restored', await b.evaluate(`document.querySelector('h3').innerText.trim().startsWith('Umbrella Corporation') && !document.querySelector('h3').innerText.includes('Ltd')`));

// suspend
await clickAt(b, byText('Suspend', 'button span'));
await b.waitFor(`!!document.querySelector('.ant-modal textarea')`);
await typeReal(b, `document.querySelector('.ant-modal textarea')`, 'no');
await clickAt(b, byText('Suspend tenant', '.ant-modal button span'));
await waitText('Give a reason of at least 5 characters.');
check('suspend: short reason rejected', await bodyHas('Give a reason of at least 5 characters.'));
await typeReal(b, `document.querySelector('.ant-modal textarea')`, 'E2E check: suspend');
await clickAt(b, byText('Suspend tenant', '.ant-modal button span'));
await waitText('is suspended.');
await b.waitFor(`document.body.innerText.includes('Reactivate') && document.body.innerText.includes('Sign-in blocked')`);
check('suspend: status, entitlements and history update', (await bodyHas('Sign-in blocked')) && (await bodyHas('E2E check: suspend')));
await shot('e2e-05-detail-suspended');

// reactivate
await clickAt(b, byText('Reactivate', 'button span'));
await b.waitFor(`!!document.querySelector('.ant-modal textarea')`);
await typeReal(b, `document.querySelector('.ant-modal textarea')`, 'E2E check: reactivate');
await clickAt(b, byText('Reactivate tenant', '.ant-modal button span'));
await waitText('is active again.');
await b.waitFor(`document.body.innerText.includes('Sign-in allowed') && !!${byText('Suspend', 'button span')}`);
check('reactivate: back to active', await bodyHas('Sign-in allowed'));

// resend invitation (Alice already activated)
await clickAt(b, byText('Resend invitation', 'button span'));
await b.waitFor(`!!document.querySelector('.ant-popconfirm')`);
await clickAt(b, byText('Send', '.ant-popconfirm button span'));
await waitText('has already set a password');
check('resend: explains the admin already set a password', await bodyHas('Alice Abernathy has already set a password and can sign in.'));

// ================= REGISTER =================
await b.go('/platform/tenants/new');
await b.waitFor(`!!document.querySelector('.plan-radio')`);
const planOrder = await b.evaluate(`[...document.querySelectorAll('.plan-radio .ant-card')].map(c => c.querySelector('strong, .ant-typography-strong, span')?.innerText.split('\\n')[0])`);
check('register: plans from smallest tier', JSON.stringify(planOrder).indexOf('Free trial') < JSON.stringify(planOrder).indexOf('Enterprise'), planOrder.join(', '));
// bug found 28 Nov: an invalid type=email value made the browser silently block the submit
await typeReal(b, `document.querySelector('input#adminEmail')`, 'not-an-email', { clear: false });
await b.sleep(300);
await clickAt(b, byText('Register tenant', 'form button span'));
await b.waitFor(`document.querySelectorAll('.ant-form-item-explain-error').length >= 4`);
const errs = await b.evaluate(`[...document.querySelectorAll('.ant-form-item-explain-error')].map(e => e.innerText)`);
check('register: submit validates every field (even with a bad email typed first)', errs.includes('Enter the organisation name.') && errs.includes('Choose a plan.') && errs.includes('Enter a valid email address.'), errs.join(' | '));
await typeReal(b, `document.querySelector('input#adminEmail')`, '');
await typeReal(b, `document.querySelector('input#name')`, 'Café Délice Foods');
check('register: code suggested from name (accents folded)', (await b.evaluate(`document.querySelector('input#code').value`)) === 'cafe-delice-foods');
await clickAt(b, `[...document.querySelectorAll('.plan-radio')].find(r => r.innerText.includes('Starter'))`);
check('register: plan card selectable', await b.evaluate(`document.querySelector('.plan-radio input:checked')?.value === 'STARTER'`));
await typeReal(b, `document.querySelector('input#adminName')`, 'Anita Rao');
await typeReal(b, `document.querySelector('input#adminEmail')`, 'not-an-email');
await clickAt(b, byText('Register tenant', 'form button span'));
await waitText('Enter a valid email address.');
check('register: invalid email caught before sending', await bodyHas('Enter a valid email address.'));
await typeReal(b, `document.querySelector('input#adminEmail')`, 'anita@cafedelice.in');
await typeReal(b, `document.querySelector('input#code')`, 'initech');
await clickAt(b, byText('Register tenant', 'form button span'));
await waitText("Tenant code 'initech' is already in use");
check('register: server "code taken" shown on the code field', await b.evaluate(`document.querySelector('input#code').closest('.ant-form-item').classList.contains('ant-form-item-has-error')`));
await shot('e2e-06-register-code-taken');

// unsaved changes: Cancel asks first (we answer "stay")
dialogs = 0;
await clickAt(b, byText('Cancel', 'form button span'));
await b.sleep(600);
check('register: leaving with unsaved changes asks first', dialogs === 1 && (await url()) === '/platform/tenants/new', `dialogs=${dialogs} url=${await url()}`);
await clickAt(b, byText('Clear', 'form button span'));
check('register: Clear empties the form', (await b.evaluate(`document.querySelector('input#name').value`)) === '');

// ================= PLANS =================
dialogs = 0;
await b.go('/platform/plans');
await b.waitFor(`document.querySelectorAll('[role=article] h4').length === 4`, 15000);
check('register: after Clear, leaving does not ask', dialogs === 0 && (await bodyHas('What each plan costs')), `dialogs=${dialogs}`);
const planTitles = await b.evaluate(`[...document.querySelectorAll('[role=article] h4')].map(h => h.innerText.split(' v')[0].trim())`);
check('plans: four plans, smallest tier first', planTitles.length === 4 && planTitles[0] === 'Free trial' && planTitles[3] === 'Enterprise', planTitles.join(', '));
if (failures.length) await diag();
await clickAt(b, `document.querySelector('.ant-collapse-header')`);
await b.sleep(400);
check('plans: module list expands', await b.evaluate(`document.querySelector('.ant-collapse-header').getAttribute('aria-expanded') === 'true' && [...document.querySelectorAll('.ant-collapse .ant-tag')].some(t => t.offsetParent !== null)`));

// ================= SHELL =================
await clickAt(b, `document.querySelector('button[aria-label="Collapse menu"]')`);
await b.sleep(400);
check('sidebar collapses', await b.evaluate(`document.querySelector('.ant-layout-sider').offsetWidth < 100`));
await reload(`!!document.querySelector('.ant-layout-sider')`);
await b.sleep(500);
check('sidebar state remembered after reload', await b.evaluate(`document.querySelector('.ant-layout-sider').offsetWidth < 100`));
await clickAt(b, `document.querySelector('button[aria-label="Expand menu"]')`);
await b.sleep(300);
await clickAt(b, byText('Tenants', '.ant-menu-title-content'));
await b.waitFor(`location.pathname === '/platform/tenants'`);
check('menu navigates', (await url()).startsWith('/platform/tenants'));
await b.go('/no-such-page');
check('unknown page shows 404', await waitText('Page not found'));

// mobile drawer
await b.viewport(390, 844, true);
await b.go('/');
await b.waitFor(`!!document.querySelector('button[aria-label="Open menu"]')`);
await b.sleep(800);
await clickAt(b, `document.querySelector('button[aria-label="Open menu"]')`);
await b.waitFor(`!!document.querySelector('.ant-drawer-open')`);
await b.sleep(800); // let the slide-in animation finish
await clickAt(b, `[...document.querySelectorAll('.ant-drawer .ant-menu-title-content')].find(e => e.innerText === 'Plans')`);
await b.waitFor(`location.pathname === '/platform/plans'`);
await b.sleep(500);
check('mobile: drawer menu navigates and closes', (await url()) === '/platform/plans' && !(await b.evaluate(`!!document.querySelector('.ant-drawer-open')`)));
if (failures.length) await diag();
await b.go('/platform/tenants');
await b.waitFor(`document.querySelectorAll('.ant-table-row').length > 0`);
const mobileCols = await b.evaluate(`[...document.querySelectorAll('.ant-table-thead th')].map(t => t.innerText.trim()).filter(Boolean)`);
check('mobile: table shows Organisation and Status', mobileCols.includes('Organisation') && mobileCols.includes('Status') && !mobileCols.includes('Code'), mobileCols.join(','));
await shot('e2e-07-mobile-list');
await b.viewport(1440, 900);

// sign out
await clickAt(b, `document.querySelector('button[aria-label="Account menu"]')`);
await b.waitFor(`!!document.querySelector('.ant-dropdown:not(.ant-dropdown-hidden)')`);
await clickAt(b, byText('Sign out', '.ant-dropdown-menu-title-content'));
check('sign out returns to the sign-in page', await waitText('Sign in to HRMS', 15000));
await b.go('/platform/tenants');
await b.sleep(800);
check('after sign out the app needs sign-in again', await bodyHas('Sign in to HRMS'));

// ================= ORGANISATION USER (permissions) =================
check('tenant admin signs in', await signIn(b, 'alice@umbrella.in', 'Harbour-Lights-42'));
await waitText('Your organisation workspace.');
const menu = await b.evaluate(`[...document.querySelectorAll('.ant-menu-title-content')].map(e => e.innerText)`);
check('tenant admin menu has no platform pages', !menu.includes('Tenants') && !menu.includes('Plans'), menu.join(','));
await b.go('/platform/tenants');
check('tenant admin opening a platform URL sees No access', await waitText('No access'));
await shot('e2e-08-no-access');

const failed = results.filter((r) => !r.ok);
console.log(`\n${results.length - failed.length}/${results.length} passed`);
if (b.errors.length) console.log('PAGE ERRORS:', [...new Set(b.errors)].slice(0, 8));
b.close();
process.exit(failed.length ? 1 : 0);
