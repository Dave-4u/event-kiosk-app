// orders.js — helpers that load orders from MySQL in one tidy shape the app understands.

const pool = require('./db'); // the shared MySQL connection pool

// The base query: an order joined with its guest (for table/seat) and the staff member handling it
const BASE = ` -- (lines inside this text use SQL comments, which start with --)
  SELECT o.id, o.event_id, o.status, o.note, o.created_at, o.updated_at, o.handled_by, -- the order's own details
         o.resolved_by, o.resolved_by_name, o.resolved_at, -- v1.3: who marked it resolved, and when
         o.complaint, o.complaint_status, o.complaint_at, o.complaint_fixed_by, o.complaint_fixed_at, -- v1.3: the guest's complaint, if any
         g.id AS guest_id, g.name AS guest_name, g.table_no, g.seat_no, -- who ordered and where they sit
         s.name AS staff_name, -- who is handling it
         rs.name AS resolver_now, fx.name AS fixer_name -- v1.3: the resolver's current name, and who sorted the complaint
  FROM orders o -- start from the orders table
  JOIN guests g ON g.id = o.guest_id -- add the guest for each order
  LEFT JOIN staff s ON s.id = o.handled_by -- LEFT JOIN because new orders have no staff yet
  LEFT JOIN staff rs ON rs.id = o.resolved_by -- v1.3: the resolver (empty for orders resolved before v1.3)
  LEFT JOIN staff fx ON fx.id = o.complaint_fixed_by`; // v1.3: whoever sorted the complaint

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
    // v1.3: who resolved it. id is null if their account was deleted later (the saved name still shows). null for orders resolved before v1.3.
    resolvedBy: (r.resolved_by || r.resolved_by_name) ? { id: r.resolved_by || null, name: r.resolver_now || r.resolved_by_name || 'Unknown' } : null, // id + name only
    resolvedAt: r.resolved_at || null, // v1.3: when it was marked resolved
    complaint: r.complaint_status ? { // v1.3: the guest's complaint, if they made one
      message: r.complaint || '', // what they said
      status: r.complaint_status, // open or fixed
      at: r.complaint_at || null, // when they said it
      fixedBy: r.complaint_fixed_by ? { id: r.complaint_fixed_by, name: r.fixer_name } : null, // who sorted it
      fixedAt: r.complaint_fixed_at || null, // when
    } : null, // no complaint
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

async function listOrders(filters = {}) { // loads many orders; filters: { status, guestId, eventId, complaint, recent }
  const where = []; // pieces of the WHERE clause (only fixed text, never user input)
  const params = []; // the user values, passed separately so they can't change the SQL
  if (filters.status) { where.push('o.status = ?'); params.push(filters.status); } // filter by status
  if (filters.guestId) { where.push('o.guest_id = ?'); params.push(filters.guestId); } // filter by guest
  if (filters.eventId) { where.push('o.event_id = ?'); params.push(filters.eventId); } // filter by event
  if (filters.complaint) { where.push('o.complaint_status = ?'); params.push(filters.complaint); } // v1.3: only open (or fixed) complaints
  const order = filters.recent ? 'o.updated_at DESC, o.id DESC' : 'o.id DESC'; // v1.3: Activity wants "most recently changed first"; lists want newest order first
  const sql = `${BASE} ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY ${order} LIMIT 200`; // max 200 (order is one of our two fixed texts)
  const [rows] = await pool.query(sql, params); // run it with the safe values
  return attachItems(rows); // add the items and return
} // end of listOrders

module.exports = { getOrder, listOrders }; // share the helpers
