// db-add-nigerian.js — adds a big Nigerian menu and some sample upcoming events:  npm run db:add:nigerian
// Safe on your REAL database: it only ADDS. It never deletes or changes anything that is already there.
// Running it again is harmless: events and dishes that already exist (same name) are skipped.
// It adds NO guests, invite codes or staff. You add those yourself in the admin app.
// By default the menu goes on the sample events it creates. Add --also-my-events to put it on your own events too.

const { connectAndCreateDb } = require('./db-connect'); // connects using the DB_* values from .env
const config = require('../src/config'); // settings (DB_* values from .env)
const { FOOD, DRINKS, EVENTS } = require('./data/nigerian-menu'); // the dishes, drinks and events
const { categoryFor } = require('../src/menu-sections'); // v1.3: puts each drink in Soft drinks or Alcoholic drinks

const key = (name) => String(name).trim().toLowerCase(); // "Egusi Soup " and "egusi soup" count as the same name

async function addNigerian(conn, { alsoMyEvents = false, quiet = false } = {}) { // the main job; returns counts so tests can check
  const log = (msg) => { if (!quiet) console.log(msg); }; // print unless told to stay quiet
  const menu = [ // the full menu in the order guests will see it
    ...FOOD.map(([name, description, section]) => ({ name, description, category: section || 'food' })), // food first (v1.3: Food, Protein or Small chops, from the list)
    ...DRINKS.map(([name, description]) => ({ name, description, category: categoryFor(name, description, 'drink') })), // then drinks (v1.3: Soft drinks or Alcoholic)
  ]; // end of menu
  const result = { eventsAdded: [], eventsSkipped: [], itemsAdded: 0, itemsSkipped: 0, perEvent: [] }; // what happened

  await conn.beginTransaction(); // all or nothing: if anything fails, nothing is half-added
  try { // undo everything on any error
    const [existing] = await conn.query('SELECT id, name FROM events'); // the events already in the database
    const byName = new Map(existing.map((e) => [key(e.name), e])); // look them up by name
    const targets = []; // the events that should get the menu
    for (const [name, venue, date] of EVENTS) { // each sample event
      const found = byName.get(key(name)); // is it already there?
      if (found) { // yes: leave it exactly as it is
        result.eventsSkipped.push(name); // remember it
        targets.push(found); // but still make sure its menu is complete
        continue; // next event
      } // end of found
      const [r] = await conn.query('INSERT INTO events (name, venue, event_date) VALUES (?, ?, ?)', [name, venue, date]); // add it (safe "?" placeholders)
      const ev = { id: r.insertId, name }; // the new event
      byName.set(key(name), ev); // remember it
      targets.push(ev); // give it the menu
      result.eventsAdded.push(`${name} (${date}, ${venue})`); // remember it for the summary
    } // end of events loop
    if (alsoMyEvents) { // the person asked to add the menu to their own events too
      for (const e of existing) if (!targets.some((t) => t.id === e.id)) targets.push(e); // every other event already there
    } // end of alsoMyEvents

    for (const ev of targets) { // each event that gets the menu
      const [rows] = await conn.query('SELECT name FROM menu_items WHERE event_id = ?', [ev.id]); // what it already has
      const have = new Set(rows.map((r) => key(r.name))); // its dish names
      let added = 0; // new items for this event
      for (const item of menu) { // every dish and drink
        if (have.has(key(item.name))) { result.itemsSkipped += 1; continue; } // already on this menu: skip, don't touch
        await conn.query( // add it, switched on, exactly like the admin app does
          'INSERT INTO menu_items (event_id, name, description, category, available) VALUES (?, ?, ?, ?, 1)', // safe "?" placeholders
          [ev.id, item.name, item.description, item.category], // the values
        ); // end of insert
        have.add(key(item.name)); // so a repeated name in the list can't be added twice
        added += 1; // count it
      } // end of items loop
      result.itemsAdded += added; // running total
      result.perEvent.push({ name: ev.name, added }); // for the summary
    } // end of targets loop
    await conn.commit(); // save everything
  } catch (e) { // something went wrong
    await conn.rollback(); // undo everything from this run
    throw e; // pass the problem on
  } // end of try

  log(`Menu list: ${FOOD.length} food items and ${DRINKS.length} drinks.`); // what's in the list
  log(`Events added: ${result.eventsAdded.length}`); // how many new events
  result.eventsAdded.forEach((e) => log(`  + ${e}`)); // each new event
  if (result.eventsSkipped.length) log(`Events already there (left as they were): ${result.eventsSkipped.join(', ')}`); // skipped ones
  result.perEvent.forEach((p) => log(`  ${p.name}: ${p.added} new menu items`)); // per event
  log(`Menu items added: ${result.itemsAdded}. Already there and skipped: ${result.itemsSkipped}.`); // totals
  log('No guests, invite codes or staff were added. Nothing was deleted or changed.'); // reassurance
  return result; // for tests
} // end of addNigerian

async function run(argv = process.argv.slice(2)) { // when run as a command
  const conn = await connectAndCreateDb(config.db); // connect to the database named in .env
  try { // always close the connection
    const [[t]] = await conn.query("SELECT COUNT(*) AS n FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('events','menu_items')"); // are the tables there?
    if (Number(t.n) < 2) throw new Error('The tables are missing. Run "npm run db:setup:clean" first.'); // explain and stop
    await addNigerian(conn, { alsoMyEvents: argv.includes('--also-my-events') }); // do the work
  } finally { // whatever happened
    await conn.end(); // close the connection
  } // end of try
} // end of run

if (require.main === module) { // only when run as a command (not when a test loads this file)
  run().catch((e) => { console.error('Adding the Nigerian menu stopped (nothing was saved):', e.message); process.exit(1); }); // show the problem
} // end of command check

module.exports = { addNigerian }; // let tests use it
