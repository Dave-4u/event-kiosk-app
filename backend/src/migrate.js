// migrate.js — brings an EXISTING database up to date without deleting anything.
// Safe to run again and again: each step first checks if it was already done.
// Version 1.1 adds two columns to the staff table:
//   status   = pending / approved / rejected  (new sign-ups wait as "pending" until the main admin approves them)
//   is_owner = 1 for the ONE main admin (the owner), who is the only person allowed to approve or reject sign-ups
// Version 1.3 adds:
//   staff.status 'suspended'          (an admin can pause an account; it can't sign in until it's un-suspended)
//   menu_items.category in 5 sections (food, protein, small_chops, soft_drink, alcohol) instead of food/drink
//   orders.resolved_by / resolved_by_name / resolved_at, and the complaint columns
//   the menu_defaults table           (the menu every new event starts with), and fills any event that has no menu yet

const { categoryFor, CATEGORIES } = require('./menu-sections'); // v1.3: works out the new section for old food/drink rows
const { ensureDefaults, copyDefaultsToEvent } = require('./default-menu'); // v1.3: the default menu helpers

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

async function columnType(conn, table, column) { // v1.3: the column's full type, like "enum('food','drink')" (empty if missing)
  const [rows] = await conn.query( // information_schema knows each column's type
    'SELECT COLUMN_TYPE AS t FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?', // safe "?" placeholders
    [table, column], // the table and column
  ); // end of query
  return rows[0] ? String(rows[0].t) : ''; // the type text, or empty
} // end of columnType

async function constraintExists(conn, table, name) { // v1.3: is a named foreign key already there?
  const [rows] = await conn.query( // MySQL's own list of constraints
    'SELECT COUNT(*) AS n FROM information_schema.TABLE_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = ? AND CONSTRAINT_NAME = ?', // safe "?" placeholders
    [table, name], // the table and the constraint name
  ); // end of query
  return Number(rows[0].n) > 0; // true if it exists
} // end of constraintExists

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

  // ---------- version 1.3 ----------
  const statusType = await columnType(conn, 'staff', 'status'); // step 4: can an account be suspended yet?
  if (!statusType.includes("'suspended'")) { // not yet
    await conn.query("ALTER TABLE staff MODIFY COLUMN status ENUM('pending','approved','rejected','suspended') NOT NULL DEFAULT 'approved'"); // fixed SQL; existing values all stay valid
    changes.push("added 'suspended' to staff.status"); // remember it
  } // end of step 4

  const catType = await columnType(conn, 'menu_items', 'category'); // step 5: the five menu sections
  if (/'drink'/.test(catType) || !catType.includes("'small_chops'")) { // still the old food/drink column (or a half-finished earlier run)
    await conn.query("ALTER TABLE menu_items MODIFY COLUMN category ENUM('food','drink','protein','small_chops','soft_drink','alcohol') NOT NULL DEFAULT 'food'"); // first allow old AND new values together
    const [items] = await conn.query('SELECT id, name, description, category FROM menu_items'); // every menu item on every event
    const moved = {}; // how many went to each section, for the summary line
    for (const it of items) { // one at a time, so each row gets its own answer
      const next = categoryFor(it.name, it.description, it.category); // the new section (from the Nigerian list, the 18+ label, or Food)
      moved[next] = (moved[next] || 0) + 1; // count it
      if (next !== it.category) await conn.query('UPDATE menu_items SET category = ? WHERE id = ?', [next, it.id]); // only write rows that change
    } // end of loop
    await conn.query(`ALTER TABLE menu_items MODIFY COLUMN category ENUM(${CATEGORIES.map((c) => `'${c}'`).join(',')}) NOT NULL DEFAULT 'food'`); // now only the five sections (CATEGORIES is our own fixed list)
    changes.push(`split the menu into 5 sections (${CATEGORIES.map((c) => `${c}: ${moved[c] || 0}`).join(', ')})`); // say how many went where
  } // end of step 5

  const orderColumns = [ // step 6: who resolved each order, and the complaint columns
    ['resolved_by', 'INT NULL AFTER handled_by'], // which staff member marked it resolved
    ['resolved_by_name', 'VARCHAR(120) NULL AFTER resolved_by'], // their name at that moment
    ['resolved_at', 'TIMESTAMP NULL DEFAULT NULL AFTER resolved_by_name'], // when
    ['complaint', 'VARCHAR(255) NULL AFTER resolved_at'], // what the guest said was wrong
    ["complaint_status", "ENUM('open','fixed') NULL AFTER complaint"], // empty / open / fixed
    ['complaint_at', 'TIMESTAMP NULL DEFAULT NULL AFTER complaint_status'], // when they complained
    ['complaint_fixed_by', 'INT NULL AFTER complaint_at'], // who sorted it
    ['complaint_fixed_at', 'TIMESTAMP NULL DEFAULT NULL AFTER complaint_fixed_by'], // when it was sorted
  ]; // end of list (fixed text only, never user input)
  for (const [col, def] of orderColumns) { // each column
    if (!(await columnExists(conn, 'orders', col))) { // only if it's missing
      await conn.query(`ALTER TABLE orders ADD COLUMN ${col} ${def}`); // fixed SQL from the list above
      changes.push(`added orders.${col}`); // remember it
    } // end of missing column
  } // end of loop
  if (!(await constraintExists(conn, 'orders', 'fk_order_resolver'))) { // the resolver link
    await conn.query('ALTER TABLE orders ADD CONSTRAINT fk_order_resolver FOREIGN KEY (resolved_by) REFERENCES staff(id) ON DELETE SET NULL'); // deleting staff just clears it
    changes.push('linked orders.resolved_by to staff'); // remember it
  } // end of resolver link
  if (!(await constraintExists(conn, 'orders', 'fk_order_fixer'))) { // the complaint-fixer link
    await conn.query('ALTER TABLE orders ADD CONSTRAINT fk_order_fixer FOREIGN KEY (complaint_fixed_by) REFERENCES staff(id) ON DELETE SET NULL'); // deleting staff just clears it
    changes.push('linked orders.complaint_fixed_by to staff'); // remember it
  } // end of fixer link

  if (!(await tableExists(conn, 'menu_defaults'))) { // step 7: the default menu table
    await conn.query(`CREATE TABLE menu_defaults (
      id INT AUTO_INCREMENT PRIMARY KEY, -- unique number (also the order items are copied in)
      name VARCHAR(120) NOT NULL UNIQUE, -- the dish or drink; each name only once
      description VARCHAR(255) NOT NULL DEFAULT '', -- a short line about it
      category ENUM('food','protein','small_chops','soft_drink','alcohol') NOT NULL DEFAULT 'food' -- which menu section
    )`); // fixed SQL, same as schema.sql
    changes.push('added the menu_defaults table'); // remember it
  } // end of table
  const filled = await ensureDefaults(conn); // put the Nigerian menu in it the first time (does nothing if it already has items)
  if (filled) changes.push(`filled the default menu with ${filled} items`); // remember it

  const [empty] = await conn.query( // step 8: events that have no menu at all (like one made on v1.2, which never copied a menu)
    'SELECT e.id, e.name FROM events e WHERE NOT EXISTS (SELECT 1 FROM menu_items m WHERE m.event_id = e.id) ORDER BY e.id', // fixed SQL
  ); // end of query
  for (const ev of empty) { // each empty event
    const added = await copyDefaultsToEvent(conn, ev.id); // give it the default menu, all switched on
    if (added) changes.push(`gave "${ev.name}" the default menu (${added} items, all switched on)`); // remember it
  } // end of loop

  if (changes.length === 0) log('Database is already up to date. Nothing to change.'); // nothing to do
  else changes.forEach((c) => log(`Migration: ${c}`)); // say what changed
  return changes; // let tests check what happened
} // end of migrate

module.exports = { migrate, columnExists, columnType }; // share with the scripts and tests
