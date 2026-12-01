// signup.test.js — staff/admin sign-up, "waiting for approval", and the main admin's approve/reject buttons.

process.env.RATE_LIMIT_SIGNUP_MAX = '1000'; // most tests here sign up a lot; the 429 test uses its own app with a tiny limit

const { test, before, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const request = require('supertest'); // HTTP client for tests
const { io: connect } = require('socket.io-client'); // a pretend phone for live updates
const { resetDb, startServer, findSecretKeys, LOGINS, pool } = require('./helpers'); // our test tools

let srv; // the running server
let api; // HTTP client
let owner; // the main admin's token (Mrs. Bisi in the demo data)
let staffTok; // a normal staff token

const as = (t) => ({ Authorization: `Bearer ${t}` }); // header helper
const GOOD = { name: 'Chioma Eze', email: 'chioma@kiosk.test', password: 'Waiter2026Ok', role: 'staff' }; // a good sign-up

before(async () => { // runs once
  await resetDb(); // fresh demo data
  srv = await startServer(); // start
  api = request(srv.url); // client
  owner = (await api.post('/api/auth/login').send(LOGINS.admin)).body.token; // main admin
  staffTok = (await api.post('/api/auth/login').send(LOGINS.staff)).body.token; // staff
}); // end of before
after(async () => { srv.server.close(); await pool.end(); }); // clean up

test('the demo admin is the owner and the login says so', async () => { // owner flag
  const r = await api.post('/api/auth/login').send(LOGINS.admin); // sign in
  assert.equal(r.status, 200); // fine
  assert.equal(r.body.user.isOwner, true); // owner
  const s = await api.post('/api/auth/login').send(LOGINS.staff); // staff sign in
  assert.equal(s.body.user.isOwner, false); // not owner
}); // end of test

test('sign-up creates a PENDING account and never returns a password or hash', async () => { // happy path
  const r = await api.post('/api/auth/signup').send(GOOD); // sign up
  assert.equal(r.status, 202); // accepted, waiting
  assert.equal(r.body.status, 'pending'); // tells the app what's next
  assert.deepEqual(findSecretKeys(r.body), []); // no password/hash keys
  assert.ok(!JSON.stringify(r.body).includes(GOOD.password)); // the password text isn't echoed
  const [[row]] = await pool.query('SELECT role, status, is_owner, password_hash FROM staff WHERE email = ?', [GOOD.email]); // what was saved
  assert.equal(row.status, 'pending'); // waiting
  assert.equal(row.is_owner, 0); // never the owner
  assert.equal(row.role, 'staff'); // the asked role
  assert.match(row.password_hash, /^\$2[aby]\$1[2-9]\$/); // bcrypt, cost 12+
}); // end of test

test('a pending account cannot sign in, and a wrong password still gets the generic message', async () => { // pending login
  const right = await api.post('/api/auth/login').send({ email: GOOD.email, password: GOOD.password }); // right password
  assert.equal(right.status, 403); // refused
  assert.match(right.body.error, /waiting for approval/i); // clear message
  assert.equal(right.body.token, undefined); // no token
  const wrong = await api.post('/api/auth/login').send({ email: GOOD.email, password: 'Wrong2026Pass' }); // wrong password
  assert.equal(wrong.status, 401); // generic
  assert.equal(wrong.body.error, 'Invalid login'); // same as an unknown email: status is only told to someone with the right password
}); // end of test

test('using an email that already exists gives the SAME answer and changes nothing', async () => { // no enumeration
  const r = await api.post('/api/auth/signup').send({ ...GOOD, email: LOGINS.staff.email, name: 'Fake Kemi', role: 'admin' }); // existing email
  assert.equal(r.status, 202); // same status
  assert.equal(r.body.status, 'pending'); // same body
  const [[row]] = await pool.query('SELECT name, role, status FROM staff WHERE email = ?', [LOGINS.staff.email]); // Kemi's row
  assert.deepEqual({ ...row }, { name: 'Kemi Okon', role: 'staff', status: 'approved' }); // untouched
  const ok = await api.post('/api/auth/login').send(LOGINS.staff); // Kemi can still sign in with her old password
  assert.equal(ok.status, 200); // fine
}); // end of test

test('sign-up checks: weak password, bad email, unknown role and sneaky extra fields are refused', async () => { // validation
  const weak = await api.post('/api/auth/signup').send({ ...GOOD, email: 'w@kiosk.test', password: 'short1' }); // too short
  assert.equal(weak.status, 400); // refused
  assert.match(weak.body.error, /at least 10/); // plain words
  const noNum = await api.post('/api/auth/signup').send({ ...GOOD, email: 'w@kiosk.test', password: 'NoNumbersHere' }); // no digit
  assert.equal(noNum.status, 400); // refused
  const email = await api.post('/api/auth/signup').send({ ...GOOD, email: 'not-an-email' }); // bad email
  assert.equal(email.status, 400); // refused
  const role = await api.post('/api/auth/signup').send({ ...GOOD, email: 'r@kiosk.test', role: 'owner' }); // made-up role
  assert.equal(role.status, 400); // refused
  const sneaky = await api.post('/api/auth/signup').send({ ...GOOD, email: 's@kiosk.test', status: 'approved', is_owner: 1 }); // try to self-approve
  assert.equal(sneaky.status, 400); // refused outright
  const [[n]] = await pool.query("SELECT COUNT(*) AS n FROM staff WHERE email IN ('w@kiosk.test','r@kiosk.test','s@kiosk.test')"); // nothing saved
  assert.equal(Number(n.n), 0); // none
}); // end of test

test('the main admin sees requests live, lists them, and approves one; then that person can sign in', async () => { // approve flow
  const phone = connect(srv.url, { auth: { token: owner }, transports: ['websocket'] }); // the owner's phone
  await new Promise((r) => phone.on('hello', r)); // wait until connected
  const heard = new Promise((r) => phone.on('account:new', r)); // wait for the live ping
  await api.post('/api/auth/signup').send({ name: 'Ifeanyi Obi', email: 'ifeanyi@kiosk.test', password: 'Manager2026Ok', role: 'admin' }); // sign up
  const ping = await heard; // the ping arrived
  assert.equal(ping.email, 'ifeanyi@kiosk.test'); // right person
  assert.deepEqual(findSecretKeys(ping), []); // no password/hash in the ping
  phone.close(); // hang up

  const list = await api.get('/api/admin/accounts/pending').set(as(owner)); // the requests list
  assert.equal(list.status, 200); // fine
  assert.deepEqual(findSecretKeys(list.body), []); // safe fields only
  const req = list.body.find((a) => a.email === 'ifeanyi@kiosk.test'); // the request
  assert.equal(req.role, 'admin'); // asked to be admin
  const ok = await api.post(`/api/admin/accounts/${req.id}/approve`).set(as(owner)); // approve
  assert.equal(ok.status, 200); // fine
  assert.equal(ok.body.status, 'approved'); // now approved
  const again = await api.post(`/api/admin/accounts/${req.id}/approve`).set(as(owner)); // approve twice
  assert.equal(again.status, 409); // already done
  const login = await api.post('/api/auth/login').send({ email: 'ifeanyi@kiosk.test', password: 'Manager2026Ok' }); // they sign in
  assert.equal(login.status, 200); // in
  assert.equal(login.body.user.role, 'admin'); // as admin
  assert.equal(login.body.user.isOwner, false); // but NOT the owner
  const staffList = await api.get('/api/admin/staff').set(as(owner)); // the team list
  assert.ok(staffList.body.some((u) => u.email === 'ifeanyi@kiosk.test')); // they're on the team now
}); // end of test

test('the main admin can reject a request; the person then gets a clear "not approved" message', async () => { // reject flow
  await api.post('/api/auth/signup').send({ name: 'Random Person', email: 'random@kiosk.test', password: 'Random2026Ok', role: 'staff' }); // sign up
  const [[row]] = await pool.query("SELECT id FROM staff WHERE email = 'random@kiosk.test'"); // their id
  const r = await api.post(`/api/admin/accounts/${row.id}/reject`).set(as(owner)); // reject
  assert.equal(r.status, 200); // fine
  assert.equal(r.body.status, 'rejected'); // rejected
  const login = await api.post('/api/auth/login').send({ email: 'random@kiosk.test', password: 'Random2026Ok' }); // try to sign in
  assert.equal(login.status, 403); // refused
  assert.match(login.body.error, /wasn't approved/); // clear
  const list = await api.get('/api/admin/staff').set(as(owner)); // the team list
  assert.ok(!list.body.some((u) => u.email === 'random@kiosk.test')); // not on the team
}); // end of test

test('a normal admin (not the owner) and staff can NOT see, approve or reject requests', async () => { // only the owner
  const login = await api.post('/api/auth/login').send({ email: 'ifeanyi@kiosk.test', password: 'Manager2026Ok' }); // approved admin from above
  const admin2 = login.body.token; // their token
  await api.post('/api/auth/signup').send({ name: 'Waiting Wale', email: 'wale@kiosk.test', password: 'Wale2026Okay', role: 'staff' }); // a new request
  const [[row]] = await pool.query("SELECT id FROM staff WHERE email = 'wale@kiosk.test'"); // its id
  assert.equal((await api.get('/api/admin/accounts/pending').set(as(admin2))).status, 403); // can't list
  assert.equal((await api.post(`/api/admin/accounts/${row.id}/approve`).set(as(admin2))).status, 403); // can't approve
  assert.equal((await api.post(`/api/admin/accounts/${row.id}/reject`).set(as(admin2))).status, 403); // can't reject
  assert.equal((await api.post(`/api/admin/accounts/${row.id}/approve`).set(as(staffTok))).status, 403); // staff can't either
  assert.equal((await api.post(`/api/admin/accounts/${row.id}/approve`)).status, 401); // nobody signed in: no
  const [[still]] = await pool.query('SELECT status FROM staff WHERE id = ?', [row.id]); // still waiting
  assert.equal(still.status, 'pending'); // unchanged
  const add = await api.post('/api/admin/staff').set(as(admin2)).send({ name: 'Back Door', email: 'door@kiosk.test', password: 'BackDoor2026', role: 'admin' }); // try to skip approval
  assert.equal(add.status, 403); // only the owner can add admins
  const addStaff = await api.post('/api/admin/staff').set(as(admin2)).send({ name: 'Helper Hauwa', email: 'hauwa@kiosk.test', password: 'Helper2026Ok', role: 'staff' }); // adding staff is fine
  assert.equal(addStaff.status, 201); // created
}); // end of test

test('the owner account itself can never be rejected, and unknown ids give 404', async () => { // guard rails
  const [[me]] = await pool.query('SELECT id FROM staff WHERE is_owner = 1'); // the owner
  assert.equal((await api.post(`/api/admin/accounts/${me.id}/reject`).set(as(owner))).status, 400); // protected
  assert.equal((await api.post('/api/admin/accounts/99999/approve').set(as(owner))).status, 404); // no such account
  assert.equal((await api.post('/api/admin/accounts/abc/approve').set(as(owner))).status, 400); // not a number
}); // end of test

test('a socket from a normal admin does NOT hear sign-up requests', async () => { // privacy of requests
  const login = await api.post('/api/auth/login').send({ email: 'ifeanyi@kiosk.test', password: 'Manager2026Ok' }); // non-owner admin
  const phone = connect(srv.url, { auth: { token: login.body.token }, transports: ['websocket'] }); // their phone
  await new Promise((r) => phone.on('hello', r)); // connected
  let heard = false; // did they hear it?
  phone.on('account:new', () => { heard = true; }); // listen
  await api.post('/api/auth/signup').send({ name: 'Quiet Test', email: 'quiet@kiosk.test', password: 'Quiet2026Ok', role: 'staff' }); // sign up
  await new Promise((r) => setTimeout(r, 300)); // give it a moment
  phone.close(); // hang up
  assert.equal(heard, false); // they heard nothing
}); // end of test
