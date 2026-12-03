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

async function makeV12Database() { // v1.3: turns the newest tables back into exactly what version 1.2 had (what Dave runs today)
  await resetDb(); // newest tables + demo data
  await pool.query('DROP TABLE menu_defaults'); // 1.2 had no default menu
  await pool.query('DELETE FROM menu_items WHERE event_id = 3'); // in 1.2 the demo event 3 had no menu (1.3 setup fills it)
  await pool.query('ALTER TABLE orders DROP FOREIGN KEY fk_order_resolver, DROP FOREIGN KEY fk_order_fixer'); // remove the 1.3 links...
  await pool.query('ALTER TABLE orders DROP COLUMN resolved_by, DROP COLUMN resolved_by_name, DROP COLUMN resolved_at, DROP COLUMN complaint, DROP COLUMN complaint_status, DROP COLUMN complaint_at, DROP COLUMN complaint_fixed_by, DROP COLUMN complaint_fixed_at'); // ...and the 1.3 columns
  await pool.query("ALTER TABLE menu_items MODIFY COLUMN category ENUM('food','drink','protein','small_chops','soft_drink','alcohol') NOT NULL DEFAULT 'food'"); // allow old and new for a moment
  await pool.query("UPDATE menu_items SET category = IF(category IN ('soft_drink','alcohol'), 'drink', 'food')"); // back to just food / drink
  await pool.query("ALTER TABLE menu_items MODIFY COLUMN category ENUM('food','drink') NOT NULL DEFAULT 'food'"); // the 1.2 column
  await pool.query("ALTER TABLE staff MODIFY COLUMN status ENUM('pending','approved','rejected') NOT NULL DEFAULT 'approved'"); // 1.2 had no "suspended"
} // end of makeV12Database

async function makeOldDatabase() { // builds a database that looks exactly like version 1.0 (no status / is_owner columns)
  await makeV12Database(); // start from 1.2...
  await pool.query('ALTER TABLE staff DROP INDEX idx_staff_status'); // remove the new index...
  await pool.query('ALTER TABLE staff DROP COLUMN status, DROP COLUMN is_owner'); // ...and the new columns: now it's a 1.0 database
} // end of makeOldDatabase

test('migrate adds the columns, keeps old accounts approved, makes the first admin the owner, and is safe to run twice', async () => { // core
  await makeOldDatabase(); // start from 1.0
  assert.equal(await columnExists(pool, 'staff', 'status'), false); // really old
  const conn = await mysql.createConnection(config.db); // a separate connection, like the script uses
  try { // always close
    const first = await migrate(conn, { quiet: true }); // run it
    for (const want of [/added staff\.status/, /added staff\.is_owner/, /main admin/, /suspended/, /5 sections/, /orders\.resolved_by$/, /menu_defaults table/, /default menu with 122/, /"Corporate Dinner" the default menu \(122/]) { // v1.3: every step ran
      assert.ok(first.some((c) => want.test(c)), `missing step ${want}: ${first.join(' | ')}`); // say which one is missing
    } // end of loop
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
  assert.deepEqual({ g: after2.g, o: after2.o }, { g: before.g, o: before.o }); // no guests or orders lost
  assert.equal(Number(after2.m), Number(before.m) + 122); // v1.3: every old menu item kept, plus the default menu on the one event that had none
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

// ---------- v1.3 ----------
const { addNigerian } = require('../scripts/db-add-nigerian'); // fills sample events with the Nigerian menu, like Dave's database

test('v1.2 -> v1.3: the Nigerian menu is split into the 5 sections from the list, nothing is lost, old resolved orders show no resolver', async () => { // core v1.3 migration
  await makeV12Database(); // demo data on the 1.2 tables (food / drink only)
  await pool.query("ALTER TABLE menu_items MODIFY COLUMN category ENUM('food','drink','protein','small_chops','soft_drink','alcohol') NOT NULL DEFAULT 'food'"); // let the script's 1.3 sections in for a moment
  const c2 = await mysql.createConnection(config.db); // a connection for the script
  try { await addNigerian(c2, { quiet: true }); } finally { await c2.end(); } // the 6 sample events with 66 dishes + 56 drinks each, as on Dave's database
  await pool.query("UPDATE menu_items SET category = IF(category IN ('soft_drink','alcohol','drink'), 'drink', 'food')"); // back to 1.2 values (rows that were already 'drink' stay drinks)
  await pool.query("ALTER TABLE menu_items MODIFY COLUMN category ENUM('food','drink') NOT NULL DEFAULT 'food'"); // the 1.2 column again
  const [[g]] = await pool.query("SELECT id FROM guests WHERE invite_code = 'RVPB-XQMT'"); // Ada
  const [[m]] = await pool.query("SELECT id FROM menu_items WHERE event_id = 1 AND name = 'Jollof Rice'"); // a dish on her event
  const [o] = await pool.query("INSERT INTO orders (event_id, guest_id, status, handled_by) VALUES (1, ?, 'resolved', 2)", [g.id]); // an order resolved on 1.2
  await pool.query('INSERT INTO order_items (order_id, menu_item_id, qty) VALUES (?, ?, 1)', [o.insertId, m.id]); // with one line
  const [[before]] = await pool.query('SELECT COUNT(*) AS n FROM menu_items'); // menu size before

  const r = spawnSync(process.execPath, [path.join(__dirname, '..', 'scripts', 'db-migrate.js')], { env: process.env, cwd: os.tmpdir(), encoding: 'utf8' }); // npm run db:migrate
  assert.equal(r.status, 0, r.stdout + r.stderr); // it worked
  assert.match(r.stdout, /split the menu into 5 sections/); // says what it did

  const [[after]] = await pool.query('SELECT COUNT(*) AS n FROM menu_items'); // menu size after
  assert.equal(Number(after.n), Number(before.n) + 122); // only the empty demo event 3 got items; nothing deleted
  const [rows] = await pool.query("SELECT m.category, COUNT(*) AS n FROM menu_items m JOIN events e ON e.id = m.event_id WHERE e.name = 'Corporate End-of-Year Dinner' GROUP BY m.category ORDER BY m.category"); // one sample event
  const by = Object.fromEntries(rows.map((x) => [x.category, Number(x.n)])); // section -> count
  assert.deepEqual(by, { food: 35, protein: 13, small_chops: 18, soft_drink: 28, alcohol: 28 }); // straight from the list's own parts and 18+ labels
  const cat = async (name) => (await pool.query('SELECT category FROM menu_items WHERE name = ? LIMIT 1', [name]))[0][0].category; // one item's section
  assert.equal(await cat('Beef Suya'), 'protein'); // "Proteins and grills" part
  assert.equal(await cat('Puff-Puff'), 'small_chops'); // "Small chops" part
  assert.equal(await cat('Chin Chin'), 'small_chops'); // also small chops
  assert.equal(await cat('Fruit Salad'), 'small_chops'); // "Desserts" go under Small chops & snacks
  assert.equal(await cat('Moi Moi'), 'food'); // "Sides" stay Food
  assert.equal(await cat('Small Chops'), 'small_chops'); // the demo plate from seed.sql
  assert.equal(await cat('Star Lager'), 'alcohol'); // 18+ label
  assert.equal(await cat('Virgin Mojito'), 'soft_drink'); // no alcohol
  assert.equal(await cat('Chapman'), 'soft_drink'); // demo drink
  const [[old]] = await pool.query('SELECT status, resolved_by, resolved_by_name, complaint_status FROM orders WHERE id = ?', [o.insertId]); // the 1.2 order
  assert.deepEqual({ ...old }, { status: 'resolved', resolved_by: null, resolved_by_name: null, complaint_status: null }); // kept; resolver unknown (never stored)
  const again = spawnSync(process.execPath, [path.join(__dirname, '..', 'scripts', 'db-migrate.js')], { env: process.env, cwd: os.tmpdir(), encoding: 'utf8' }); // run twice
  assert.equal(again.status, 0); // still fine
  assert.match(again.stdout, /already up to date/); // nothing to do
}); // end of test

