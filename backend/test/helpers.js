// helpers.js — shared test tools: use a separate test database, reset it, and start a real server.

process.env.NODE_ENV = 'test'; // tell the server it is being tested (keeps logs quiet)
process.env.DB_NAME = process.env.TEST_DB_NAME || 'event_kiosk_test'; // never touch the real database
process.env.JWT_SECRET = process.env.JWT_SECRET_TEST || 'test-secret-that-is-at-least-32-characters-long'; // a fixed test secret
process.env.RATE_LIMIT_LOGIN_MAX = process.env.RATE_LIMIT_LOGIN_MAX || '1000'; // most tests log in a lot, so allow many tries
process.env.RATE_LIMIT_CODE_MAX = process.env.RATE_LIMIT_CODE_MAX || '1000'; // same for invite codes
process.env.RATE_LIMIT_INVITE_MAX = process.env.RATE_LIMIT_INVITE_MAX || '1000'; // same for the public invite page (the dedicated test lowers this)

const fs = require('fs'); // read the SQL files
const path = require('path'); // build file paths
const http = require('http'); // Node's web server
const mysql = require('mysql2/promise'); // MySQL driver
const config = require('../src/config'); // settings (now pointing at the test database)
const { createApp } = require('../src/app'); // our Express app
const realtime = require('../src/realtime'); // Socket.IO
const { migrate } = require('../src/migrate'); // v1.3: the setup script runs this after the SQL files, so tests do too

const CODES = { ada: 'RVPB-XQMT', emeka: 'DSJE-8WM4' }; // demo invite codes from seed.sql
const LOGINS = { // demo logins from seed.sql
  admin: { email: 'admin@kiosk.test', password: 'Admin@Kiosk2026' }, // the admin
  staff: { email: 'staff@kiosk.test', password: 'Staff@Kiosk2026' }, // Kemi (staff)
  tunde: { email: 'tunde@kiosk.test', password: 'Staff@Kiosk2026' }, // Tunde (staff)
}; // end of LOGINS

async function resetDb() { // wipes the test database and loads fresh demo data
  const conn = await mysql.createConnection({ ...config.db, multipleStatements: true }); // our SQL files have many statements
  const dir = path.join(__dirname, '..', '..', 'database'); // the /database folder
  await conn.query(fs.readFileSync(path.join(dir, 'schema.sql'), 'utf8')); // build tables
  await conn.query(fs.readFileSync(path.join(dir, 'seed.sql'), 'utf8')); // add demo data
  await migrate(conn, { quiet: true }); // v1.3: same as "npm run db:setup": fills the default menu (and gives the menu-less demo event 3 a copy)
  await conn.end(); // close
} // end of resetDb

function startServer() { // starts the real server on a random free port
  return new Promise((resolve) => { // finish when it is listening
    const server = http.createServer(createApp()); // same app as production
    realtime.attach(server); // with Socket.IO
    server.listen(0, '127.0.0.1', () => { // port 0 = "pick any free port"
      resolve({ server, url: `http://127.0.0.1:${server.address().port}` }); // hand back the address
    }); // end of listen
  }); // end of Promise
} // end of startServer

function findSecretKeys(value, found = []) { // looks through any JSON for keys that mention password or hash
  if (Array.isArray(value)) value.forEach((v) => findSecretKeys(v, found)); // check every list item
  else if (value && typeof value === 'object') { // an object: check each key
    for (const [k, v] of Object.entries(value)) { // every key/value pair
      if (/password|hash/i.test(k)) found.push(k); // suspicious key name
      findSecretKeys(v, found); // look deeper inside
    } // end of loop
  } // end of object branch
  return found; // all suspicious keys (should be empty)
} // end of findSecretKeys

module.exports = { resetDb, startServer, findSecretKeys, CODES, LOGINS, pool: require('../src/db') }; // share the tools
