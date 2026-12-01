// signup-limit.test.js — sign-up is rate limited per visitor, and the visitor is the REAL one behind cloudflared.

process.env.RATE_LIMIT_SIGNUP_MAX = '3'; // in THIS test file only: 3 sign-ups per window

const { test, before, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const request = require('supertest'); // HTTP client for tests
const { resetDb, pool } = require('./helpers'); // our test tools
const { createApp } = require('../src/app'); // a fresh app with fresh counters
const config = require('../src/config'); // to check the proxy setting

before(async () => { await resetDb(); }); // fresh data
after(async () => { await resetDb(); await pool.end(); }); // tidy up for other test files

const body = (n) => ({ name: `Person ${n}`, email: `p${n}@kiosk.test`, password: 'Person2026Ok', role: 'staff' }); // a valid sign-up

test('the 4th sign-up from the same visitor within the window gets 429', async () => { // rate limit
  const api = request(createApp()); // fresh counters
  const codes = []; // the answers
  for (let i = 1; i <= 4; i += 1) codes.push((await api.post('/api/auth/signup').set('X-Forwarded-For', '203.0.113.7').send(body(i))).status); // 4 tries, same visitor
  assert.deepEqual(codes, [202, 202, 202, 429]); // the 4th is blocked
}); // end of test

test('behind a tunnel on this PC, two different visitors get their own limits (trust proxy = loopback)', async () => { // real IPs
  assert.equal(config.trustProxy, 'loopback'); // the safe default
  const api = request(createApp()); // fresh counters
  for (let i = 10; i < 13; i += 1) await api.post('/api/auth/signup').set('X-Forwarded-For', '198.51.100.1').send(body(i)); // visitor A uses all 3
  const a = await api.post('/api/auth/signup').set('X-Forwarded-For', '198.51.100.1').send(body(13)); // A again
  const b = await api.post('/api/auth/signup').set('X-Forwarded-For', '198.51.100.2').send(body(14)); // visitor B
  assert.equal(a.status, 429); // A is blocked
  assert.equal(b.status, 202); // B is not punished for A
}); // end of test

test('TRUST_PROXY values are read safely', () => { // the setting
  assert.equal(config.readTrustProxy(''), 'loopback'); // default
  assert.equal(config.readTrustProxy('1'), 1); // one proxy (old setting still works)
  assert.equal(config.readTrustProxy('off'), false); // off
  assert.throws(() => config.readTrustProxy('true'), /fake their IP/); // too trusting
}); // end of test

test('someone connecting DIRECTLY (not through the tunnel) cannot fake X-Forwarded-For to dodge the limit', async (t) => { // anti-spoofing
  const os = require('os'); // to find this computer's network address
  const http = require('http'); // Node's web server
  const lan = Object.values(os.networkInterfaces()).flat().find((a) => a && a.family === 'IPv4' && !a.internal); // a non-loopback address
  if (!lan) return t.skip('no network address on this machine'); // nothing to test with
  const server = http.createServer(createApp()); // a fresh app with fresh counters
  await new Promise((r) => server.listen(0, lan.address, r)); // listen on the network address, NOT on localhost
  const url = `http://${lan.address}:${server.address().port}`; // its address
  try { // always close the server
    const codes = []; // the answers
    for (let i = 20; i < 24; i += 1) { // 4 tries, each pretending to be a different visitor
      codes.push((await request(url).post('/api/auth/signup').set('X-Forwarded-For', `192.0.2.${i}`).send(body(i))).status); // fake header
    } // end of loop
    assert.deepEqual(codes, [202, 202, 202, 429]); // the fake header was ignored: still blocked on the 4th
  } finally { server.close(); } // tidy up
}); // end of test
