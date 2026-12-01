// db-setup.js — creates the tables and loads the demo data:  npm run db:setup
// (It uses the DB_* values from .env. The database itself must already exist.)

const fs = require('fs'); // read files
const path = require('path'); // build file paths that work on Windows and Linux
const mysql = require('mysql2/promise'); // MySQL driver
const config = require('../src/config'); // settings

async function run() { // the main job
  const conn = await mysql.createConnection({ ...config.db, multipleStatements: true }); // our own SQL files have many statements, so allow it here only
  const dir = path.join(__dirname, '..', '..', 'database'); // the /database folder
  await conn.query(fs.readFileSync(path.join(dir, 'schema.sql'), 'utf8')); // create the tables (drops old ones first!)
  if (!process.argv.includes('--no-seed')) { // unless told not to
    await conn.query(fs.readFileSync(path.join(dir, 'seed.sql'), 'utf8')); // add the demo data
  } // end of seed step
  await conn.end(); // close the connection
  console.log(`Database "${config.db.database}" is ready.`); // done
} // end of run

run().catch((e) => { console.error('Database setup failed:', e.message); process.exit(1); }); // show the problem and stop
