// default-menu.js — v1.3: the default menu every new event starts with.
// The list lives in the menu_defaults table. It starts as the Nigerian menu that is on the sample events
// (66 dishes, 56 drinks); the admin can add more to it from the app. New events get a copy with everything
// switched ON, and the admin switches off whatever the kitchen doesn't actually have that day.

const { FOOD, DRINKS } = require('../scripts/data/nigerian-menu'); // the Nigerian dishes and drinks
const { categoryFor } = require('./menu-sections'); // puts each one in the right section

function startingList() { // the Nigerian menu as { name, description, category } rows, in the order guests see them inside each section
  return [ // food first, then drinks (inside a section the app keeps this order)
    ...FOOD.map(([name, description, section]) => ({ name, description, category: section || 'food' })), // dishes: the list's own section, otherwise Food
    ...DRINKS.map(([name, description]) => ({ name, description, category: categoryFor(name, description, 'drink') })), // drinks: soft or alcoholic
  ]; // end of list
} // end of startingList

async function ensureDefaults(conn) { // fills menu_defaults the first time; returns how many rows it added (0 if it already had some)
  const [[row]] = await conn.query('SELECT COUNT(*) AS n FROM menu_defaults'); // anything there yet?
  if (Number(row.n) > 0) return 0; // yes: leave the admin's list exactly as it is
  const rows = startingList(); // the Nigerian menu
  for (const r of rows) { // one insert per item keeps it simple and the order stable
    await conn.query('INSERT IGNORE INTO menu_defaults (name, description, category) VALUES (?, ?, ?)', [r.name, r.description, r.category]); // safe "?" placeholders; IGNORE skips a repeated name
  } // end of loop
  return rows.length; // how many we put in
} // end of ensureDefaults

async function copyDefaultsToEvent(conn, eventId) { // gives one event every default item it doesn't already have; returns how many were added
  const [r] = await conn.query( // one statement copies the whole list, skipping names the event already has
    `INSERT INTO menu_items (event_id, name, description, category, available) -- new rows on this event's menu
     SELECT ?, d.name, d.description, d.category, 1 FROM menu_defaults d -- every default item, switched on
     WHERE NOT EXISTS (SELECT 1 FROM menu_items m WHERE m.event_id = ? AND LOWER(m.name) = LOWER(d.name)) -- but not ones already on this menu
     ORDER BY d.id`, // keep the list's order, so the menu reads the same on every event
    [eventId, eventId], // the event, used twice
  ); // end of query
  return r.affectedRows; // how many items were added
} // end of copyDefaultsToEvent

module.exports = { startingList, ensureDefaults, copyDefaultsToEvent }; // share with migrate and the admin routes
