// Step 2: the invited admin opens the link in their own browser, sets a password, lands signed in.
import { connect } from './cdp.mjs';
const [port, link] = process.argv.slice(2);
const b = await connect(port);

await b.send('Page.navigate', { url: link });
await b.waitFor(`!!document.querySelector('input[name=password]')`);
console.log('--- invite page:', await b.text(300));

await b.typeInto('input[name=password]', 'alice2026x');
await b.typeInto('input[name=confirmPassword]', 'alice2026x');
await b.evaluate(`document.querySelector('form').submit(); true`);
await b.waitFor(`!!document.querySelector('.alert')`);
console.log('--- weak password answer:', await b.evaluate(`document.querySelector('.alert').innerText.replace(/\\s+/g,' ')`));

await b.typeInto('input[name=password]', 'Harbour-Lights-42');
await b.typeInto('input[name=confirmPassword]', 'Harbour-Lights-42');
await b.evaluate(`document.querySelector('form').submit(); true`);
const home = await b.waitFor(
  `location.host === 'localhost:5173' && document.body.innerText.includes('Your account is ready')`,
  25000,
);
console.log('--- landed in app, signed in:', home, await b.evaluate('location.pathname + location.search'));
console.log(await b.text(600));
if (b.errors.length) console.log('ERRORS:', b.errors);

// The link must not work a second time.
await b.send('Page.navigate', { url: link });
await b.waitFor(`document.body.innerText.includes('can no longer be used')`);
console.log('--- reopening the link:', await b.text(120));
b.close();
process.exit(0);
