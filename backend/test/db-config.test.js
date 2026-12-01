// db-config.test.js — checks the MySQL connection options: public-key retrieval and TLS (DB_SSL).

const { test } = require('node:test'); // Node's built-in test runner
const assert = require('node:assert/strict'); // "this must be true" checks
const fs = require('fs'); // write a pretend certificate file
const os = require('os'); // find a temporary folder
const path = require('path'); // build file paths
const mysql = require('mysql2/promise'); // the real driver, to prove it accepts our options
const { buildDbConfig } = require('../src/config'); // the function under test

test('public key retrieval is ON by default only when the database is on this computer', () => { // the safe default
  for (const host of ['localhost', '127.0.0.1', '::1', 'LOCALHOST', undefined]) { // all the "this computer" names (and not set)
    assert.equal(buildDbConfig({ DB_HOST: host }).allowPublicKeyRetrieval, true, String(host)); // on
  } // end of loop
  for (const host of ['db.example.com', '10.0.0.5', '192.168.1.20']) { // other computers
    assert.equal(buildDbConfig({ DB_HOST: host }).allowPublicKeyRetrieval, false, host); // off
  } // end of loop
}); // end of test

test('DB_ALLOW_PUBLIC_KEY_RETRIEVAL in .env always wins', () => { // you can override the default
  assert.equal(buildDbConfig({ DB_HOST: '127.0.0.1', DB_ALLOW_PUBLIC_KEY_RETRIEVAL: 'false' }).allowPublicKeyRetrieval, false); // forced off locally
  assert.equal(buildDbConfig({ DB_HOST: 'db.example.com', DB_ALLOW_PUBLIC_KEY_RETRIEVAL: 'true' }).allowPublicKeyRetrieval, true); // forced on remotely
  assert.equal(buildDbConfig({ DB_ALLOW_PUBLIC_KEY_RETRIEVAL: '0' }).allowPublicKeyRetrieval, false); // "0" means no
  assert.throws(() => buildDbConfig({ DB_ALLOW_PUBLIC_KEY_RETRIEVAL: 'maybe' }), /must be true or false/); // typos are caught
}); // end of test

test('DB_SSL=true turns on TLS that checks the certificate; DB_SSL_CA adds your own certificate', () => { // TLS
  assert.equal(buildDbConfig({}).ssl, undefined); // off by default
  assert.deepEqual(buildDbConfig({ DB_SSL: 'true' }).ssl, { rejectUnauthorized: true }); // on, and fake certificates are refused
  const ca = path.join(os.tmpdir(), 'kiosk-test-ca.pem'); // a pretend certificate file
  fs.writeFileSync(ca, '-----BEGIN CERTIFICATE-----\nTEST\n-----END CERTIFICATE-----\n'); // write it
  assert.match(buildDbConfig({ DB_SSL: 'yes', DB_SSL_CA: ca }).ssl.ca, /BEGIN CERTIFICATE/); // its contents are used
  assert.throws(() => buildDbConfig({ DB_SSL: 'sure' }), /DB_SSL must be true or false/); // typos are caught
}); // end of test

test('the MySQL driver accepts these options as they are', async () => { // no "unknown option" surprises
  const pool = mysql.createPool({ ...buildDbConfig({ DB_HOST: '127.0.0.1', DB_SSL: 'true' }), connectionLimit: 1 }); // build a pool without connecting
  assert.equal(pool.pool.config.connectionConfig.allowPublicKeyRetrieval, true); // the driver kept our setting
  assert.equal(pool.pool.config.connectionConfig.ssl.rejectUnauthorized, true); // and the TLS setting
  await pool.end(); // tidy up
}); // end of test
