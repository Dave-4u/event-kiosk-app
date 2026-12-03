// routes/staff.js — catering staff: see live orders, take one, mark it resolved. Admins can use these too.

const express = require('express'); // the web framework
const pool = require('../db'); // MySQL
const { requireAuth, requireRole } = require('../auth'); // must be signed in as staff or admin
const { getOrder, listOrders } = require('../orders'); // order loaders
const { validate, schemas } = require('../validate'); // input checks
const realtime = require('../realtime'); // to update guest phones live

const router = express.Router(); // a mini-app for /api/staff/...
router.use(requireAuth, requireRole('staff', 'admin')); // guests get 403 here

// GET /api/staff/orders?status=received
router.get('/orders', validate(schemas.statusQuery, 'query'), async (req, res, next) => { // list orders
  try { return res.json(await listOrders({ status: req.valid.status })); } catch (e) { return next(e); } // optional status filter
}); // end of GET /orders

// GET /api/staff/orders/:id
router.get('/orders/:id', validate(schemas.idParam, 'params'), async (req, res, next) => { // one order
  try { // database errors go to the error handler
    const order = await getOrder(req.valid.id); // load it
    if (!order) return res.status(404).json({ error: "We couldn't find that order." }); // no such order
    return res.json(order); // send it
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /orders/:id

async function move(req, res, next, from, to) { // moves an order forward only: received -> being_handled -> resolved
  try { // database errors go to the error handler
    const id = req.valid.id; // which order
    const order = await getOrder(id); // load it first
    if (!order) return res.status(404).json({ error: "We couldn't find that order." }); // no such order
    if (!from.includes(order.status)) { // it is already past this step
      const who = order.handledBy ? ` by ${order.handledBy.name}` : ''; // say who has it, if anyone
      return res.status(409).json({ // 409 = conflict
        error: order.status === 'resolved' ? 'This order is already resolved.' : `Someone got there first — it's already being handled${who}.`, // friendly
        order, // the latest version so the app can refresh
      }); // end of response
    } // end of status check
    let r; // the result of the update
    if (to === 'resolved') { // v1.3: remember WHO resolved it and when, so Activity can show it and complaints go to them
      const [[me]] = await pool.query('SELECT name FROM staff WHERE id = ?', [req.user.id]); // the resolver's name right now
      [r] = await pool.query( // change it, but only if nobody else changed it a moment ago
        `UPDATE orders SET status = ?, handled_by = COALESCE(handled_by, ?), -- keep the first handler
                resolved_by = ?, resolved_by_name = ?, resolved_at = NOW() -- v1.3: who resolved it and when
         WHERE id = ? AND status IN (?)`, // safe "?" placeholders
        [to, req.user.id, req.user.id, me ? me.name : null, id, from], // values
      ); // end of update
    } else { // "take": same as before
      [r] = await pool.query( // change it, but only if nobody else changed it a moment ago
        'UPDATE orders SET status = ?, handled_by = COALESCE(handled_by, ?) WHERE id = ? AND status IN (?)', // keep the first handler
        [to, req.user.id, id, from], // values
      ); // end of update
    } // end of if
    if (r.affectedRows === 0) return res.status(409).json({ error: 'This order just changed. Pull to refresh.' }); // lost a race
    const updated = await getOrder(id); // load the new version
    realtime.orderUpdated(updated); // guest's status screen and other staff update live
    return res.json(updated); // send it
  } catch (e) { return next(e); } // pass crashes on
} // end of move

// POST /api/staff/orders/:id/take  -> "I'm on it"
router.post('/orders/:id/take', validate(schemas.idParam, 'params'), (req, res, next) => move(req, res, next, ['received'], 'being_handled')); // take

// POST /api/staff/orders/:id/resolve  -> "Delivered" (allowed straight from "received" too)
router.post('/orders/:id/resolve', validate(schemas.idParam, 'params'), (req, res, next) => move(req, res, next, ['received', 'being_handled'], 'resolved')); // resolve

// GET /api/staff/complaints  -> v1.3: resolved orders whose guest says something wasn't right (still open)
router.get('/complaints', async (req, res, next) => { // the list behind the red "complaint" cards
  try { return res.json(await listOrders({ complaint: 'open' })); } catch (e) { return next(e); } // newest first
}); // end of GET /complaints

// POST /api/staff/orders/:id/rectify  -> v1.3: "I've sorted the complaint"
// The staff member who resolved the order is the one asked to put it right. An admin can always step in, and
// anyone on staff can if the resolver is unknown (resolved before v1.3) or their account is gone or suspended.
router.post('/orders/:id/rectify', validate(schemas.idParam, 'params'), async (req, res, next) => { // sort a complaint
  try { // database errors go to the error handler
    const id = req.valid.id; // which order
    const [rows] = await pool.query( // the order and whether its resolver can still sign in
      `SELECT o.complaint_status, o.resolved_by, s.status AS resolver_status, s.name AS resolver_name -- complaint state + resolver
       FROM orders o LEFT JOIN staff s ON s.id = o.resolved_by WHERE o.id = ?`, // safe "?" placeholder
      [id], // the value
    ); // end of query
    const o = rows[0]; // the order, if any
    if (!o) return res.status(404).json({ error: "We couldn't find that order." }); // no such order
    if (o.complaint_status !== 'open') return res.status(409).json({ error: 'There is no open complaint on this order.' }); // nothing to sort
    const resolverActive = o.resolved_by && o.resolver_status === 'approved'; // can the resolver still do it themselves?
    const allowed = req.user.role === 'admin' || !resolverActive || o.resolved_by === req.user.id; // admin, anyone if resolver gone, or the resolver
    if (!allowed) return res.status(403).json({ error: `${o.resolver_name} resolved this order, so they'll sort the complaint.` }); // someone else's
    const [r] = await pool.query( // mark it sorted, only if it's still open (two phones tapping at once)
      "UPDATE orders SET complaint_status = 'fixed', complaint_fixed_by = ?, complaint_fixed_at = NOW() WHERE id = ? AND complaint_status = 'open'", // safe "?" placeholders
      [req.user.id, id], // values
    ); // end of update
    if (r.affectedRows === 0) return res.status(409).json({ error: 'Someone just sorted this one. Pull to refresh.' }); // lost a race
    const updated = await getOrder(id); // the new version
    realtime.orderUpdated(updated); // the guest sees "sorted" and every staff list updates
    return res.json(updated); // send it
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /orders/:id/rectify

module.exports = router; // share the routes
