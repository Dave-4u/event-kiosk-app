// invite-page.test.js — the public invite page: a real code works, a bad one is a generic 404, HTML is escaped, and the page is rate limited.

const { test, before, after } = require('node:test'); // Node's test runner
const assert = require('node:assert/strict'); // checks
const request = require('supertest'); // HTTP client for tests
const { resetDb, startServer, CODES, LOGINS, pool } = require('./helpers'); // our test tools
const { createApp } = require('../src/app'); // a fresh app with fresh rate-limit counters
const config = require('../src/config'); // so the rate-limit test can lower the cap safely
const { escapeHtml, normalizeCode, formatEventDate } = require('../src/invite-page'); // helpers under test

let srv; // the running server
let api; // HTTP client
let admin; // admin token, for adding a guest with a tricky name

before(async () => { // runs once
  await resetDb(); // fresh demo data
  srv = await startServer(); // start
  api = request(srv.url); // client
  admin = (await api.post('/api/auth/login').send(LOGINS.admin)).body.token; // admin, so we can add a guest
}); // end of before
after(async () => { srv.server.close(); await pool.end(); }); // clean up

const as = (t) => ({ Authorization: `Bearer ${t}` }); // header helper

test('normalizeCode accepts dashed, undashed and lower-case codes, and rejects junk', () => { // the cleaner
  assert.equal(normalizeCode('rvpb-xqmt'), 'RVPB-XQMT'); // lower case with a dash
  assert.equal(normalizeCode('  RVPBXQMT  '), 'RVPB-XQMT'); // no dash, extra spaces
  assert.equal(normalizeCode('not a code'), null); // words are not a code
  assert.equal(normalizeCode('<script>'), null); // HTML is not a code
  assert.equal(normalizeCode('AAAA-AAAA'), 'AAAA-AAAA'); // A is in the alphabet, so this shape is accepted (it just isn't in the database)
  assert.equal(normalizeCode('IIII-IIII'), null); // I is left out of codes (looks like 1), so this is rejected
}); // end of test

test('formatEventDate writes a friendly calendar date and does not shift the day', () => { // dates
  assert.equal(formatEventDate('2026-12-12'), 'Saturday, 12 December 2026'); // Ada's wedding day
  assert.equal(formatEventDate('2027-01-09'), 'Saturday, 9 January 2027'); // no leading zero on the day
}); // end of test

test('a valid invite code shows that guest, their seat and their event, and nobody else', async () => { // happy path
  const r = await api.get(`/invite/${CODES.ada}`); // Ada's real code
  assert.equal(r.status, 200); // found
  assert.match(r.headers['content-type'], /text\/html/); // it's a web page
  assert.equal(r.headers['cache-control'].includes('no-store'), true); // not cached
  const html = r.text; // the page
  assert.match(html, /You.re invited, Ada!/); // greeting
  assert.match(html, /Johnson Wedding/); // her event
  assert.match(html, /Eko Hotel, Victoria Island/); // the venue
  assert.match(html, /Saturday, 12 December 2026/); // the date in plain words
  assert.match(html, />4</); // table 4
  assert.match(html, />3</); // seat 3
  assert.match(html, /RVPB-XQMT/); // her code, so she can type it if needed
  assert.match(html, /eventkiosk:\/\/invite\?code=RVPB-XQMT/); // the custom-scheme link (in the page)
  assert.match(html, /intent:\/\/invite\?code=RVPB-XQMT/); // the Android intent link on the orange button
  assert.match(html, /Open in Event Kiosk/); // the button label
  assert.match(html, /Ask your host to send you Event Kiosk/); // no APK_DOWNLOAD_URL in tests, so this note shows
  assert.doesNotMatch(html, /Emeka Obi/); // her table-mate is not mentioned
  assert.doesNotMatch(html, /DSJE-8WM4/); // nor is his code
  assert.doesNotMatch(html, /Zainab|Funmi|Chidi|admin@kiosk/); // and nobody else
  assert.doesNotMatch(html, /<script>/); // the page itself has no scripts
}); // end of test

test('the short /i/ link and a lower-case code also work', async () => { // aliases
  const r = await api.get('/i/rvpbxqmt'); // short path, no dash, lower case
  assert.equal(r.status, 200); // found
  assert.match(r.text, /You.re invited, Ada!/); // same page
}); // end of test

test('an unknown or badly shaped code gets the same generic 404, with no leak', async () => { // no enumeration
  const unknown = await api.get('/invite/ZZZZ-YYYY'); // well-shaped but not in the database (Z and Y are in the alphabet)
  const junk = await api.get('/invite/not-a-real-code'); // badly shaped
  const xss = await api.get('/invite/%3Cscript%3Ealert(1)%3C%2Fscript%3E'); // a code that looks like HTML
  assert.equal(unknown.status, 404); // not found
  assert.equal(junk.status, 404); // not found
  assert.equal(xss.status, 404); // not found
  assert.equal(unknown.text, junk.text); // the exact same page both times
  assert.equal(junk.text, xss.text); // and for the HTML-looking one too
  assert.match(unknown.text, /We couldn't find that invite/); // friendly words
  assert.doesNotMatch(unknown.text, /ZZZZ-YYYY|not-a-real-code|<script>|Ada Johnson|RVPB-XQMT|Johnson Wedding/); // no code, no guest, no event
  assert.doesNotMatch(xss.text, /<script>/); // the attempt is not echoed as live HTML
}); // end of test

test('names, venues and event titles are escaped so HTML in a name cannot run', async () => { // XSS
  const nasty = { name: 'Eve <script>alert(1)</script> & "O\'Neil"', eventId: 1, table: 9, seat: 9 }; // a name full of special characters
  const add = await api.post('/api/admin/guests').set(as(admin)).send(nasty); // add her (event name is already safe; we also tweak the event)
  assert.equal(add.status, 201); // created
  await pool.query("UPDATE events SET name = 'Johnson <b>Wedding</b> & Co', venue = 'Eko <img src=x onerror=alert(1)>' WHERE id = 1"); // put HTML in the event too
  const r = await api.get(`/invite/${add.body.inviteCode}`); // open her page
  assert.equal(r.status, 200); // it's a real guest, so the page loads
  const html = r.text; // the page
  assert.match(html, /You.re invited, Eve!/); // first name is just "Eve" (the word before the first space), with no HTML
  assert.match(html, /Johnson &lt;b&gt;Wedding&lt;\/b&gt; &amp; Co/); // event title escaped
  assert.match(html, /Eko &lt;img src=x onerror=alert\(1\)&gt;/); // venue escaped
  assert.doesNotMatch(html, /<script>alert\(1\)<\/script>/); // the raw script is not in the page
  assert.doesNotMatch(html, /<b>Wedding<\/b>/); // the raw tag is not in the page
  assert.doesNotMatch(html, /<img src=x/); // the raw image is not in the page
  await pool.query("UPDATE events SET name = 'Johnson Wedding', venue = 'Eko Hotel, Victoria Island' WHERE id = 1"); // put the demo event back, so later tests stay tidy
}); // end of test

test('escapeHtml turns the usual HTML characters into safe text', () => { // the helper itself
  assert.equal(escapeHtml('<script>"x" & \'y\'</script>'), '&lt;script&gt;&quot;x&quot; &amp; &#39;y&#39;&lt;/script&gt;'); // all five
}); // end of test

test('opening the invite page too many times from one visitor is blocked with 429', async () => { // rate limit
  const previous = config.rateLimit.inviteMax; // remember the test default (1000)
  config.rateLimit.inviteMax = 3; // three views, then stop (this does not affect the already-running server)
  try { // always put the cap back
    const fresh = request(createApp()); // a new app that reads the lower cap
    const codes = []; // the answers
    for (let i = 0; i < 4; i += 1) { // four tries
      codes.push((await fresh.get(`/invite/${CODES.ada}`).set('X-Forwarded-For', '203.0.113.40')).status); // same visitor
    } // end of loop
    assert.deepEqual(codes, [200, 200, 200, 429]); // the 4th is blocked
    const last = await fresh.get(`/invite/${CODES.ada}`).set('X-Forwarded-For', '203.0.113.40'); // one more
    assert.equal(last.status, 429); // still blocked
    assert.match(last.text, /Please wait a few minutes/); // friendly HTML, not JSON
    const other = await fresh.get(`/invite/${CODES.ada}`).set('X-Forwarded-For', '203.0.113.41'); // a different visitor
    assert.equal(other.status, 200); // they are not punished for the first person
  } finally { // always
    config.rateLimit.inviteMax = previous; // put the cap back for any later tests
  } // end of try/finally
}); // end of test

test('assetlinks.json is hidden until a signing certificate is configured', async () => { // App Links file
  const hidden = await api.get('/.well-known/assetlinks.json'); // not configured in tests
  assert.equal(hidden.status, 404); // looks like any other missing page
  const previous = config.androidCertSha256; // remember
  config.androidCertSha256 = 'AABBCCDDEEFF00112233445566778899AABBCCDD'; // 40 hex chars (shorter than a real SHA-256, fine for the test)
  try { // always put it back
    const shown = await request(createApp()).get('/.well-known/assetlinks.json'); // a new app reads the new value
    assert.equal(shown.status, 200); // now it is there
    assert.equal(shown.body[0].target.package_name, 'com.officialdev.eventkiosk'); // our app
    assert.match(shown.body[0].target.sha256_cert_fingerprints[0], /AA:BB:CC/); // colon-separated
  } finally { // always
    config.androidCertSha256 = previous; // put it back
  } // end of try/finally
}); // end of test
