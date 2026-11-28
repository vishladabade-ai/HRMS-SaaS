// Screenshots of every screen (desktop, mobile, dark) for design review.
import { connect, signIn } from './cdp.mjs';
const [port, outDir] = process.argv.slice(2);
const b = await connect(port);
const shot = async (name) => {
  await b.sleep(700);
  await b.screenshot(`${outDir}/${name}.png`);
  console.log('shot', name, b.errors.length ? 'ERRORS: ' + b.errors.splice(0).join(' | ') : '');
};

await b.viewport(1440, 900);
await b.send('Page.navigate', { url: 'http://localhost:5173/' });
await b.waitFor(`document.body.innerText.includes('Sign in to HRMS')`);
await shot('01-sign-in');

console.log('signed in:', await signIn(b, 'owner@hrms.local', 'Owner@12345'));
await b.waitFor(`document.body.innerText.includes('All tenants') && ![...document.querySelectorAll('.ant-statistic')].some(s => s.querySelector('.ant-skeleton'))`);
await shot('02-home');

await b.go('/platform/tenants');
await b.waitFor(`document.querySelectorAll('.ant-table-row').length > 0`);
await shot('03-tenants');

const firstTenant = await b.evaluate(`document.querySelector('.ant-table-row a')?.getAttribute('href')`);
await b.go(firstTenant);
await b.waitFor(`document.body.innerText.includes('Status history') && !document.querySelector('.ant-skeleton')`);
await shot('04-tenant-detail');
await b.click('Suspend');
await b.waitFor(`!!document.querySelector('.ant-modal')`);
await shot('05-suspend-modal');
await b.click('Cancel');

await b.go('/platform/tenants/new');
await b.waitFor(`document.body.innerText.includes('Primary administrator') && !!document.querySelector('.plan-radio')`);
await shot('06-register');
await b.click('Register tenant', 'button');
await b.waitFor(`document.querySelectorAll('.ant-form-item-explain-error').length > 0`);
await shot('07-register-errors');

await b.go('/platform/plans');
await b.waitFor(`document.body.innerText.includes('Enterprise')`);
await shot('08-plans');

await b.go('/does-not-exist');
await b.waitFor(`document.body.innerText.includes('Page not found')`);
await shot('09-not-found');

// Mobile
await b.viewport(390, 844, true);
await b.go('/platform/tenants');
await b.waitFor(`document.querySelectorAll('.ant-table-row').length > 0`);
await shot('10-mobile-tenants');
await b.clickSelector('button[aria-label="Open menu"]');
await b.waitFor(`!!document.querySelector('.ant-drawer-open')`);
await shot('11-mobile-menu');

// Dark
await b.viewport(1440, 900);
await b.darkMode(true);
await b.send('Page.reload');
await b.waitFor(`document.querySelectorAll('.ant-table-row').length > 0`, 30000);
await shot('12-dark-tenants');
b.close();
process.exit(0);
