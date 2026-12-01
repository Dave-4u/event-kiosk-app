// orders.js — helpers that load orders from MySQL in one tidy shape the app understands.

const pool = require('./db'); // the shared MySQL connection pool

// The base query: an order joined with its guest (for table/seat) and the staff member handling it
const BASE = ` -- (lines inside this text use SQL comments, which start with --)
  SELECT o.id, o.event_id, o.status, o.note, o.created_at, o.updated_at, o.handled_by, -- the order's own details
         g.id AS guest_id, g.name AS guest_name, g.table_no, g.seat_no, -- who ordered and where they sit
         s.name AS staff_name -- who is handling it
  FROM orders o -- start from the orders table
  JOIN guests g ON g.id = o.guest_id -- add the guest for each order
  LEFT JOIN staff s ON s.id = o.handled_by`; // LEFT JOIN because new orders have no staff yet

async function attachItems(rows) { // adds the list of items to each order row
  if (rows.length === 0) return []; // nothing to do for an empty list
  const ids = rows.map((r) => r.id); // all the order ids we need items for
  const [items] = await pool.query( // one query for all items (faster than one per order)
    `SELECT oi.order_id, oi.menu_item_id, oi.qty, m.name -- each item and its menu name
     FROM order_items oi JOIN menu_items m ON m.id = oi.menu_item_id -- items joined to the menu
     WHERE oi.order_id IN (?) ORDER BY oi.id`, // "?" is filled in safely by the driver (no SQL injection)
    [ids], // the values for the "?"
  ); // end of query
  return rows.map((r) => ({ // build the final shape for each order
    id: r.id, // order number
    eventId: r.event_id, // which event
    status: r.status, // received / being_handled / resolved
    note: r.note, // optional note from the guest
    createdAt: r.created_at, // when it was placed
    updatedAt: r.updated_at, // when it last changed
    handledBy: r.handled_by ? { id: r.handled_by, name: r.staff_name } : null, // who took it (only id + name, nothing private)
    guest: { id: r.guest_id, name: r.guest_name, table: r.table_no, seat: r.seat_no }, // where to deliver it
    items: items // the lines of this order
      .filter((i) => i.order_id === r.id) // keep only items that belong to this order
      .map((i) => ({ menuItemId: i.menu_item_id, name: i.name, qty: i.qty })), // tidy shape
  })); // end of map
} // end of attachItems

async function getOrder(id) { // loads one order by its id, or null
  const [rows] = await pool.query(`${BASE} WHERE o.id = ?`, [id]); // safe "?" placeholder
  const list = await attachItems(rows); // add its items
  return list[0] || null; // the order, or null if it doesn't exist
} // end of getOrder

async function listOrders(filters = {}) { // loads many orders; filters: { status, guestId, eventId }
  const where = []; // pieces of the WHERE clause (only fixed text, never user input)
  const params = []; // the user values, passed separately so they can't change the SQL
  if (filters.status) { where.push('o.status = ?'); params.push(filters.status); } // filter by status
  if (filters.guestId) { where.push('o.guest_id = ?'); params.push(filters.guestId); } // filter by guest
  if (filters.eventId) { where.push('o.event_id = ?'); params.push(filters.eventId); } // filter by event
  const sql = `${BASE} ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY o.id DESC LIMIT 200`; // newest first, max 200
  const [rows] = await pool.query(sql, params); // run it with the safe values
  return attachItems(rows); // add the items and return
} // end of listOrders

module.exports = { getOrder, listOrders }; // share the helpers
