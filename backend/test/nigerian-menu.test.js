// nigerian-menu.test.js — checks "npm run db:add:nigerian": adds events + menu once, never duplicates, never touches existing data.

const { test, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const mysql = require('mysql2/promise'); // talk to MySQL directly
const { resetDb, pool } = require('./helpers'); // our test tools (TEST database)
const config = require('../src/config'); // test database settings
const { addNigerian } = require('../scripts/db-add-nigerian'); // the code under test
const { FOOD, DRINKS, EVENTS, ALCOHOL_LABEL } = require('../scripts/data/nigerian-menu'); // the list

after(async () => { await resetDb(); await pool.end(); }); // put the demo data back, then close

async function counts() { // how many rows are in the tables we care about
  const [[c]] = await pool.query('SELECT (SELECT COUNT(*) FROM events) e, (SELECT COUNT(*) FROM menu_items) m, (SELECT COUNT(*) FROM guests) g, (SELECT COUNT(*) FROM staff) s, (SELECT COUNT(*) FROM orders) o'); // all at once
  return { e: Number(c.e), m: Number(c.m), g: Number(c.g), s: Number(c.s), o: Number(c.o) }; // as numbers
} // end of counts

test('the list itself fits the database and has no repeats', () => { // data checks
  const all = [...FOOD, ...DRINKS]; // every item
  assert.ok(FOOD.length >= 40 && DRINKS.length >= 40, 'a big menu'); // big enough
  assert.equal(new Set(all.map(([n]) => n.toLowerCase())).size, all.length); // no repeated names
  for (const [n, d] of all) { assert.ok(n.length <= 120, n); assert.ok(d.length > 0 && d.length <= 255, n); } // fits the columns
  for (const [n, , date] of EVENTS) { assert.match(date, /^202[67]-\d\d-\d\d$/, n); assert.ok(n.length <= 120); } // sensible events
  const alcoholic = DRINKS.filter(([, d]) => d.startsWith(ALCOHOL_LABEL)).map(([n]) => n); // labelled drinks
  for (const n of ['Star Lager', 'Guinness Foreign Extra Stout', 'Fresh Palm Wine', 'Champagne (Glass)', 'Mojito']) assert.ok(alcoholic.includes(n), n); // alcohol is labelled
  for (const n of ['Zobo', 'Chapman', 'Virgin Mojito', 'Bottled Water']) assert.ok(!alcoholic.includes(n), n); // soft drinks are not
}); // end of test

test('first run adds the events and full menus; second run adds nothing; existing data is untouched', async () => { // core behaviour
  await resetDb(); // demo data: 2 events with their own menus, guests, staff and orders
  const [[water]] = await pool.query("SELECT id, description, available FROM menu_items WHERE name = 'Bottled Water' LIMIT 1"); // an existing item
  const before = await counts(); // starting point
  const conn = await mysql.createConnection(config.db); // a separate connection, like the script uses
  try { // always close
    const r1 = await addNigerian(conn, { quiet: true }); // first run
    assert.equal(r1.eventsAdded.length, EVENTS.length); // every sample event added
    assert.equal(r1.itemsAdded, EVENTS.length * (FOOD.length + DRINKS.length)); // full menu on each
    const mid = await counts(); // after run 1
    assert.equal(mid.e, before.e + EVENTS.length); // events added
    assert.deepEqual({ g: mid.g, s: mid.s, o: mid.o }, { g: before.g, s: before.s, o: before.o }); // no guests, staff or orders added
    const r2 = await addNigerian(conn, { quiet: true }); // second run
    assert.equal(r2.eventsAdded.length, 0); // nothing new
    assert.equal(r2.itemsAdded, 0); // nothing new
    assert.deepEqual(await counts(), mid); // exactly the same as after run 1
    const r3 = await addNigerian(conn, { quiet: true, alsoMyEvents: true }); // also the demo events
    assert.ok(r3.itemsAdded > 0); // the demo events got the missing dishes
    const r4 = await addNigerian(conn, { quiet: true, alsoMyEvents: true }); // and again
    assert.equal(r4.itemsAdded, 0); // still no duplicates
  } finally { await conn.end(); } // close
  const [[same]] = await pool.query('SELECT description, available FROM menu_items WHERE id = ?', [water.id]); // the existing item
  assert.deepEqual({ ...same }, { description: water.description, available: water.available }); // unchanged (still "unavailable" in the demo)
  const [dupes] = await pool.query('SELECT event_id, LOWER(name) n, COUNT(*) c FROM menu_items GROUP BY event_id, LOWER(name) HAVING c > 1'); // any repeats?
  assert.equal(dupes.length, 0); // none
}); // end of test
