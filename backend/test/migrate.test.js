// migrate.test.js — "npm run db:migrate" on an OLD database (from version 1.0) keeps everyone working.

const { test, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const path = require('path'); // build file paths
const os = require('os'); // a neutral folder to run the command from
const { spawnSync } = require('child_process'); // run the command like a person would
const mysql = require('mysql2/promise'); // talk to MySQL directly
const request = require('supertest'); // HTTP client for tests
const { resetDb, startServer, LOGINS, pool } = require('./helpers'); // our test tools
const config = require('../src/config'); // test database settings
const { migrate, columnExists } = require('../src/migrate'); // the code under test

after(async () => { await resetDb(); await pool.end(); }); // put the demo data back, then close

async function makeOldDatabase() { // builds a database that looks exactly like version 1.0 (no status / is_owner columns)
  await resetDb(); // newest tables + demo data
  await pool.query('ALTER TABLE staff DROP INDEX idx_staff_status'); // remove the new index...
  await pool.query('ALTER TABLE staff DROP COLUMN status, DROP COLUMN is_owner'); // ...and the new columns: now it's a 1.0 database
} // end of makeOldDatabase

test('migrate adds the columns, keeps old accounts approved, makes the first admin the owner, and is safe to run twice', async () => { // core
  await makeOldDatabase(); // start from 1.0
  assert.equal(await columnExists(pool, 'staff', 'status'), false); // really old
  const conn = await mysql.createConnection(config.db); // a separate connection, like the script uses
  try { // always close
    const first = await migrate(conn, { quiet: true }); // run it
    assert.equal(first.length, 3); // status, is_owner, owner picked
    const second = await migrate(conn, { quiet: true }); // run it again
    assert.deepEqual(second, []); // nothing to do the second time
  } finally { await conn.end(); } // close
  const [rows] = await pool.query('SELECT email, status, is_owner FROM staff ORDER BY id'); // everyone
  assert.ok(rows.every((r) => r.status === 'approved')); // nobody got locked out
  assert.deepEqual(rows.filter((r) => r.is_owner === 1).map((r) => r.email), [LOGINS.admin.email]); // exactly one owner: the first admin
}); // end of test

test('after migrating, the existing admin signs in as owner and can approve sign-ups (no data lost)', async () => { // end to end
  await makeOldDatabase(); // start from 1.0
  const [[before]] = await pool.query('SELECT (SELECT COUNT(*) FROM guests) g, (SELECT COUNT(*) FROM orders) o, (SELECT COUNT(*) FROM menu_items) m'); // data before
  const r = spawnSync(process.execPath, [path.join(__dirname, '..', 'scripts', 'db-migrate.js')], { env: process.env, cwd: os.tmpdir(), encoding: 'utf8' }); // npm run db:migrate
  assert.equal(r.status, 0, r.stdout + r.stderr); // it worked
  assert.match(r.stdout, /made admin@kiosk\.test the main admin/); // says what it did
  const [[after2]] = await pool.query('SELECT (SELECT COUNT(*) FROM guests) g, (SELECT COUNT(*) FROM orders) o, (SELECT COUNT(*) FROM menu_items) m'); // data after
  assert.deepEqual({ ...after2 }, { ...before }); // nothing was deleted
  const again = spawnSync(process.execPath, [path.join(__dirname, '..', 'scripts', 'db-migrate.js')], { env: process.env, cwd: os.tmpdir(), encoding: 'utf8' }); // run twice
  assert.equal(again.status, 0); // still fine
  assert.match(again.stdout, /already up to date/); // nothing to do
  const srv = await startServer(); // start the server
  try { // always stop it
    const api = request(srv.url); // client
    const login = await api.post('/api/auth/login').send(LOGINS.admin); // the old admin signs in
    assert.equal(login.status, 200); // still works
    assert.equal(login.body.user.isOwner, true); // and is the owner
    const staff = await api.post('/api/auth/login').send(LOGINS.staff); // old staff
    assert.equal(staff.status, 200); // still works
    await api.post('/api/auth/signup').send({ name: 'New Hire', email: 'hire@kiosk.test', password: 'NewHire2026', role: 'staff' }); // sign-up
    const list = await api.get('/api/admin/accounts/pending').set('Authorization', `Bearer ${login.body.token}`); // owner sees it
    assert.equal(list.body.length, 1); // one request
  } finally { srv.server.close(); } // stop
}); // end of test

test('migrate explains clearly when the tables were never created', async () => { // no staff table
  await resetDb(); // fresh tables
  await pool.query('RENAME TABLE staff TO staff_hidden_for_test'); // hide the staff table, like a database that was never set up
  try { // always put it back
    await assert.rejects(() => migrate(pool, { quiet: true }), /db:setup:clean/); // tells you what to run
  } finally { await pool.query('RENAME TABLE staff_hidden_for_test TO staff'); } // put it back
}); // end of test
