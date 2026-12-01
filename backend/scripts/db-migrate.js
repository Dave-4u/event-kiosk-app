// db-migrate.js — updates your EXISTING database to the newest version:  npm run db:migrate
// It never deletes data. Run it after "git pull" whenever the release notes say so. Running it twice is harmless.

const { connectAndCreateDb } = require('./db-connect'); // connects using the DB_* values from .env
const config = require('../src/config'); // settings (DB_* values from .env)
const { migrate } = require('../src/migrate'); // the actual update steps

async function run() { // the main job
  const conn = await connectAndCreateDb(config.db); // connect to the database named in .env
  try { // always close the connection at the end
    await migrate(conn); // add any missing columns; prints what it did
    console.log(`Database "${config.db.database}" is ready for this version of the server.`); // done
  } finally { // whatever happened
    await conn.end(); // close the connection
  } // end of try
} // end of run

run().catch((e) => { console.error('Migration stopped:', e.message); process.exit(1); }); // show the problem and stop
