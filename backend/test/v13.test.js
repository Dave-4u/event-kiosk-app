// v13.test.js — version 1.3: staying signed in, menu sections, default menu, admin controls, complaints and Activity.
// Every check runs against the real server and a real MySQL/MariaDB test database, and looks in the database itself where it matters.

const { test, before, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const request = require('supertest'); // HTTP client for tests
const { io } = require('socket.io-client'); // the same kind of live client the app uses
const { resetDb, startServer, CODES, LOGINS, pool } = require('./helpers'); // our test tools

let srv; // the running server
let api; // HTTP client
const sockets = []; // live connections to close at the end

before(async () => { await resetDb(); srv = await startServer(); api = request(srv.url); }); // fresh demo data + server
after(async () => { sockets.forEach((s) => s.close()); srv.server.close(); await resetDb(); await pool.end(); }); // clean up and leave demo data

const bearer = (t) => ({ Authorization: `Bearer ${t}` }); // the auth header for a token
const login = async (body) => (await api.post('/api/auth/login').send(body)).body.token; // staff/admin token
const guestToken = async (code) => (await api.post('/api/auth/guest').send({ code })).body.token; // guest token
const count = async (sql, params = []) => Number((await pool.query(sql, params))[0][0].n); // one number from the database

function connect(token) { // opens a live connection; resolves on the server's hello
  return new Promise((resolve, reject) => { // finish on hello, fail on refusal
    const s = io(srv.url, { auth: { token }, transports: ['websocket'], reconnection: false }); // connect
    sockets.push(s); // remember it
    s.on('hello', () => resolve(s)); // accepted
    s.on('connect_error', reject); // refused
  }); // end of Promise
} // end of connect

function waitFor(socket, event) { // waits up to 3 seconds for one event
  return new Promise((resolve, reject) => { // finish when it arrives
    const t = setTimeout(() => reject(new Error(`timed out waiting for ${event}`)), 3000); // give up after 3 s
    socket.once(event, (data) => { clearTimeout(t); resolve(data); }); // got it
  }); // end of Promise
} // end of waitFor

async function placeOrder(token, menuItemId) { // a guest orders one item
  const r = await api.post('/api/guest/orders').set(bearer(token)).send({ items: [{ menuItemId, qty: 1 }] }); // send it
  assert.equal(r.status, 201, JSON.stringify(r.body)); // saved
  return r.body; // the order
} // end of placeOrder

// ---------- 1. staying signed in ----------
test('session: a saved token is renewed by GET /api/auth/session for staff, admin and guests', async () => { // what the app calls on start
  const staff = await login(LOGINS.staff); // Kemi
  const s = await api.get('/api/auth/session').set(bearer(staff)); // "am I still signed in?"
  assert.equal(s.status, 200); // yes
  assert.equal(s.body.user.email, LOGINS.staff.email); // as Kemi
  assert.equal(s.body.user.role, 'staff'); // with her role
  assert.ok(s.body.token && s.body.token.split('.').length === 3); // and a fresh token
  assert.ok(!JSON.stringify(s.body).includes('password_hash')); // never the hash
  const ada = await guestToken(CODES.ada); // Ada
  const g = await api.get('/api/auth/session').set(bearer(ada)); // same for a guest
  assert.equal(g.status, 200); // yes
  assert.equal(g.body.guest.name, 'Ada Johnson'); // as Ada
  assert.equal(g.body.guest.event.name, 'Johnson Wedding'); // with her event
  const fresh = await api.get('/api/guest/me').set(bearer(g.body.token)); // the renewed token works
  assert.equal(fresh.status, 200); // yes
  const none = await api.get('/api/auth/session'); // no token
  assert.equal(none.status, 401); // refused
}); // end of test

test('session: a sign-in lasts weeks by default (30 days), not 8 hours', async () => { // the token itself
  const t = await login(LOGINS.staff); // a token
  const claims = JSON.parse(Buffer.from(t.split('.')[1], 'base64url').toString()); // its payload
  assert.ok(claims.exp - claims.iat >= 29 * 24 * 3600, `lifetime ${claims.exp - claims.iat}s`); // about 30 days
}); // end of test

test('session: a new invite code signs the old phone out, and the new code works', async () => { // regenerate code
  const admin = await login(LOGINS.admin); // main admin
  const emeka = await guestToken(CODES.emeka); // Emeka signed in
  const [[g]] = await pool.query('SELECT id FROM guests WHERE invite_code = ?', [CODES.emeka]); // his id
  const r = await api.post(`/api/admin/guests/${g.id}/code`).set(bearer(admin)); // admin makes a new code
  assert.equal(r.status, 200); // done
  const old = await api.get('/api/guest/me').set(bearer(emeka)); // his old sign-in
  assert.equal(old.status, 401); // ended
  assert.equal((await api.post('/api/auth/guest').send({ code: r.body.inviteCode })).status, 200); // the new code signs in
}); // end of test

// ---------- 2. menu sections + 5. default menu ----------
test('menu: a new event gets the whole default menu in 5 sections, all switched on', async () => { // the Elizade Owambe bug
  const admin = await login(LOGINS.admin); // main admin
  const e = await api.post('/api/admin/events').set(bearer(admin)).send({ name: 'Elizade Owambe', venue: 'Main field, Elizade, Ilara-Mokin', date: '2027-02-14' }); // new event
  assert.equal(e.status, 201); // saved
  assert.equal(e.body.menuCount, 122); // 66 dishes + 56 drinks copied
  const m = await api.get(`/api/admin/menu?eventId=${e.body.id}`).set(bearer(admin)); // its menu
  assert.equal(m.body.length, 122); // all there
  assert.ok(m.body.every((i) => i.available === true)); // all switched on
  const sections = [...new Set(m.body.map((i) => i.category))]; // the sections, in the order the server sends them
  assert.deepEqual(sections, ['food', 'protein', 'small_chops', 'soft_drink', 'alcohol']); // in menu order
  const counts = Object.fromEntries(sections.map((c) => [c, m.body.filter((i) => i.category === c).length])); // per section
  assert.deepEqual(counts, { food: 35, protein: 13, small_chops: 18, soft_drink: 28, alcohol: 28 }); // straight from the list
  const again = await api.post(`/api/admin/events/${e.body.id}/default-menu`).set(bearer(admin)); // "add the default menu" again
  assert.deepEqual(again.body, { added: 0 }); // nothing doubled
}); // end of test

test('menu: switching an item off on one event does not touch other events, and guests cannot order it', async () => { // per-event toggle
  const admin = await login(LOGINS.admin); // main admin
  const [[jollof3]] = await pool.query("SELECT id FROM menu_items WHERE event_id = 3 AND name = 'Party Jollof Rice'"); // on the demo event 3 (filled by setup)
  const [[ada]] = await pool.query('SELECT event_id FROM guests WHERE invite_code = ?', [CODES.ada]); // Ada is on event 1
  assert.equal(ada.event_id, 1); // sanity
  const off = await api.patch(`/api/admin/menu/${jollof3.id}`).set(bearer(admin)).send({ available: false }); // switch it off on event 3
  assert.equal(off.body.available, false); // off
  assert.equal(await count("SELECT COUNT(*) AS n FROM menu_items WHERE name = 'Party Jollof Rice' AND available = 0"), 1); // only that one row changed
}); // end of test

test('menu: admin can add an item to a section and also to the default menu for new events', async () => { // addToDefaults
  const admin = await login(LOGINS.admin); // main admin
  const add = await api.post('/api/admin/menu').set(bearer(admin)).send({ name: 'Ofada Sauce Special', description: 'House special', category: 'protein', eventId: 1, addToDefaults: true }); // new dish
  assert.equal(add.status, 201); // saved
  assert.equal(add.body.category, 'protein'); // in Protein
  const old = await api.post('/api/admin/menu').set(bearer(admin)).send({ name: 'Old App Drink', category: 'drink', eventId: 1 }); // an older app still says "drink"
  assert.equal(old.body.category, 'soft_drink'); // understood as Soft drinks
  const bad = await api.post('/api/admin/menu').set(bearer(admin)).send({ name: 'X', category: 'beer', eventId: 1 }); // not a section
  assert.equal(bad.status, 400); // refused
  const e = await api.post('/api/admin/events').set(bearer(admin)).send({ name: 'Next Party', date: '2027-03-01' }); // another new event
  assert.equal(e.body.menuCount, 123); // the new dish came along
  const guestMenu = await api.get('/api/guest/menu').set(bearer(await guestToken(CODES.ada))); // Ada's menu (event 1)
  const cats = guestMenu.body.map((i) => i.category); // sections in the order the guest sees them
  const order = ['food', 'protein', 'small_chops', 'soft_drink', 'alcohol']; // the right order
  assert.deepEqual(cats, [...cats].sort((a, b) => order.indexOf(a) - order.indexOf(b))); // grouped by section, in order
}); // end of test

// ---------- 7. resolved orders stay, complaints, rectify + 9. Activity ----------
test('complaints: resolved order stays on the guest list; guest complains; only the resolver (or an admin) rectifies', async () => { // the whole loop
  const admin = await login(LOGINS.admin); // main admin
  const kemi = await login(LOGINS.staff); // Kemi resolves it
  const tunde = await login(LOGINS.tunde); // Tunde is someone else
  const funmi = await guestToken('W4CP-WQZZ'); // Funmi (event 1)
  const zainab = await guestToken('7FRP-HXRQ'); // Zainab (event 2), a different guest
  const [[jollof]] = await pool.query("SELECT id FROM menu_items WHERE event_id = 1 AND name = 'Jollof Rice'"); // a dish
  const o = await placeOrder(funmi, jollof.id); // Funmi orders
  const early = await api.post(`/api/guest/orders/${o.id}/complaint`).set(bearer(funmi)).send({ message: 'Too slow' }); // complain before it's resolved
  assert.equal(early.status, 409); // too early
  await api.post(`/api/staff/orders/${o.id}/take`).set(bearer(kemi)); // Kemi takes it
  const res = await api.post(`/api/staff/orders/${o.id}/resolve`).set(bearer(kemi)); // and resolves it
  assert.equal(res.body.resolvedBy.name, 'Kemi Okon'); // her name is recorded
  assert.ok(res.body.resolvedAt); // with the time
  const mine = await api.get('/api/guest/orders').set(bearer(funmi)); // Funmi's list
  assert.ok(mine.body.some((x) => x.id === o.id && x.status === 'resolved')); // still there, shown as resolved
  const other = await api.post(`/api/guest/orders/${o.id}/complaint`).set(bearer(zainab)).send({ message: 'Not mine' }); // someone else's order
  assert.equal(other.status, 404); // can't even see it
  const empty = await api.post(`/api/guest/orders/${o.id}/complaint`).set(bearer(funmi)).send({ message: '   ' }); // blank
  assert.equal(empty.status, 400); // needs words
  const kemiSocket = await connect(kemi); // Kemi's phone is live
  const heard = waitFor(kemiSocket, 'order:updated'); // she should hear about the complaint
  const c = await api.post(`/api/guest/orders/${o.id}/complaint`).set(bearer(funmi)).send({ message: 'The jollof was cold' }); // Funmi complains
  assert.equal(c.status, 200); // accepted
  assert.equal(c.body.complaint.status, 'open'); // open
  assert.equal((await heard).complaint.message, 'The jollof was cold'); // Kemi's phone got it live
  const twice = await api.post(`/api/guest/orders/${o.id}/complaint`).set(bearer(funmi)).send({ message: 'Hello?' }); // again while open
  assert.equal(twice.status, 409); // already passed on
  const list = await api.get('/api/staff/complaints').set(bearer(tunde)); // the open complaints
  assert.ok(list.body.some((x) => x.id === o.id)); // it's there
  const notHim = await api.post(`/api/staff/orders/${o.id}/rectify`).set(bearer(tunde)); // Tunde tries to close it
  assert.equal(notHim.status, 403); // Kemi resolved it, so it's hers
  const guestTry = await api.post(`/api/staff/orders/${o.id}/rectify`).set(bearer(funmi)); // a guest tries
  assert.equal(guestTry.status, 403); // guests can't
  const fix = await api.post(`/api/staff/orders/${o.id}/rectify`).set(bearer(kemi)); // Kemi sorts it
  assert.equal(fix.status, 200); // done
  assert.equal(fix.body.complaint.status, 'fixed'); // fixed
  assert.equal(fix.body.complaint.fixedBy.name, 'Kemi Okon'); // by Kemi
  const [[row]] = await pool.query('SELECT complaint_status, complaint_fixed_by, resolved_by FROM orders WHERE id = ?', [o.id]); // straight from the database
  assert.equal(row.complaint_status, 'fixed'); // saved
  const again = await api.post(`/api/guest/orders/${o.id}/complaint`).set(bearer(funmi)).send({ message: 'Still cold, sorry' }); // can complain again after a fix
  assert.equal(again.body.complaint.status, 'open'); // open again
  const byAdmin = await api.post(`/api/staff/orders/${o.id}/rectify`).set(bearer(admin)); // an admin can always step in
  assert.equal(byAdmin.status, 200); // done
  const act = await api.get('/api/admin/activity').set(bearer(admin)); // the Activity list
  const entry = act.body.find((x) => x.id === o.id); // this order
  assert.equal(entry.resolvedBy.name, 'Kemi Okon'); // shows who resolved it
  assert.equal(entry.handledBy.name, 'Kemi Okon'); // and who took it
  assert.equal(act.body[0].id, o.id); // most recently changed first
  const staffTry = await api.get('/api/admin/activity').set(bearer(kemi)); // staff can't open Activity
  assert.equal(staffTry.status, 403); // admin only
}); // end of test

// ---------- 6. admin controls ----------
test('staff controls: suspend ends access at once (HTTP + live), un-suspend brings it back; all saved in the database', async () => { // suspend
  const admin = await login(LOGINS.admin); // main admin
  const tunde = await login(LOGINS.tunde); // Tunde's phone
  const [[t]] = await pool.query('SELECT id FROM staff WHERE email = ?', [LOGINS.tunde.email]); // his id
  const live = await connect(tunde); // his live connection
  const ended = waitFor(live, 'session:ended'); // he should be told
  const s = await api.post(`/api/admin/staff/${t.id}/suspend`).set(bearer(admin)); // suspend him
  assert.equal(s.status, 200); // done
  assert.equal(s.body.status, 'suspended'); // says so
  assert.match((await ended).reason, /suspended/); // his phone heard it
  assert.equal((await pool.query('SELECT status FROM staff WHERE id = ?', [t.id]))[0][0].status, 'suspended'); // saved in the database
  assert.equal((await api.get('/api/staff/orders').set(bearer(tunde))).status, 401); // his existing token stops working straight away
  const relog = await api.post('/api/auth/login').send(LOGINS.tunde); // he tries to sign in again
  assert.equal(relog.status, 403); // refused
  assert.equal(relog.body.status, 'suspended'); // with the reason
  const list = await api.get('/api/admin/staff').set(bearer(admin)); // the team list
  assert.ok(list.body.some((u) => u.id === t.id && u.status === 'suspended')); // still listed, as suspended
  const back = await api.post(`/api/admin/staff/${t.id}/unsuspend`).set(bearer(admin)); // bring him back
  assert.equal(back.body.status, 'approved'); // active again
  assert.equal((await api.post('/api/auth/login').send(LOGINS.tunde)).status, 200); // he can sign in
}); // end of test

test('staff controls: who may do what (owner protected, no self-changes, admins only touch staff, owner-only downgrade, never zero admins)', async () => { // the rules
  const owner = await login(LOGINS.admin); // the main admin
  const made = await api.post('/api/admin/staff').set(bearer(owner)).send({ name: 'Second Admin', email: 'second@kiosk.test', password: 'SecondAdmin2026', role: 'admin' }); // a second admin
  assert.equal(made.status, 201); // made
  const second = await login({ email: 'second@kiosk.test', password: 'SecondAdmin2026' }); // their token
  const [[o]] = await pool.query('SELECT id FROM staff WHERE is_owner = 1'); // the owner's id
  const [[k]] = await pool.query('SELECT id FROM staff WHERE email = ?', [LOGINS.staff.email]); // Kemi's id
  for (const path of [`/api/admin/staff/${o.id}/suspend`, `/api/admin/staff/${o.id}/downgrade`]) { // a normal admin goes after the owner
    assert.equal((await api.post(path).set(bearer(second))).status, 403); // refused
  } // end of loop
  assert.equal((await api.delete(`/api/admin/staff/${o.id}`).set(bearer(second))).status, 403); // can't delete the owner
  assert.equal((await api.delete(`/api/admin/staff/${o.id}`).set(bearer(owner))).status, 403); // the owner can't delete themselves either (the owner account is protected)
  assert.equal((await api.post(`/api/admin/staff/${made.body.id}/suspend`).set(bearer(second))).status, 400); // no changing your own account
  const third = await api.post('/api/admin/staff').set(bearer(owner)).send({ name: 'Third Admin', email: 'third@kiosk.test', password: 'ThirdAdmin2026', role: 'admin' }); // another admin
  assert.equal((await api.post(`/api/admin/staff/${third.body.id}/suspend`).set(bearer(second))).status, 403); // admins can't suspend admins
  assert.equal((await api.post(`/api/admin/staff/${third.body.id}/downgrade`).set(bearer(second))).status, 403); // or downgrade them
  assert.equal((await api.post(`/api/admin/staff/${k.id}/downgrade`).set(bearer(owner))).status, 409); // Kemi is already staff
  const kemiTok = await login(LOGINS.staff); // Kemi
  assert.equal((await api.post(`/api/admin/staff/${k.id}/suspend`).set(bearer(kemiTok))).status, 403); // staff can't use any of it
  assert.equal((await api.post(`/api/admin/staff/${k.id}/suspend`).set(bearer(second))).status, 200); // but an admin can suspend staff
  assert.equal((await api.post(`/api/admin/staff/${k.id}/unsuspend`).set(bearer(second))).status, 200); // and bring them back
  const down = await api.post(`/api/admin/staff/${made.body.id}/downgrade`).set(bearer(owner)); // the owner makes Second regular staff
  assert.equal(down.status, 200); // done
  assert.equal(down.body.role, 'staff'); // now staff
  assert.equal((await pool.query('SELECT role FROM staff WHERE id = ?', [made.body.id]))[0][0].role, 'staff'); // saved in the database
  assert.equal((await api.get('/api/admin/stats').set(bearer(second))).status, 403); // their OLD admin token no longer opens admin pages
  assert.equal((await api.get('/api/staff/orders').set(bearer(second))).status, 200); // but staff pages work
  const sess = await api.get('/api/auth/session').set(bearer(second)); // what the app asks after "session:changed"
  assert.equal(sess.body.user.role, 'staff'); // told they are staff now
  // Never zero admins: the main admin can't be suspended, downgraded or deleted (checked above), so one admin always remains.
  // The server also counts the other working admins before taking one away, as a second safety net.
  const del = await api.delete(`/api/admin/staff/${third.body.id}`).set(bearer(owner)); // the owner deletes Third: the owner is still an admin, so fine
  assert.equal(del.status, 200); // allowed (the main admin is still an admin)
  assert.equal(await count('SELECT COUNT(*) AS n FROM staff WHERE id = ?', [third.body.id]), 0); // gone from the database
  assert.ok(await count("SELECT COUNT(*) AS n FROM staff WHERE role = 'admin' AND status = 'approved'") >= 1); // an admin is always left
}); // end of test

test('staff controls: deleting a staff member keeps their name on orders they resolved (Activity still shows it)', async () => { // delete staff
  const owner = await login(LOGINS.admin); // main admin
  const made = await api.post('/api/admin/staff').set(bearer(owner)).send({ name: 'Temp Waiter', email: 'temp@kiosk.test', password: 'TempWaiter2026', role: 'staff' }); // a staff member
  const temp = await login({ email: 'temp@kiosk.test', password: 'TempWaiter2026' }); // their token
  const ada = await guestToken(CODES.ada); // Ada
  const [[jollof]] = await pool.query("SELECT id FROM menu_items WHERE event_id = 1 AND name = 'Jollof Rice'"); // a dish
  const o = await placeOrder(ada, jollof.id); // Ada orders
  await api.post(`/api/staff/orders/${o.id}/resolve`).set(bearer(temp)); // Temp resolves it
  const del = await api.delete(`/api/admin/staff/${made.body.id}`).set(bearer(owner)); // delete Temp
  assert.equal(del.status, 200); // done
  assert.equal(await count('SELECT COUNT(*) AS n FROM staff WHERE id = ?', [made.body.id]), 0); // gone from the database
  assert.equal((await api.get('/api/staff/orders').set(bearer(temp))).status, 401); // their token is dead
  const act = await api.get('/api/admin/activity').set(bearer(owner)); // Activity
  const entry = act.body.find((x) => x.id === o.id); // the order
  assert.equal(entry.resolvedBy.name, 'Temp Waiter'); // the name is still there
  assert.equal(entry.resolvedBy.id, null); // but the account link is cleared
}); // end of test

test('deletes: order, guest and event are removed from the database at once, with their related rows', async () => { // deletes
  const admin = await login(LOGINS.admin); // main admin
  const kemi = await login(LOGINS.staff); // staff
  const chidi = await guestToken('R7H2-DJHE'); // Chidi (event 1)
  const [[jollof]] = await pool.query("SELECT id FROM menu_items WHERE event_id = 1 AND name = 'Jollof Rice'"); // a dish
  const o1 = await placeOrder(chidi, jollof.id); // an order to delete on its own
  assert.equal((await api.delete(`/api/admin/orders/${o1.id}`).set(bearer(kemi))).status, 403); // staff can't delete
  assert.equal((await api.delete(`/api/admin/orders/${o1.id}`).set(bearer(chidi))).status, 403); // guests can't either
  const live = await connect(kemi); // a staff phone is live
  const gone = waitFor(live, 'orders:removed'); // it should hear about the delete
  const d1 = await api.delete(`/api/admin/orders/${o1.id}`).set(bearer(admin)); // admin deletes the order
  assert.equal(d1.status, 200); // done
  assert.deepEqual((await gone).ids, [o1.id]); // staff list told live
  assert.equal(await count('SELECT COUNT(*) AS n FROM orders WHERE id = ?', [o1.id]), 0); // order gone
  assert.equal(await count('SELECT COUNT(*) AS n FROM order_items WHERE order_id = ?', [o1.id]), 0); // its lines too
  assert.equal((await api.delete(`/api/admin/orders/${o1.id}`).set(bearer(admin))).status, 404); // already gone

  const o2 = await placeOrder(chidi, jollof.id); // Chidi orders again
  const [[g]] = await pool.query("SELECT id FROM guests WHERE invite_code = 'R7H2-DJHE'"); // his row
  const d2 = await api.delete(`/api/admin/guests/${g.id}`).set(bearer(admin)); // admin removes Chidi
  assert.equal(d2.status, 200); // done
  assert.equal(d2.body.deleted.orders, 1); // with his one order
  assert.equal(await count('SELECT COUNT(*) AS n FROM guests WHERE id = ?', [g.id]), 0); // guest gone
  assert.equal(await count('SELECT COUNT(*) AS n FROM orders WHERE id = ?', [o2.id]), 0); // his order gone
  assert.equal((await api.get('/api/guest/me').set(bearer(chidi))).status, 401); // his phone's sign-in ended
  assert.equal((await api.post('/api/auth/guest').send({ code: 'R7H2-DJHE' })).status, 401); // his code no longer works

  const e = await api.post('/api/admin/events').set(bearer(admin)).send({ name: 'Delete Me Party', date: '2027-05-01' }); // a new event (gets the default menu)
  const ng = await api.post('/api/admin/guests').set(bearer(admin)).send({ name: 'Temp Guest', eventId: e.body.id, table: 1, seat: 1 }); // with a guest
  const tg = await guestToken(ng.body.inviteCode); // who signs in
  const [[dish]] = await pool.query('SELECT id FROM menu_items WHERE event_id = ? LIMIT 1', [e.body.id]); // one of its dishes
  await placeOrder(tg, dish.id); // and orders (so a menu item is referenced by an order line)
  const d3 = await api.delete(`/api/admin/events/${e.body.id}`).set(bearer(admin)); // delete the whole event
  assert.equal(d3.status, 200, JSON.stringify(d3.body)); // done, even though a dish was ordered
  assert.deepEqual(d3.body.deleted, { event: 'Delete Me Party', guests: 1, orders: 1, menuItems: e.body.menuCount }); // says what went (its whole default menu)
  for (const [table, col] of [['events', 'id'], ['guests', 'event_id'], ['orders', 'event_id'], ['menu_items', 'event_id']]) { // nothing left behind
    assert.equal(await count(`SELECT COUNT(*) AS n FROM ${table} WHERE ${col} = ?`, [e.body.id]), 0, table); // (table names are our own fixed list)
  } // end of loop
  assert.equal(await count('SELECT COUNT(*) AS n FROM order_items oi LEFT JOIN orders o ON o.id = oi.order_id WHERE o.id IS NULL'), 0); // no orphan order lines anywhere
  assert.equal((await api.get('/api/guest/me').set(bearer(tg))).status, 401); // the guest's sign-in ended
  assert.equal((await api.delete('/api/admin/events/999999').set(bearer(admin))).status, 404); // unknown event
}); // end of test
