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
    const [r] = await pool.query( // change it, but only if nobody else changed it a moment ago
      'UPDATE orders SET status = ?, handled_by = COALESCE(handled_by, ?) WHERE id = ? AND status IN (?)', // keep the first handler
      [to, req.user.id, id, from], // values
    ); // end of update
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

module.exports = router; // share the routes
