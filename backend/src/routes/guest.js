// routes/guest.js — what a guest can do: see their seat and the menu, place orders and follow them.

const express = require('express'); // the web framework
const pool = require('../db'); // MySQL
const { requireAuth, requireRole } = require('../auth'); // must be signed in, and must be a guest
const { getOrder, listOrders } = require('../orders'); // order loaders
const { validate, schemas } = require('../validate'); // input checks
const realtime = require('../realtime'); // to ping staff phones

const router = express.Router(); // a mini-app for /api/guest/...
router.use(requireAuth, requireRole('guest')); // every route below needs a valid guest token

// GET /api/guest/me  -> my seat and event
router.get('/me', async (req, res, next) => { // read the guest's own details
  try { // database errors go to the error handler
    const [rows] = await pool.query( // guest + event in one query
      `SELECT g.id, g.name, g.table_no, g.seat_no, g.invite_code, -- the guest's details
              e.id AS event_id, e.name AS event_name, e.venue, e.event_date -- and their event
       FROM guests g JOIN events e ON e.id = g.event_id WHERE g.id = ?`, // the id comes from the token, not from the user
      [req.user.id], // the value for "?"
    ); // end of query
    const g = rows[0]; // the guest
    if (!g) return res.status(404).json({ error: 'We could not find your invite any more.' }); // removed by admin
    return res.json({ // send the details
      id: g.id, name: g.name, table: g.table_no, seat: g.seat_no, inviteCode: g.invite_code, // seat info
      event: { id: g.event_id, name: g.event_name, venue: g.venue, date: g.event_date }, // event info
    }); // end of response
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /me

// GET /api/guest/menu  -> all items for my event, with available true/false
router.get('/menu', async (req, res, next) => { // the menu
  try { // database errors go to the error handler
    const [rows] = await pool.query( // only this guest's event
      'SELECT id, name, description, category, available FROM menu_items WHERE event_id = ? ORDER BY category, id', // v1.3: sections in order (Food, Protein, Small chops, Soft drinks, Alcoholic), then as added
      [req.user.eventId], // event id from the token
    ); // end of query
    return res.json(rows.map((r) => ({ ...r, available: !!r.available }))); // turn 1/0 into true/false
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /menu

// POST /api/guest/orders  { items: [{ menuItemId, qty }], note? }
router.post('/orders', validate(schemas.order), async (req, res, next) => { // place an order
  const { items, note } = req.valid; // already checked: 1-30 lines, qty 1-20
  const conn = await pool.getConnection(); // one connection so the whole order saves together
  try { // anything failing below is undone
    const ids = [...new Set(items.map((i) => i.menuItemId))]; // the different menu items asked for
    const [menu] = await conn.query( // look them up, only in this guest's event
      'SELECT id, name, available FROM menu_items WHERE id IN (?) AND event_id = ?', // safe placeholders
      [ids, req.user.eventId], // the values
    ); // end of query
    if (menu.length !== ids.length) { // some id was not found for this event
      return res.status(400).json({ error: "One of those items isn't on tonight's menu." }); // refuse
    } // end of missing-item check
    const off = menu.filter((m) => !m.available); // anything switched off by the admin
    if (off.length) { // at least one has run out
      return res.status(409).json({ // 409 = conflict with the current menu
        error: `Sorry, ${off.map((m) => m.name).join(', ')} just ran out. Please remove it and try again.`, // friendly
        unavailable: off.map((m) => m.id), // which ones, so the app can grey them out
      }); // end of response
    } // end of unavailable check
    await conn.beginTransaction(); // start "all or nothing" saving
    const [r] = await conn.query( // save the order itself
      'INSERT INTO orders (event_id, guest_id, note) VALUES (?, ?, ?)', // status starts as "received"
      [req.user.eventId, req.user.id, note], // values from the token + the note
    ); // end of insert
    for (const i of items) { // save each line
      await conn.query('INSERT INTO order_items (order_id, menu_item_id, qty) VALUES (?, ?, ?)', [r.insertId, i.menuItemId, i.qty]); // one line
    } // end of loop
    await conn.commit(); // everything saved: make it permanent
    const order = await getOrder(r.insertId); // load it back in the tidy shape
    realtime.orderCreated(order); // tell the staff phones straight away
    return res.status(201).json(order); // 201 = created
  } catch (e) { // something failed
    await conn.rollback().catch(() => {}); // undo any half-saved order
    return next(e); // pass the error on
  } finally { // always
    conn.release(); // give the connection back to the pool
  } // end of try/catch/finally
}); // end of POST /orders

// GET /api/guest/orders  -> my orders, newest first
router.get('/orders', async (req, res, next) => { // list my orders
  try { return res.json(await listOrders({ guestId: req.user.id })); } catch (e) { return next(e); } // only mine
}); // end of GET /orders

// GET /api/guest/orders/:id  -> one of my orders
router.get('/orders/:id', validate(schemas.idParam, 'params'), async (req, res, next) => { // one order
  try { // database errors go to the error handler
    const order = await getOrder(req.valid.id); // load it
    if (!order || order.guest.id !== req.user.id) { // missing, or belongs to someone else
      return res.status(404).json({ error: "We couldn't find that order." }); // same answer both ways (no peeking)
    } // end of check
    return res.json(order); // it's theirs: send it
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /orders/:id

// POST /api/guest/orders/:id/complaint  { message }  -> v1.3: "this wasn't right"
// Only for the guest's OWN order, only once it is resolved, and only one open complaint at a time.
// The staff member who resolved it sees it straight away and puts it right.
router.post('/orders/:id/complaint', validate(schemas.idParam, 'params'), async (req, res, next) => { // complain about an order
  const check = schemas.complaint.safeParse(req.body ?? {}); // check the body here (params were checked above)
  if (!check.success) return res.status(400).json({ error: check.error.issues[0].message }); // say what's missing
  try { // database errors go to the error handler
    const id = req.valid.id; // which order
    const [r] = await pool.query( // save it only if it's this guest's order, resolved, and has no open complaint
      `UPDATE orders SET complaint = ?, complaint_status = 'open', complaint_at = NOW(), -- the guest's words, now open
              complaint_fixed_by = NULL, complaint_fixed_at = NULL -- a new complaint after an earlier one was sorted starts fresh
       WHERE id = ? AND guest_id = ? AND status = 'resolved' AND (complaint_status IS NULL OR complaint_status <> 'open')`, // every rule in one go
      [check.data.message, id, req.user.id], // values (the guest id comes from the token)
    ); // end of update
    if (r.affectedRows === 0) { // one of the rules failed: find out which, without leaking other guests' orders
      const order = await getOrder(id); // look at it
      if (!order || order.guest.id !== req.user.id) return res.status(404).json({ error: "We couldn't find that order." }); // not theirs
      if (order.status !== 'resolved') return res.status(409).json({ error: "This order is still on its way. You can tell us once it's been marked resolved." }); // too early
      return res.status(409).json({ error: "We've already passed your complaint on. Someone will be with you shortly." }); // already open
    } // end of failed branch
    const order = await getOrder(id); // the new version
    realtime.orderUpdated(order); // staff phones see the complaint at once; the guest's other screens update
    return res.json(order); // send it
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /orders/:id/complaint

module.exports = router; // share the routes
