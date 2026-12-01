// migrate.js — brings an EXISTING database up to date without deleting anything.
// Safe to run again and again: each step first checks if it was already done.
// Version 1.1 adds two columns to the staff table:
//   status   = pending / approved / rejected  (new sign-ups wait as "pending" until the main admin approves them)
//   is_owner = 1 for the ONE main admin (the owner), who is the only person allowed to approve or reject sign-ups

async function columnExists(conn, table, column) { // asks MySQL if a column is already there
  const [rows] = await conn.query( // information_schema is MySQL's own list of tables and columns
    'SELECT COUNT(*) AS n FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?', // safe "?" placeholders
    [table, column], // the table and column we're looking for
  ); // end of query
  return Number(rows[0].n) > 0; // true if it exists
} // end of columnExists

async function tableExists(conn, table) { // asks MySQL if a table is already there
  const [rows] = await conn.query( // look in MySQL's own list of tables
    'SELECT COUNT(*) AS n FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?', // safe "?" placeholder
    [table], // the table we're looking for
  ); // end of query
  return Number(rows[0].n) > 0; // true if it exists
} // end of tableExists

async function migrate(conn, { quiet = false } = {}) { // runs every step; returns a list of what it changed
  const log = (msg) => { if (!quiet) console.log(msg); }; // prints progress unless told to stay quiet
  const changes = []; // what we actually changed this time
  if (!(await tableExists(conn, 'staff'))) { // no staff table means the database was never set up
    throw new Error('The staff table is missing. Run "npm run db:setup:clean" first to create the tables.'); // explain and stop
  } // end of missing-table check

  if (!(await columnExists(conn, 'staff', 'status'))) { // step 1: the status column
    // DEFAULT 'approved' means every account that already exists (like your current admin) keeps working
    await conn.query("ALTER TABLE staff ADD COLUMN status ENUM('pending','approved','rejected') NOT NULL DEFAULT 'approved' AFTER role"); // fixed SQL, no user input
    changes.push('added staff.status (existing accounts set to approved)'); // remember it
  } // end of step 1

  if (!(await columnExists(conn, 'staff', 'is_owner'))) { // step 2: the owner flag
    await conn.query('ALTER TABLE staff ADD COLUMN is_owner TINYINT(1) NOT NULL DEFAULT 0 AFTER status'); // fixed SQL, no user input
    changes.push('added staff.is_owner'); // remember it
  } // end of step 2

  const [[owners]] = await conn.query('SELECT COUNT(*) AS n FROM staff WHERE is_owner = 1'); // step 3: is there an owner yet?
  if (Number(owners.n) === 0) { // nobody is the owner yet (an older database)
    const [[first]] = await conn.query( // the FIRST approved admin ever made (on a clean setup, that's you)
      "SELECT id, email FROM staff WHERE role = 'admin' AND status = 'approved' ORDER BY id LIMIT 1", // oldest admin first
    ); // end of query
    if (first) { // there is an admin
      await conn.query('UPDATE staff SET is_owner = 1 WHERE id = ?', [first.id]); // make them the owner
      changes.push(`made ${first.email} the main admin (owner)`); // remember it
    } // end of admin found
  } // end of step 3

  if (changes.length === 0) log('Database is already up to date. Nothing to change.'); // nothing to do
  else changes.forEach((c) => log(`Migration: ${c}`)); // say what changed
  return changes; // let tests check what happened
} // end of migrate

module.exports = { migrate, columnExists }; // share with the scripts and tests
