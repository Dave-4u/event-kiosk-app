// db-setup-clean.js — sets up a clean database for a REAL event:  npm run db:setup:clean
// It creates the tables with NO demo data, then adds ONE admin account that you choose.
// The admin comes from ADMIN_NAME, ADMIN_EMAIL and ADMIN_PASSWORD in .env, or you're asked in the terminal.
// Safety: if the database already has data, it stops, unless you add --force (which wipes everything).

const fs = require('fs'); // read the schema file
const path = require('path'); // build file paths that work on Windows and Linux
const readline = require('readline'); // ask questions in the terminal
const mysql = require('mysql2/promise'); // MySQL driver
const { z } = require('zod'); // checks the admin details are sensible
const config = require('../src/config'); // settings (DB_* values from .env)
const { hashPassword } = require('../src/auth'); // the same bcrypt hashing the server uses (cost 12+)

const TABLES = ['events', 'guests', 'menu_items', 'staff', 'orders', 'order_items']; // every table the app uses

function passwordProblem(pw) { // returns what's wrong with a password, or null if it's strong enough
  if (typeof pw !== 'string' || pw.length < 10) return 'The password must be at least 10 characters.'; // too short
  if (pw.length > 200) return 'The password is too long (200 characters max).'; // silly long
  if (!/[A-Za-z]/.test(pw)) return 'The password must contain at least one letter.'; // needs letters
  if (!/[0-9]/.test(pw)) return 'The password must contain at least one number.'; // needs numbers
  return null; // all good
} // end of passwordProblem

const adminSchema = z.object({ // rules for the admin's name and email
  name: z.string().trim().min(1, 'The admin needs a name.').max(120, 'That name is too long.'), // 1 to 120 characters
  email: z.string().trim().toLowerCase().email("That email doesn't look right.").max(160, 'That email is too long.'), // a real-looking email
}); // end of adminSchema

function ask(rl, question, hidden = false) { // asks one question; if hidden, typed letters aren't shown
  return new Promise((resolve) => { // finishes when the person presses Enter
    if (hidden) { // for passwords
      rl.stdoutMuted = true; // start hiding what's typed
      process.stdout.write(question); // show the question once
    } // end of hidden setup
    rl.question(hidden ? '' : question, (answer) => { // wait for the answer
      if (hidden) { rl.stdoutMuted = false; process.stdout.write('\n'); } // stop hiding, move to a new line
      resolve(answer); // hand back what they typed
    }); // end of question
  }); // end of Promise
} // end of ask

async function getAdmin(env = process.env, interactive = process.stdin.isTTY) { // gathers the admin details from .env or the terminal
  let name = env.ADMIN_NAME || ''; // from .env, if set
  let email = env.ADMIN_EMAIL || ''; // from .env, if set
  let password = env.ADMIN_PASSWORD || ''; // from .env, if set (never printed)
  if (!name || !email || !password) { // something is missing
    if (!interactive) { // no terminal to ask in (for example a script or a test)
      throw new Error('ADMIN_NAME, ADMIN_EMAIL and ADMIN_PASSWORD must be set in .env (no terminal to ask in).'); // explain and stop
    } // end of non-interactive branch
    const rl = readline.createInterface({ input: process.stdin, output: process.stdout, terminal: true }); // open the terminal
    rl._writeToOutput = function write(s) { if (!rl.stdoutMuted) rl.output.write(s); }; // hides typing while muted
    console.log('Let\'s create your admin account.'); // friendly intro
    if (!name) name = await ask(rl, 'Admin name: '); // ask for the name
    if (!email) email = await ask(rl, 'Admin email: '); // ask for the email
    if (!password) { // ask for the password twice, hidden
      password = await ask(rl, 'Admin password (10+ characters, letters and numbers): ', true); // first time
      const again = await ask(rl, 'Type the password again: ', true); // second time
      if (again !== password) { rl.close(); throw new Error('The two passwords did not match. Nothing was changed.'); } // typo guard
    } // end of password questions
    rl.close(); // done asking
  } // end of missing-values branch
  const checked = adminSchema.safeParse({ name, email }); // check name and email
  if (!checked.success) throw new Error(checked.error.issues[0].message + ' Nothing was changed.'); // explain the first problem
  const problem = passwordProblem(password); // check the password
  if (problem) throw new Error(problem + ' Nothing was changed.'); // weak: stop before touching the database
  return { ...checked.data, password }; // cleaned name/email plus the password (kept in memory only)
} // end of getAdmin

async function countRows(conn) { // counts rows in our tables, to see if the database is already in use
  const [existing] = await conn.query( // which of our tables exist right now
    'SELECT TABLE_NAME AS t FROM information_schema.TABLES WHERE TABLE_SCHEMA = ? AND TABLE_NAME IN (?)', // safe "?" placeholders
    [config.db.database, TABLES], // this database, our table names
  ); // end of query
  let total = 0; // running total
  for (const { t } of existing) { // each table that exists
    const [[{ n }]] = await conn.query(`SELECT COUNT(*) AS n FROM \`${t}\``); // count its rows (t comes from our own fixed list above)
    total += Number(n); // add it up
  } // end of loop
  return total; // 0 means empty or brand new
} // end of countRows

async function run(argv = process.argv.slice(2)) { // the main job
  const force = argv.includes('--force'); // did they say "yes, wipe it"?
  const admin = await getAdmin(); // get and check the admin first, so a bad password changes nothing
  const conn = await mysql.createConnection({ ...config.db, multipleStatements: true }); // our schema file has many statements
  try { // always close the connection at the end
    const rows = await countRows(conn); // is there data already?
    if (rows > 0 && !force) { // there is, and they didn't say --force
      throw new Error( // refuse with a clear message
        `Database "${config.db.database}" already has ${rows} rows of data. Nothing was changed.\n` + // what we found
        '  If you really want to DELETE EVERYTHING in it and start clean, run:  npm run db:setup:clean -- --force', // how to go ahead
      ); // end of error
    } // end of safety check
    if (rows > 0) { // --force with real data: say loudly what's about to happen
      console.warn(`WARNING: --force given. Deleting all ${rows} rows in "${config.db.database}" now.`); // the warning
      if (process.stdin.isTTY) { // a person is watching: give them a moment to change their mind
        console.warn('Press Ctrl+C within 5 seconds to cancel...'); // how to stop
        await new Promise((r) => setTimeout(r, 5000)); // wait 5 seconds
      } // end of countdown
    } // end of force warning
    const dir = path.join(__dirname, '..', '..', 'database'); // the /database folder
    await conn.query(fs.readFileSync(path.join(dir, 'schema.sql'), 'utf8')); // create the tables (no seed.sql = no demo data)
    const hash = await hashPassword(admin.password); // bcrypt hash (the password itself is never stored)
    await conn.query( // add the one admin
      "INSERT INTO staff (name, email, password_hash, role) VALUES (?, ?, ?, 'admin')", // safe "?" placeholders
      [admin.name, admin.email, hash], // the values
    ); // end of insert
    console.log(`Clean database "${config.db.database}" is ready. Admin account: ${admin.email}`); // done (the password is never printed)
  } finally { // whatever happened
    await conn.end(); // close the connection
  } // end of try
} // end of run

if (require.main === module) { // only when run as a command (not when a test loads this file)
  run().catch((e) => { console.error('Clean setup stopped:', e.message); process.exit(1); }); // show the problem and stop
} // end of command check

module.exports = { passwordProblem, getAdmin, run }; // let tests use the pieces
