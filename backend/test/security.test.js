// security.test.js — tries to break in on purpose, and checks every attempt fails.

process.env.RATE_LIMIT_LOGIN_MAX = '5'; // in THIS test file only: 5 login tries per window
process.env.RATE_LIMIT_CODE_MAX = '5'; // and 5 invite-code tries

const { test, before, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const request = require('supertest'); // HTTP client for tests
const jwt = require('jsonwebtoken'); // to forge tokens on purpose
const { resetDb, startServer, findSecretKeys, CODES, LOGINS, pool } = require('./helpers'); // our test tools
const { randomCode } = require('../src/codes'); // the invite-code maker
const { createApp } = require('../src/app'); // to start a second app with fresh rate limits

let srv; // the running server
let api; // HTTP client
let admin; // admin token
let staff; // staff token
let guestTok; // guest token

before(async () => { // runs once
  await resetDb(); // fresh data
  srv = await startServer(); // start
  api = request(srv.url); // client
  admin = (await api.post('/api/auth/login').send(LOGINS.admin)).body.token; // login 1 of 5
  staff = (await api.post('/api/auth/login').send(LOGINS.staff)).body.token; // login 2 of 5
  guestTok = (await api.post('/api/auth/guest').send({ code: CODES.ada })).body.token; // code try 1 of 5
}); // end of before
after(async () => { srv.server.close(); await pool.end(); }); // clean up

const as = (t) => ({ Authorization: `Bearer ${t}` }); // header helper

test('passwords are stored as bcrypt hashes with cost 12 or more', async () => { // hashing
  const [rows] = await pool.query('SELECT password_hash FROM staff'); // read the stored values
  for (const r of rows) { // every account
    assert.match(r.password_hash, /^\$2[aby]\$(\d\d)\$/); // looks like bcrypt
    assert.ok(Number(r.password_hash.slice(4, 6)) >= 12, 'cost must be 12+'); // strength 12 or more
  } // end of loop
  const add = await api.post('/api/admin/staff').set(as(admin)).send({ name: 'New One', email: 'new@kiosk.test', password: 'Brand#New2026' }); // add someone
  assert.equal(add.status, 201); // created
  const [[n]] = await pool.query("SELECT password_hash FROM staff WHERE email='new@kiosk.test'"); // their stored value
  assert.notEqual(n.password_hash, 'Brand#New2026'); // not the real password
  assert.ok(Number(n.password_hash.slice(4, 6)) >= 12); // cost 12+
}); // end of test

test('no response ever contains a password or hash field', async () => { // no leaks
  const responses = [ // every response that has user/staff data in it
    (await api.post('/api/auth/login').send({ email: 'musa2@kiosk.test', password: 'x' })).body, // failed login (try 3 of 5)
    (await api.get('/api/admin/staff').set(as(admin))).body, // staff list
    (await api.post('/api/admin/staff').set(as(admin)).send({ name: 'Leak Test', email: 'leak@kiosk.test', password: 'Leak#Test2026' })).body, // new staff
    (await api.get('/api/admin/stats').set(as(admin))).body, // dashboard
    (await api.get('/api/staff/orders').set(as(staff))).body, // orders (with handledBy)
    (await api.get('/api/guest/me').set(as(guestTok))).body, // guest details
  ]; // end of list
  for (const body of responses) assert.deepEqual(findSecretKeys(body), []); // none have password/hash keys
  const text = JSON.stringify(responses); // everything as one string
  assert.ok(!text.includes('$2b$') && !text.includes('Leak#Test2026'), 'no hash or password text anywhere'); // no hash or password value either
}); // end of test

test('login error is the same for unknown email and wrong password (no user enumeration)', async () => { // vague errors
  const a = await api.post('/api/auth/login').send({ email: 'nobody@kiosk.test', password: 'Whatever#1' }); // unknown email (try 4 of 5)
  const b = await api.post('/api/auth/login').send({ email: LOGINS.staff.email, password: 'Wrong#Pass1' }); // wrong password (try 5 of 5)
  assert.equal(a.status, 401); // refused
  assert.equal(b.status, 401); // refused
  assert.equal(a.body.error, 'Invalid login'); // same words
  assert.equal(b.body.error, 'Invalid login'); // same words
}); // end of test

test('brute force: after 5 login tries the 6th is blocked with 429, even with the right password', async () => { // rate limit
  const r = await api.post('/api/auth/login').send(LOGINS.admin); // try number 6
  assert.equal(r.status, 429); // 429 = too many requests
  assert.match(r.body.error, /Too many/); // friendly words
}); // end of test

test('brute force: guessing invite codes is blocked after 5 tries', async () => { // rate limit on codes
  const codes = []; // statuses we get
  for (let i = 0; i < 5; i++) codes.push((await api.post('/api/auth/guest').send({ code: randomCode() })).status); // tries 2..6
  assert.deepEqual(codes.slice(0, 4), [401, 401, 401, 401]); // wrong codes refused
  assert.equal(codes[4], 429); // the 6th try is blocked
}); // end of test

test('invite codes are random, well-formed and practically unique', () => { // code quality
  const seen = new Set(); // codes we've made
  for (let i = 0; i < 5000; i++) { // make 5000
    const c = randomCode(); // one code
    assert.match(c, /^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/); // right shape, no confusing letters
    seen.add(c); // remember it
  } // end of loop
  assert.equal(seen.size, 5000); // no repeats at all
}); // end of test

test('forged, wrong-secret, "none"-algorithm and expired tokens are all refused', async () => { // token tricks
  const header = Buffer.from(JSON.stringify({ alg: 'none', typ: 'JWT' })).toString('base64url'); // "unsigned" header
  const body = Buffer.from(JSON.stringify({ id: 1, role: 'admin' })).toString('base64url'); // pretend to be admin
  const tokens = [ // all the bad tokens
    `${header}.${body}.`, // alg "none" (no signature)
    jwt.sign({ id: 1, role: 'admin' }, 'attacker-secret-attacker-secret-1234'), // signed with the wrong key
    jwt.sign({ id: 1, role: 'admin', exp: Math.floor(Date.now() / 1000) - 10 }, process.env.JWT_SECRET), // expired
    admin.slice(0, -3) + 'abc', // real token with a changed signature
  ]; // end of list
  for (const t of tokens) assert.equal((await api.get('/api/admin/stats').set(as(t))).status, 401); // each refused
}); // end of test

test('a guest cannot become admin by editing their own token', async () => { // tamper test
  const [h, p, s] = guestTok.split('.'); // split the real guest token
  const payload = JSON.parse(Buffer.from(p, 'base64url').toString()); // read its middle part
  payload.role = 'admin'; // try to promote ourselves
  const forged = `${h}.${Buffer.from(JSON.stringify(payload)).toString('base64url')}.${s}`; // stitch it back
  assert.equal((await api.get('/api/admin/stats').set(as(forged))).status, 401); // signature no longer matches
}); // end of test

test('wrong roles get 403 on every protected area', async () => { // role matrix
  const checks = [ // [token, method, path]
    [guestTok, 'get', '/api/staff/orders'], [guestTok, 'post', '/api/staff/orders/1/take'], // guest -> staff
    [guestTok, 'get', '/api/admin/staff'], [guestTok, 'post', '/api/admin/events'], // guest -> admin
    [staff, 'get', '/api/admin/staff'], [staff, 'post', '/api/admin/staff'], [staff, 'patch', '/api/admin/menu/1'], // staff -> admin
    [staff, 'post', '/api/guest/orders'], [admin, 'post', '/api/guest/orders'], // staff/admin -> guest ordering
  ]; // end of list
  for (const [t, m, p] of checks) { // try each
    const r = await api[m](p).set(as(t)).send({}); // call it
    assert.equal(r.status, 403, `${m.toUpperCase()} ${p} should be 403`); // forbidden
  } // end of loop
}); // end of test

test('SQL injection attempts do nothing harmful', async () => { // injection
  const app2 = request(createApp()); // a fresh app (its own rate-limit counters), same database
  const tries = ["' OR '1'='1", "admin@kiosk.test' -- ", '" OR 1=1; DROP TABLE staff; --']; // classic attacks
  for (const t of tries) { // each attack
    assert.equal((await app2.post('/api/auth/login').send({ email: t, password: t })).status, 401); // login refused
  } // end of loop
  assert.equal((await app2.post('/api/auth/guest').send({ code: "' OR '1'='1" })).status, 401); // invite code refused
  assert.equal((await api.get("/api/staff/orders?status=received' OR '1'='1").set(as(staff))).status, 400); // filter refused
  assert.equal((await api.get('/api/staff/orders/1 OR 1=1').set(as(staff))).status, 400); // id refused
  assert.equal((await api.post('/api/guest/orders').set(as(guestTok)).send({ items: [{ menuItemId: '1 OR 1=1', qty: 1 }] })).status, 400); // order refused
  const evil = await api.post('/api/admin/events').set(as(admin)).send({ name: "Robert'); DROP TABLE events;--", date: '2027-01-01' }); // stored as plain text
  assert.equal(evil.status, 201); // saved safely as a name
  const [[c]] = await pool.query('SELECT COUNT(*) AS n FROM staff'); // staff table still there?
  assert.ok(c.n >= 3); // yes
  const [[e]] = await pool.query('SELECT name FROM events WHERE id = ?', [evil.body.id]); // the "evil" event
  assert.equal(e.name, "Robert'); DROP TABLE events;--"); // stored exactly as text, nothing ran
}); // end of test

test('safe headers are set and Express is hidden', async () => { // helmet
  const r = await api.get('/api/health'); // any response
  assert.equal(r.headers['x-powered-by'], undefined); // no "Express" advert
  assert.equal(r.headers['x-content-type-options'], 'nosniff'); // helmet header
  assert.ok(r.headers['content-security-policy']); // helmet header
}); // end of test

test('CORS: unknown websites are not allowed to call the API from a browser', async () => { // CORS
  const r = await api.get('/api/health').set('Origin', 'https://evil.example'); // pretend to be a website
  assert.equal(r.headers['access-control-allow-origin'], undefined); // browser would block it
}); // end of test

test('huge request bodies are refused (413) and errors never show a stack trace', async () => { // body limit + errors
  const big = await api.post('/api/auth/guest').set('Content-Type', 'application/json').send(JSON.stringify({ code: 'x'.repeat(20000) })); // 20 KB
  assert.equal(big.status, 413); // too large
  assert.ok(!/\n\s+at /.test(JSON.stringify(big.body)) && !JSON.stringify(big.body).includes('.js:')); // no stack trace lines or file names
  const broken = await api.post('/api/admin/events').set(as(admin)).set('Content-Type', 'application/json').send('{"name":'); // broken JSON
  assert.equal(broken.status, 400); // clean 400
  assert.deepEqual(Object.keys(broken.body), ['error']); // only a short message
}); // end of test

test('server refuses to start in production with a weak JWT secret', async () => { // secret check
  const { spawnSync } = require('child_process'); // run a separate Node process
  const r = spawnSync(process.execPath, ['-e', "require('./src/config')"], { // just load the config
    cwd: require('path').join(__dirname, '..'), // in the backend folder
    env: { ...process.env, NODE_ENV: 'production', JWT_SECRET: 'short' }, // production + weak secret
    encoding: 'utf8', // read output as text
  }); // end of spawnSync
  assert.notEqual(r.status, 0); // it crashed on purpose
  assert.match(r.stderr, /JWT_SECRET must be set/); // with a clear reason
}); // end of test
