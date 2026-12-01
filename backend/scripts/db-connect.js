// db-connect.js — shared by "npm run db:setup" and "npm run db:setup:clean".
// It connects to MySQL WITHOUT picking a database, creates the database if it's missing, then switches to it.
// (That fixes "Unknown database 'event_kiosk'" on a brand-new MySQL install.)

const mysql = require('mysql2/promise'); // MySQL driver

function safeDbName(name) { // checks a database name is plain letters, digits and _ only (so it can't sneak in SQL)
  if (typeof name !== 'string' || !/^[A-Za-z0-9_]{1,64}$/.test(name)) { // empty, too long, or has other characters
    throw new Error(`DB_NAME "${name}" is not allowed. Use only letters, numbers and _ (for example event_kiosk). Nothing was changed.`); // explain and stop
  } // end of check
  return name; // the name is safe to use
} // end of safeDbName

async function connectAndCreateDb(db) { // opens a connection, makes sure the database exists, and uses it
  const name = safeDbName(db.database); // check the name first
  const conn = await mysql.createConnection({ ...db, database: undefined, multipleStatements: true }); // connect without a database (our SQL files have many statements)
  try { // if anything below fails, close the connection
    await conn.query(`CREATE DATABASE IF NOT EXISTS \`${name}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci`); // create it if missing (keeps it if it's there); name was checked above
    await conn.query(`USE \`${name}\``); // work inside that database from now on
  } catch (e) { // something went wrong
    await conn.end(); // close the connection
    throw e; // pass the problem on
  } // end of try
  return conn; // ready to use
} // end of connectAndCreateDb

module.exports = { safeDbName, connectAndCreateDb }; // share with both setup scripts
