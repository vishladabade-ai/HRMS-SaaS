// Step 1: the platform owner signs in and resends Umbrella's invitation from the tenant page.
import { connect } from './cdp.mjs';
const [port, tenantId] = process.argv.slice(2);
const b = await connect(port);

await b.send('Page.navigate', { url: `http://localhost:5173/platform/tenants/${tenantId}` });
await b.waitFor(`document.body.innerText.includes('Sign in to HRMS')`);
await b.click('Sign in');
await b.waitFor(`location.host === 'localhost:8083' && !!document.querySelector('input[name=username]')`);
await b.typeInto('input[name=username]', 'owner@hrms.local');
await b.typeInto('input[name=password]', 'Owner@12345');
await b.evaluate(`document.querySelector('form').submit(); true`);
const ready = await b.waitFor(`location.host === 'localhost:5173' && document.body.innerText.includes('Resend invitation')`);
console.log('owner on tenant page with resend button:', ready);
console.log('clicked:', await b.click('Resend invitation'));
const toast = await b.waitFor(`document.body.innerText.includes('New invitation sent to')`);
console.log('toast shown:', toast);
console.log(await b.evaluate(`document.querySelector('.toasts')?.innerText`));
if (b.errors.length) console.log('ERRORS:', b.errors);
b.close();
process.exit(0);
