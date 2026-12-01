// routes/admin.js — admin only: dashboard numbers, events, guests & invite codes, menu, orders and staff.

const express = require('express'); // the web framework
const pool = require('../db'); // MySQL
const { requireAuth, requireRole, hashPassword } = require('../auth'); // sign-in check, admin check, password hashing
const { listOrders } = require('../orders'); // order loader
const { uniqueCode } = require('../codes'); // random invite codes
const { validate, schemas } = require('../validate'); // input checks
const realtime = require('../realtime'); // live menu updates

const router = express.Router(); // a mini-app for /api/admin/...
router.use(requireAuth, requireRole('admin')); // guests and staff get 403 here

const safeStaff = (s) => ({ id: s.id, name: s.name, email: s.email, role: s.role }); // the ONLY staff fields we ever send out

// ---------- Dashboard ----------
router.get('/stats', async (req, res, next) => { // GET /api/admin/stats
  try { // database errors go to the error handler
    const [[g]] = await pool.query('SELECT COUNT(*) AS n FROM guests'); // how many guests
    const [[t]] = await pool.query('SELECT COUNT(*) AS n FROM orders WHERE DATE(created_at) = CURDATE()'); // orders placed today
    const [[p]] = await pool.query("SELECT COUNT(*) AS n FROM orders WHERE status <> 'resolved'"); // still waiting
    const [[r]] = await pool.query("SELECT COUNT(*) AS n FROM orders WHERE status = 'resolved'"); // finished
    const latest = (await listOrders()).slice(0, 5); // the 5 newest orders for "Latest activity"
    return res.json({ guests: g.n, ordersToday: t.n, pending: p.n, resolved: r.n, latest }); // send the numbers
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /stats

// ---------- Events ----------
router.get('/events', async (req, res, next) => { // GET /api/admin/events
  try { // database errors go to the error handler
    const [rows] = await pool.query( // every event with its number of guests
      `SELECT e.id, e.name, e.venue, e.event_date AS date, -- the event's details
              (SELECT COUNT(*) FROM guests g WHERE g.event_id = e.id) AS guestCount -- how many guests it has
       FROM events e ORDER BY e.event_date`, // soonest first
    ); // end of query
    return res.json(rows); // send the list
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /events

router.post('/events', validate(schemas.event), async (req, res, next) => { // POST /api/admin/events
  try { // database errors go to the error handler
    const { name, venue, date } = req.valid; // checked values
    const [r] = await pool.query('INSERT INTO events (name, venue, event_date) VALUES (?, ?, ?)', [name, venue, date]); // save it
    return res.status(201).json({ id: r.insertId, name, venue, date, guestCount: 0 }); // send the new event
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /events

// ---------- Guests & invite codes ----------
router.get('/guests', validate(schemas.statusQuery, 'query'), async (req, res, next) => { // GET /api/admin/guests?eventId=1
  try { // database errors go to the error handler
    const params = []; // values for the "?"
    let where = ''; // optional filter (fixed text only)
    if (req.valid.eventId) { where = 'WHERE g.event_id = ?'; params.push(req.valid.eventId); } // only one event
    const [rows] = await pool.query( // guests with their seat and code
      `SELECT g.id, g.name, g.table_no AS \`table\`, g.seat_no AS seat, g.invite_code AS inviteCode, -- guest details with friendly names
              g.event_id AS eventId, e.name AS eventName -- and which event they belong to
       FROM guests g JOIN events e ON e.id = g.event_id ${where} ORDER BY g.table_no, g.seat_no`, // by table then seat
      params, // the values
    ); // end of query
    return res.json(rows); // send the list
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /guests

router.post('/guests', validate(schemas.guest), async (req, res, next) => { // POST /api/admin/guests
  try { // database errors go to the error handler
    const { name, eventId, table, seat } = req.valid; // checked values
    const code = await uniqueCode(pool); // a fresh random invite code
    try { // the insert can clash with an existing seat
      const [r] = await pool.query( // save the guest
        'INSERT INTO guests (event_id, name, table_no, seat_no, invite_code) VALUES (?, ?, ?, ?, ?)', // safe placeholders
        [eventId, name, table, seat, code], // the values
      ); // end of insert
      return res.status(201).json({ id: r.insertId, name, table, seat, inviteCode: code, eventId }); // send the new guest + code
    } catch (e) { // known database problems get friendly messages
      if (e.code === 'ER_DUP_ENTRY') return res.status(409).json({ error: `Table ${table}, seat ${seat} is already taken.` }); // seat used
      if (e.code === 'ER_NO_REFERENCED_ROW_2') return res.status(400).json({ error: "That event doesn't exist." }); // bad event id
      throw e; // anything else: let the error handler deal with it
    } // end of inner try/catch
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /guests

router.post('/guests/:id/code', validate(schemas.idParam, 'params'), async (req, res, next) => { // POST /api/admin/guests/5/code
  try { // database errors go to the error handler
    const id = req.valid.id; // which guest
    const [rows] = await pool.query('SELECT id FROM guests WHERE id = ?', [id]); // do they exist?
    if (!rows[0]) return res.status(404).json({ error: "We couldn't find that guest." }); // no
    const code = await uniqueCode(pool); // brand new random code
    await pool.query('UPDATE guests SET invite_code = ? WHERE id = ?', [code, id]); // the old code stops working
    return res.json({ id, inviteCode: code }); // send the new code
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /guests/:id/code

// ---------- Menu ----------
router.get('/menu', validate(schemas.statusQuery, 'query'), async (req, res, next) => { // GET /api/admin/menu?eventId=1
  try { // database errors go to the error handler
    const params = []; // values for the "?"
    let where = ''; // optional filter (fixed text only)
    if (req.valid.eventId) { where = 'WHERE event_id = ?'; params.push(req.valid.eventId); } // only one event
    const [rows] = await pool.query( // the menu items
      `SELECT id, event_id AS eventId, name, description, category, available FROM menu_items ${where} ORDER BY event_id, category, id`, // tidy order
      params, // the values
    ); // end of query
    return res.json(rows.map((r) => ({ ...r, available: !!r.available }))); // 1/0 -> true/false
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /menu

router.post('/menu', validate(schemas.menuItem), async (req, res, next) => { // POST /api/admin/menu
  try { // database errors go to the error handler
    const { name, description, category, eventId } = req.valid; // checked values
    const [r] = await pool.query( // save it, switched on
      'INSERT INTO menu_items (event_id, name, description, category, available) VALUES (?, ?, ?, ?, 1)', // safe placeholders
      [eventId, name, description, category], // the values
    ); // end of insert
    const item = { id: r.insertId, eventId, name, description, category, available: true }; // the new item
    realtime.menuChanged(item); // guests' menus update live
    return res.status(201).json(item); // send it
  } catch (e) { // known database problem
    if (e.code === 'ER_NO_REFERENCED_ROW_2') return res.status(400).json({ error: "That event doesn't exist." }); // bad event id
    return next(e); // anything else
  } // end of try/catch
}); // end of POST /menu

router.patch('/menu/:id', validate(schemas.idParam, 'params'), async (req, res, next) => { // PATCH /api/admin/menu/5 { available }
  const check = schemas.availability.safeParse(req.body ?? {}); // check the body here (params were checked above)
  if (!check.success) return res.status(400).json({ error: check.error.issues[0].message }); // must be true/false
  try { // database errors go to the error handler
    const id = req.valid.id; // which item
    const [r] = await pool.query('UPDATE menu_items SET available = ? WHERE id = ?', [check.data.available ? 1 : 0, id]); // switch it
    if (r.affectedRows === 0) return res.status(404).json({ error: "We couldn't find that item." }); // no such item
    const [[row]] = await pool.query( // read it back
      'SELECT id, event_id AS eventId, name, description, category, available FROM menu_items WHERE id = ?', // safe placeholder
      [id], // the value
    ); // end of query
    const item = { ...row, available: !!row.available }; // 1/0 -> true/false
    realtime.menuChanged(item); // guests' menus grey it out live
    return res.json(item); // send it
  } catch (e) { return next(e); } // pass crashes on
}); // end of PATCH /menu/:id

// ---------- Orders ----------
router.get('/orders', validate(schemas.statusQuery, 'query'), async (req, res, next) => { // GET /api/admin/orders?status=resolved
  try { return res.json(await listOrders({ status: req.valid.status, eventId: req.valid.eventId })); } catch (e) { return next(e); } // filtered list
}); // end of GET /orders

// ---------- Staff ----------
router.get('/staff', async (req, res, next) => { // GET /api/admin/staff
  try { // database errors go to the error handler
    const [rows] = await pool.query('SELECT id, name, email, role FROM staff ORDER BY role, name'); // password_hash is NOT selected
    return res.json(rows.map(safeStaff)); // and safeStaff() keeps only safe fields, to be doubly sure
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /staff

router.post('/staff', validate(schemas.staff), async (req, res, next) => { // POST /api/admin/staff
  try { // database errors go to the error handler
    const { name, email, password, role } = req.valid; // checked values
    const hash = await hashPassword(password); // turn the password into a bcrypt hash; the real password is never stored
    try { // the email might already be used
      const [r] = await pool.query('INSERT INTO staff (name, email, password_hash, role) VALUES (?, ?, ?, ?)', [name, email, hash, role]); // save
      return res.status(201).json(safeStaff({ id: r.insertId, name, email, role })); // send back WITHOUT password or hash
    } catch (e) { // known database problem
      if (e.code === 'ER_DUP_ENTRY') return res.status(409).json({ error: 'Someone already uses that email.' }); // email taken
      throw e; // anything else
    } // end of inner try/catch
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /staff

module.exports = router; // share the routes
