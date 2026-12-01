// realtime.test.js — proves the live updates (Socket.IO) really reach the right phones.

const { test, before, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const request = require('supertest'); // HTTP client for tests
const jwt = require('jsonwebtoken'); // to make fake/expired tokens on purpose
const { io } = require('socket.io-client'); // the same kind of client the app uses
const { resetDb, startServer, CODES, LOGINS, pool } = require('./helpers'); // our test tools

let srv; // the running server
let api; // HTTP client
const sockets = []; // every socket we open, so we can close them at the end

before(async () => { await resetDb(); srv = await startServer(); api = request(srv.url); }); // fresh DB + server
after(async () => { sockets.forEach((s) => s.close()); srv.server.close(); await pool.end(); }); // clean up

function connect(token) { // opens a live connection with a token; resolves when the server says hello
  return new Promise((resolve, reject) => { // finish on hello, fail on error
    const s = io(srv.url, { auth: { token }, transports: ['websocket'], reconnection: false }); // connect
    sockets.push(s); // remember it
    s.on('hello', () => resolve(s)); // accepted
    s.on('connect_error', reject); // refused
  }); // end of Promise
} // end of connect

function waitFor(socket, event, check = () => true) { // waits up to 3 seconds for one event that passes "check"
  return new Promise((resolve, reject) => { // finish when it arrives
    const t = setTimeout(() => reject(new Error(`timed out waiting for ${event}`)), 3000); // give up after 3 s
    socket.on(event, (data) => { if (check(data)) { clearTimeout(t); resolve(data); } }); // got it
  }); // end of Promise
} // end of waitFor

const login = async (who) => (await api.post('/api/auth/login').send(LOGINS[who])).body.token; // staff/admin token
const guest = async (code) => (await api.post('/api/auth/guest').send({ code })).body.token; // guest token

test('socket with a missing, fake, wrong-secret or expired token is refused', async () => { // handshake security
  await assert.rejects(connect(undefined), /unauthorized/); // no token
  await assert.rejects(connect('not-a-token'), /unauthorized/); // nonsense
  await assert.rejects(connect(jwt.sign({ id: 1, role: 'admin' }, 'some-other-secret-that-is-long-enough!!')), /unauthorized/); // signed by someone else
  const expired = jwt.sign({ id: 1, role: 'staff', exp: Math.floor(Date.now() / 1000) - 60 }, process.env.JWT_SECRET); // expired a minute ago
  await assert.rejects(connect(expired), /unauthorized/); // too old
}); // end of test

test('staff get "order:new" live; guest gets live status updates; other guests hear nothing', async () => { // the main live flow
  const ada = await guest(CODES.ada); // Ada's token
  const emeka = await guest(CODES.emeka); // Emeka's token
  const staff = await login('staff'); // Kemi's token
  const staffSock = await connect(staff); // Kemi's phone
  const adaSock = await connect(ada); // Ada's phone
  const emekaSock = await connect(emeka); // Emeka's phone
  const emekaGot = []; // anything Emeka receives
  emekaSock.on('order:updated', (o) => emekaGot.push(o)); // collect it

  const newOrder = waitFor(staffSock, 'order:new'); // start listening before ordering
  const placed = await api.post('/api/guest/orders').set('Authorization', `Bearer ${ada}`).send({ items: [{ menuItemId: 2, qty: 1 }] }); // Ada orders
  assert.equal(placed.status, 201); // saved
  const seen = await newOrder; // Kemi's phone got it
  assert.equal(seen.id, placed.body.id); // the same order
  assert.equal(seen.guest.table, 4); // with the table
  assert.equal(seen.guest.seat, 3); // and the seat

  const handling = waitFor(adaSock, 'order:updated', (o) => o.status === 'being_handled'); // Ada waits for "being handled"
  await api.post(`/api/staff/orders/${seen.id}/take`).set('Authorization', `Bearer ${staff}`); // Kemi takes it
  assert.equal((await handling).handledBy.name, 'Kemi Okon'); // Ada sees who has it

  const resolved = waitFor(adaSock, 'order:updated', (o) => o.status === 'resolved'); // Ada waits for "resolved"
  const staffSaw = waitFor(staffSock, 'order:updated', (o) => o.status === 'resolved'); // staff list updates too
  await api.post(`/api/staff/orders/${seen.id}/resolve`).set('Authorization', `Bearer ${staff}`); // Kemi delivers
  assert.equal((await resolved).id, seen.id); // Ada got it
  await staffSaw; // staff got it

  await new Promise((r) => setTimeout(r, 200)); // give any wrong message time to arrive
  assert.equal(emekaGot.length, 0, "Emeka must not get Ada's updates"); // privacy: nothing for Emeka
}); // end of test

test('guests never receive "order:new" (only staff do)', async () => { // room separation
  const ada = await guest(CODES.ada); // Ada
  const emekaSock = await connect(await guest(CODES.emeka)); // Emeka listening
  let leaked = false; // did he get a staff alert?
  emekaSock.on('order:new', () => { leaked = true; }); // watch for it
  await api.post('/api/guest/orders').set('Authorization', `Bearer ${ada}`).send({ items: [{ menuItemId: 1, qty: 1 }] }); // Ada orders
  await new Promise((r) => setTimeout(r, 300)); // wait a moment
  assert.equal(leaked, false); // he got nothing
}); // end of test

test('menu change is pushed live to connected apps', async () => { // live menu
  const s = await connect(await guest(CODES.ada)); // Ada's phone
  const changed = waitFor(s, 'menu:changed', (m) => m.id === 4); // wait for Chapman
  await api.patch('/api/admin/menu/4').set('Authorization', `Bearer ${await login('admin')}`).send({ available: false }); // admin switches it off
  assert.equal((await changed).available, false); // Ada's phone knows
}); // end of test
