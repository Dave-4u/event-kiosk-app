// clean-setup.test.js — checks "npm run db:setup:clean": no demo data, one admin, hashed password, weak passwords refused.

const { test, after } = require('node:test'); // Node's built-in test runner
const assert = require('node:assert/strict'); // "this must be true" checks
const os = require('os'); // to find a temporary folder
const path = require('path'); // build file paths
const { spawnSync } = require('child_process'); // run the setup command like a person would
const bcrypt = require('bcryptjs'); // check the stored hash
const { resetDb, pool } = require('./helpers'); // our test tools (these point at the TEST database)
const { passwordProblem, applyKeys } = require('../scripts/db-setup-clean'); // the password rule and key handling, tested directly
const { safeDbName } = require('../scripts/db-connect'); // the database-name check

const SCRIPT = path.join(__dirname, '..', 'scripts', 'db-setup-clean.js'); // the command we're testing
const GOOD = { ADMIN_NAME: 'Mrs. Adaeze Nwosu', ADMIN_EMAIL: 'Adaeze@Example.com', ADMIN_PASSWORD: 'Jollof2026Party' }; // a real-looking admin

function runClean(admin, args = []) { // runs the setup command with these admin details
  const env = { ...process.env, ...admin }; // test database settings plus the admin details
  for (const k of ['ADMIN_NAME', 'ADMIN_EMAIL', 'ADMIN_PASSWORD']) if (!(k in admin)) delete env[k]; // leave out anything not given
  const r = spawnSync(process.execPath, [SCRIPT, ...args], { env, cwd: os.tmpdir(), encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }); // no terminal, no .env file
  return { code: r.status, out: r.stdout + r.stderr }; // exit code and everything it printed
} // end of runClean

async function count(table) { // number of rows in one table
  const [[{ n }]] = await pool.query(`SELECT COUNT(*) AS n FROM \`${table}\``); // table names here are our own fixed words
  return Number(n); // as a number
} // end of count

after(async () => { await resetDb(); await pool.end(); }); // put the demo data back for other tests, then close

test('password rule: 10+ characters with letters and numbers', () => { // the rule itself
  assert.equal(passwordProblem('Jollof2026Party'), null); // strong enough
  assert.match(passwordProblem('Short1'), /at least 10/); // too short
  assert.match(passwordProblem('onlyletterslong'), /number/); // no numbers
  assert.match(passwordProblem('1234567890123'), /letter/); // no letters
}); // end of test

test('password typing: one * per key, Backspace (Windows and Mac/Linux) rubs out, Enter finishes', () => { // the hidden prompt's key handling
  const st = { chars: [], done: false, cancelled: false }; // nothing typed yet
  assert.equal(applyKeys(st, 'abc'), '***'); // three keys, three stars
  assert.equal(applyKeys(st, '\b'), '\b \b'); // Windows Backspace removes one star
  assert.equal(applyKeys(st, '\u007f'), '\b \b'); // Mac/Linux Backspace too
  assert.equal(applyKeys(st, '\u001b[A'), ''); // arrow keys are ignored
  assert.equal(applyKeys(st, 'Z9\t'), '**'); // Tab is ignored
  assert.equal(applyKeys(st, '\r'), ''); // Enter (Windows sends \r)
  assert.equal(st.done, true); // finished
  assert.equal(st.chars.join(''), 'aZ9'); // the real password, never shown
  const st2 = { chars: [], done: false, cancelled: false }; // a second try
  applyKeys(st2, 'ab\u0003'); // Ctrl+C
  assert.equal(st2.cancelled, true); // cancelled
  assert.equal(applyKeys({ chars: [], done: false, cancelled: false }, '\b'), ''); // Backspace on empty does nothing
}); // end of test

const FRESH = 'event_kiosk_fresh_test'; // a database name that doesn't exist yet (like a brand-new MySQL install)

test('database names: only letters, numbers and _ are allowed', () => { // blocks SQL tricks in DB_NAME
  assert.equal(safeDbName('event_kiosk'), 'event_kiosk'); // normal name is fine
  for (const bad of ['', 'event-kiosk', 'kiosk; DROP DATABASE mysql', 'a`b', 'x'.repeat(65), undefined]) { // dashes, SQL, backticks, too long, missing
    assert.throws(() => safeDbName(bad), /not allowed/, String(bad)); // all refused
  } // end of loop
}); // end of test

test('a bad DB_NAME is refused before anything is touched', async () => { // the scripts use the check
  const r = runClean({ ...GOOD, DB_NAME: 'kiosk;DROP' }, ['--force']); // a dangerous name
  assert.notEqual(r.code, 0); // fails
  assert.match(r.out, /not allowed/); // with a clear reason
}); // end of test

test('a missing database is created automatically (no more "Unknown database"), and the wipe check still works', async () => { // brand-new install
  await pool.query(`DROP DATABASE IF EXISTS \`${FRESH}\``); // make sure it doesn't exist
  const r = runClean({ ...GOOD, DB_NAME: FRESH }); // set up, no --force needed
  assert.equal(r.code, 0, r.out); // success
  const [[db]] = await pool.query('SELECT DEFAULT_CHARACTER_SET_NAME AS cs, DEFAULT_COLLATION_NAME AS co FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?', [FRESH]); // look it up
  assert.equal(db.cs, 'utf8mb4'); // full Unicode (emoji and all)
  assert.equal(db.co, 'utf8mb4_unicode_ci'); // the collation we asked for
  const [[{ n }]] = await pool.query(`SELECT COUNT(*) AS n FROM \`${FRESH}\`.staff WHERE role = 'admin'`); // the admin is in the new database
  assert.equal(Number(n), 1); // exactly one
  const again = runClean({ ...GOOD, DB_NAME: FRESH }); // run again: now it has data
  assert.notEqual(again.code, 0); // refused
  assert.match(again.out, /already has 1 rows/); // because of the admin row
  await pool.query(`DROP DATABASE \`${FRESH}\``); // tidy up
}); // end of test

test('refuses to wipe a database that already has data (without --force)', async () => { // safety first
  await resetDb(); // load the demo data so the database is "in use"
  const r = runClean(GOOD); // try a clean setup
  assert.notEqual(r.code, 0); // it must fail
  assert.match(r.out, /already has \d+ rows/); // with a clear reason
  assert.match(r.out, /--force/); // and how to go ahead
  assert.equal(await count('guests'), 5); // demo guests are still there: nothing was deleted
}); // end of test

test('weak password is refused and nothing is changed', async () => { // weak password
  for (const pw of ['short1A', 'nonumbershere', '12345678901']) { // too short, no numbers, no letters
    const r = runClean({ ...GOOD, ADMIN_PASSWORD: pw }, ['--force']); // even with --force
    assert.notEqual(r.code, 0); // it must fail
    assert.match(r.out, /Nothing was changed/); // and say so
    assert.ok(!r.out.includes(pw)); // the password is never printed
  } // end of loop
  assert.equal(await count('guests'), 5); // database untouched
}); // end of test

test('missing admin details with no terminal gives a clear message', async () => { // no .env values, no keyboard
  const r = runClean({}, ['--force']); // nothing given
  assert.notEqual(r.code, 0); // fails
  assert.match(r.out, /ADMIN_NAME, ADMIN_EMAIL and ADMIN_PASSWORD/); // tells you what to set
}); // end of test

test('--force wipes it: no demo rows, exactly one admin, password hashed and never printed', async () => { // the happy path
  const r = runClean(GOOD, ['--force']); // go ahead
  assert.equal(r.code, 0, r.out); // success
  assert.match(r.out, /WARNING/); // it warned about deleting
  assert.match(r.out, /adaeze@example\.com/); // shows the admin email (made lower case)
  assert.ok(!r.out.includes(GOOD.ADMIN_PASSWORD)); // never shows the password
  for (const t of ['events', 'guests', 'menu_items', 'orders', 'order_items']) assert.equal(await count(t), 0, t); // no demo data at all
  const [staff] = await pool.query('SELECT name, email, role, status, is_owner, password_hash FROM staff'); // everyone in staff
  assert.equal(staff.length, 1); // only one person
  assert.equal(staff[0].role, 'admin'); // and they're the admin
  assert.equal(staff[0].status, 'approved'); // who can sign in straight away
  assert.equal(staff[0].is_owner, 1); // and is the main admin (the only one who approves sign-ups)
  assert.equal(staff[0].email, 'adaeze@example.com'); // with the right email
  assert.notEqual(staff[0].password_hash, GOOD.ADMIN_PASSWORD); // not stored as plain text
  assert.ok(bcrypt.getRounds(staff[0].password_hash) >= 12); // bcrypt cost 12 or more
  assert.ok(await bcrypt.compare(GOOD.ADMIN_PASSWORD, staff[0].password_hash)); // and it really is their password
}); // end of test

test('an empty database is set up without needing --force, and the admin can sign in', async () => { // fresh install
  await pool.query('SET FOREIGN_KEY_CHECKS = 0'); // allow emptying tables in any order
  for (const t of ['order_items', 'orders', 'menu_items', 'guests', 'staff', 'events']) await pool.query(`DELETE FROM \`${t}\``); // empty every table
  await pool.query('SET FOREIGN_KEY_CHECKS = 1'); // links back on
  const r = runClean(GOOD); // no --force needed
  assert.equal(r.code, 0, r.out); // success
  const { startServer } = require('./helpers'); // a real server
  const { server, url } = await startServer(); // start it
  try { // always stop it
    const res = await fetch(url + '/api/auth/login', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ email: GOOD.ADMIN_EMAIL, password: GOOD.ADMIN_PASSWORD }) }); // sign in
    assert.equal(res.status, 200); // it works
    const body = await res.json(); // the answer
    assert.equal(body.user.role, 'admin'); // as admin
  } finally { server.close(); } // stop the server
}); // end of test
