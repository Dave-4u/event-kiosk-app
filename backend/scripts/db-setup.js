// db-setup.js — creates the tables and loads the demo data:  npm run db:setup
// (It uses the DB_* values from .env. If the database doesn't exist yet, it is created.)

const fs = require('fs'); // read files
const path = require('path'); // build file paths that work on Windows and Linux
const { connectAndCreateDb } = require('./db-connect'); // connects and creates the database if missing
const config = require('../src/config'); // settings
const { migrate } = require('../src/migrate'); // brings the tables up to date (adds new columns, picks the owner)

async function run() { // the main job
  const conn = await connectAndCreateDb(config.db); // connect, create the database if missing, and use it
  const dir = path.join(__dirname, '..', '..', 'database'); // the /database folder
  await conn.query(fs.readFileSync(path.join(dir, 'schema.sql'), 'utf8')); // create the tables (drops old ones first!)
  if (!process.argv.includes('--no-seed')) { // unless told not to
    await conn.query(fs.readFileSync(path.join(dir, 'seed.sql'), 'utf8')); // add the demo data
  } // end of seed step
  await migrate(conn, { quiet: true }); // newest columns + make the first admin the owner (no-op if already done)
  await conn.end(); // close the connection
  console.log(`Database "${config.db.database}" is ready.`); // done
} // end of run

run().catch((e) => { console.error('Database setup failed:', e.message); process.exit(1); }); // show the problem and stop
