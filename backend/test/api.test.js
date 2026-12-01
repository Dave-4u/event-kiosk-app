// api.test.js — tests every API route against a real MySQL database.

const { test, before, after } = require('node:test'); // Node's built-in test runner
const assert = require('node:assert/strict'); // checks like "these two must be equal"
const request = require('supertest'); // sends HTTP requests to our server in tests
const { resetDb, startServer, findSecretKeys, CODES, LOGINS, pool } = require('./helpers'); // our test tools

let srv; // the running test server
let api; // a supertest client pointed at it
const tokens = {}; // login tokens we collect along the way

before(async () => { // runs once before all tests
  await resetDb(); // fresh demo data
  srv = await startServer(); // start the server
  api = request(srv.url); // client for it
}); // end of before
after(async () => { srv.server.close(); await pool.end(); }); // stop the server and close MySQL after all tests

const auth = (who) => ({ Authorization: `Bearer ${tokens[who]}` }); // header with someone's token

test('health check says the database is connected', async () => { // server + DB alive
  const r = await api.get('/api/health'); // call it
  assert.equal(r.status, 200); // OK
  assert.equal(r.body.db, 'connected'); // DB answered
}); // end of test

test('guest signs in with invite code (any letter case) and sees their seat', async () => { // happy path
  const r = await api.post('/api/auth/guest').send({ code: ` ${CODES.ada.toLowerCase()} ` }); // lower case + spaces
  assert.equal(r.status, 200); // accepted
  assert.equal(r.body.guest.name, 'Ada Johnson'); // right guest
  assert.equal(r.body.guest.table, 4); // right table
  assert.equal(r.body.guest.seat, 3); // right seat
  assert.equal(r.body.guest.event.name, 'Johnson Wedding'); // right event
  tokens.ada = r.body.token; // keep her token
  const me = await api.get('/api/guest/me').set(auth('ada')); // read own details
  assert.equal(me.status, 200); // OK
  assert.equal(me.body.inviteCode, CODES.ada); // same code
}); // end of test

test('wrong or empty invite code gets a friendly error', async () => { // sad path
  const r = await api.post('/api/auth/guest').send({ code: 'NOPE-0000' }); // made-up code
  assert.equal(r.status, 401); // refused
  assert.match(r.body.error, /didn't work/); // friendly text
  const e = await api.post('/api/auth/guest').send({}); // no code at all
  assert.equal(e.status, 400); // bad request
}); // end of test

test('staff and admin log in; wrong password is refused', async () => { // staff logins
  const s = await api.post('/api/auth/login').send(LOGINS.staff); // Kemi
  assert.equal(s.status, 200); // accepted
  assert.equal(s.body.user.role, 'staff'); // she is staff
  tokens.staff = s.body.token; // keep token
  const a = await api.post('/api/auth/login').send({ ...LOGINS.admin, email: 'ADMIN@kiosk.test' }); // capitals in email still work
  assert.equal(a.status, 200); // accepted
  assert.equal(a.body.user.role, 'admin'); // admin
  tokens.admin = a.body.token; // keep token
  tokens.tunde = (await api.post('/api/auth/login').send(LOGINS.tunde)).body.token; // second staff member
  const bad = await api.post('/api/auth/login').send({ email: LOGINS.staff.email, password: 'wrong' }); // wrong password
  assert.equal(bad.status, 401); // refused
}); // end of test

test('no token or a fake token is refused', async () => { // must be signed in
  assert.equal((await api.get('/api/guest/menu')).status, 401); // no token
  assert.equal((await api.get('/api/guest/menu').set({ Authorization: 'Bearer abc' })).status, 401); // nonsense token
}); // end of test

test('role checks: guest cannot open staff/admin, staff cannot open admin', async () => { // roles
  assert.equal((await api.get('/api/staff/orders').set(auth('ada'))).status, 403); // guest -> staff page
  assert.equal((await api.get('/api/admin/stats').set(auth('ada'))).status, 403); // guest -> admin page
  assert.equal((await api.get('/api/admin/stats').set(auth('staff'))).status, 403); // staff -> admin page
  assert.equal((await api.get('/api/guest/menu').set(auth('staff'))).status, 403); // staff -> guest page
  assert.equal((await api.get('/api/staff/orders').set(auth('admin'))).status, 200); // admin may see staff pages
}); // end of test

test('guest menu shows only their event, with Bottled Water unavailable', async () => { // menu
  const r = await api.get('/api/guest/menu').set(auth('ada')); // Ada's menu
  assert.equal(r.status, 200); // OK
  assert.equal(r.body.length, 5); // the 5 wedding items
  assert.equal(r.body.find((m) => m.name === 'Bottled Water').available, false); // water is off
  assert.ok(!r.body.some((m) => m.name === 'Zobo')); // the birthday's drink is not shown
}); // end of test

test('ordering an unavailable item is blocked and nothing is saved', async () => { // availability rule
  const menu = (await api.get('/api/guest/menu').set(auth('ada'))).body; // current menu
  const water = menu.find((m) => m.name === 'Bottled Water'); // unavailable item
  const jollof = menu.find((m) => m.name === 'Jollof Rice'); // available item
  const r = await api.post('/api/guest/orders').set(auth('ada')) // try to order both
    .send({ items: [{ menuItemId: jollof.id, qty: 1 }, { menuItemId: water.id, qty: 1 }] }); // the tray
  assert.equal(r.status, 409); // refused
  assert.match(r.body.error, /Bottled Water just ran out/); // says why
  const [[c]] = await pool.query('SELECT COUNT(*) AS n FROM orders'); // count orders in MySQL
  assert.equal(c.n, 0); // nothing was saved
}); // end of test

test("empty order, silly quantity and another event's item are refused", async () => { // bad orders
  assert.equal((await api.post('/api/guest/orders').set(auth('ada')).send({ items: [] })).status, 400); // empty
  assert.equal((await api.post('/api/guest/orders').set(auth('ada')).send({ items: [{ menuItemId: 1, qty: 50 }] })).status, 400); // 50 is too many
  const [[zobo]] = await pool.query("SELECT id FROM menu_items WHERE name='Zobo'"); // birthday drink
  assert.equal((await api.post('/api/guest/orders').set(auth('ada')).send({ items: [{ menuItemId: zobo.id, qty: 1 }] })).status, 400); // wrong event
}); // end of test

let orderId; // remembered for later tests
test('guest places an order and it is saved in MySQL as "received"', async () => { // happy order
  const r = await api.post('/api/guest/orders').set(auth('ada')) // place it
    .send({ items: [{ menuItemId: 1, qty: 2 }, { menuItemId: 4, qty: 1 }] }); // 2 Jollof + 1 Chapman
  assert.equal(r.status, 201); // created
  assert.equal(r.body.status, 'received'); // first status
  assert.equal(r.body.guest.table, 4); // knows the table
  assert.deepEqual(r.body.items.map((i) => [i.name, i.qty]), [['Jollof Rice', 2], ['Chapman', 1]]); // right lines
  orderId = r.body.id; // keep the id
  const [[row]] = await pool.query('SELECT status FROM orders WHERE id = ?', [orderId]); // read MySQL directly
  assert.equal(row.status, 'received'); // really saved
  assert.equal((await api.get('/api/guest/orders').set(auth('ada'))).body.length, 1); // shows in her list
}); // end of test

test("another guest cannot see Ada's order", async () => { // privacy between guests
  tokens.emeka = (await api.post('/api/auth/guest').send({ code: CODES.emeka })).body.token; // Emeka signs in
  assert.equal((await api.get(`/api/guest/orders/${orderId}`).set(auth('emeka'))).status, 404); // he can't see it
  assert.equal((await api.get(`/api/guest/orders/${orderId}`).set(auth('ada'))).status, 200); // she can
}); // end of test

test('staff sees it under New, takes it, then resolves it', async () => { // staff flow
  const list = await api.get('/api/staff/orders?status=received').set(auth('staff')); // the New tab
  assert.ok(list.body.some((o) => o.id === orderId)); // Ada's order is there
  const take = await api.post(`/api/staff/orders/${orderId}/take`).set(auth('staff')); // Kemi takes it
  assert.equal(take.status, 200); // OK
  assert.equal(take.body.status, 'being_handled'); // moved on
  assert.equal(take.body.handledBy.name, 'Kemi Okon'); // her name is on it
  const again = await api.post(`/api/staff/orders/${orderId}/take`).set(auth('tunde')); // Tunde tries too
  assert.equal(again.status, 409); // too late
  assert.match(again.body.error, /already being handled by Kemi Okon/); // says who has it
  const res = await api.post(`/api/staff/orders/${orderId}/resolve`).set(auth('staff')); // Kemi delivers
  assert.equal(res.status, 200); // OK
  assert.equal(res.body.status, 'resolved'); // done
  assert.equal((await api.post(`/api/staff/orders/${orderId}/resolve`).set(auth('staff'))).status, 409); // can't resolve twice
  assert.equal((await api.get('/api/staff/orders?status=bogus').set(auth('staff'))).status, 400); // unknown status
  assert.equal((await api.post('/api/staff/orders/9999/take').set(auth('staff'))).status, 404); // no such order
}); // end of test

test('admin dashboard numbers add up', async () => { // stats
  const r = await api.get('/api/admin/stats').set(auth('admin')); // read stats
  assert.equal(r.status, 200); // OK
  assert.equal(r.body.guests, 5); // 5 guests
  assert.equal(r.body.ordersToday, 1); // 1 order today
  assert.equal(r.body.pending, 0); // nothing waiting
  assert.equal(r.body.resolved, 1); // 1 done
  assert.equal(r.body.latest[0].id, orderId); // newest is Ada's
}); // end of test

test('admin adds an event and lists events', async () => { // events
  assert.equal((await api.post('/api/admin/events').set(auth('admin')).send({ name: 'X', date: '24/12/2026' })).status, 400); // wrong date format
  const r = await api.post('/api/admin/events').set(auth('admin')).send({ name: 'Wedding Ceremony', venue: 'Abuja', date: '2027-02-14' }); // good one
  assert.equal(r.status, 201); // created
  const list = await api.get('/api/admin/events').set(auth('admin')); // list
  assert.equal(list.body.length, 4); // 3 + 1
  assert.equal(list.body.find((e) => e.name === 'Johnson Wedding').guestCount, 4); // guest count works
}); // end of test

test('admin adds a guest with a random invite code, who can then sign in', async () => { // guests & codes
  const r = await api.post('/api/admin/guests').set(auth('admin')).send({ name: 'Ngozi Eze', eventId: 1, table: 9, seat: 1 }); // add Ngozi
  assert.equal(r.status, 201); // created
  assert.match(r.body.inviteCode, /^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/); // random XXXX-XXXX code
  assert.ok(!r.body.inviteCode.includes('NGOZI')); // the name is not in the code (harder to guess)
  assert.equal((await api.post('/api/auth/guest').send({ code: r.body.inviteCode })).status, 200); // she can sign in
  assert.equal((await api.post('/api/admin/guests').set(auth('admin')).send({ name: 'Someone', eventId: 1, table: 9, seat: 1 })).status, 409); // same seat taken
  const fresh = await api.post(`/api/admin/guests/${r.body.id}/code`).set(auth('admin')); // new code
  assert.notEqual(fresh.body.inviteCode, r.body.inviteCode); // it changed
  assert.equal((await api.post('/api/auth/guest').send({ code: r.body.inviteCode })).status, 401); // old code no longer works
  assert.equal((await api.get('/api/admin/guests?eventId=1').set(auth('admin'))).body.length, 5); // 4 + Ngozi
}); // end of test

test('admin toggles menu availability and adds an item; guests see the change', async () => { // menu admin
  const off = await api.patch('/api/admin/menu/3').set(auth('admin')).send({ available: false }); // Small Chops off
  assert.equal(off.status, 200); // OK
  assert.equal(off.body.available, false); // now off
  assert.equal((await api.post('/api/guest/orders').set(auth('ada')).send({ items: [{ menuItemId: 3, qty: 1 }] })).status, 409); // can't order it
  await api.patch('/api/admin/menu/5').set(auth('admin')).send({ available: true }); // water back on
  assert.equal((await api.post('/api/guest/orders').set(auth('ada')).send({ items: [{ menuItemId: 5, qty: 2 }] })).status, 201); // now orderable
  assert.equal((await api.patch('/api/admin/menu/3').set(auth('admin')).send({ available: 'no' })).status, 400); // must be true/false
  const add = await api.post('/api/admin/menu').set(auth('admin')).send({ name: 'Asun', description: 'Spicy goat meat', category: 'food', eventId: 1 }); // new dish
  assert.equal(add.status, 201); // created
  assert.ok((await api.get('/api/guest/menu').set(auth('ada'))).body.some((m) => m.name === 'Asun' && m.available)); // guest sees it
}); // end of test

test('admin filters orders by status', async () => { // order filters
  assert.equal((await api.get('/api/admin/orders').set(auth('admin'))).body.length, 2); // all
  assert.equal((await api.get('/api/admin/orders?status=resolved').set(auth('admin'))).body.length, 1); // resolved only
  assert.equal((await api.get('/api/admin/orders?status=received').set(auth('admin'))).body.length, 1); // new only
}); // end of test

test('admin adds staff who can log in; duplicate email and weak password refused', async () => { // staff admin
  const r = await api.post('/api/admin/staff').set(auth('admin')).send({ name: 'Musa Ali', email: 'musa@kiosk.test', password: 'Secret#2026' }); // add Musa
  assert.equal(r.status, 201); // created
  assert.equal(r.body.role, 'staff'); // staff by default
  assert.equal((await api.post('/api/auth/login').send({ email: 'musa@kiosk.test', password: 'Secret#2026' })).status, 200); // he can log in
  assert.equal((await api.post('/api/admin/staff').set(auth('admin')).send({ name: 'Again', email: 'musa@kiosk.test', password: 'Secret#2026' })).status, 409); // email used
  assert.equal((await api.post('/api/admin/staff').set(auth('admin')).send({ name: 'A', email: 'bad', password: 'Secret#2026' })).status, 400); // bad email
  assert.equal((await api.post('/api/admin/staff').set(auth('admin')).send({ name: 'A', email: 'a@b.co', password: 'short' })).status, 400); // too short
  const list = await api.get('/api/admin/staff').set(auth('admin')); // list staff
  assert.equal(list.body.length, 4); // 3 + Musa
  assert.deepEqual(findSecretKeys(list.body), []); // no password or hash anywhere
}); // end of test

test('broken JSON gets a clean 400, unknown route a 404', async () => { // odd requests
  assert.equal((await api.post('/api/auth/login').set('Content-Type', 'application/json').send('{bad')).status, 400); // broken JSON
  assert.equal((await api.get('/api/nope')).status, 404); // unknown address
}); // end of test
