// routes/admin.js — admin only: dashboard numbers, events, guests & invite codes, menu, orders and staff.

const express = require('express'); // the web framework
const pool = require('../db'); // MySQL
const { requireAuth, requireRole, hashPassword } = require('../auth'); // sign-in check, admin check, password hashing
const { listOrders } = require('../orders'); // order loader
const { uniqueCode } = require('../codes'); // random invite codes
const { validate, schemas } = require('../validate'); // input checks
const realtime = require('../realtime'); // live menu and sign-up updates
const { copyDefaultsToEvent } = require('../default-menu'); // v1.3: every new event starts with the default menu

const router = express.Router(); // a mini-app for /api/admin/...
router.use(requireAuth, requireRole('admin')); // guests and staff get 403 here

const safeStaff = (s) => ({ // the ONLY staff fields we ever send out (never the password hash)
  id: s.id, name: s.name, email: s.email, role: s.role, // who they are
  status: s.status || 'approved', // pending / approved / rejected
  isOwner: s.is_owner === 1 || s.is_owner === true, // true only for the main admin
  createdAt: s.created_at || undefined, // when they signed up (if we read it)
}); // end of safeStaff

async function requireOwner(req, res, next) { // middleware: only the main admin (owner) may continue
  try { // database errors go to the error handler
    const [rows] = await pool.query( // check the database, not just the token, so a changed role takes effect at once
      "SELECT id FROM staff WHERE id = ? AND role = 'admin' AND status = 'approved' AND is_owner = 1", // all four must be true
      [req.user.id], // the signed-in admin
    ); // end of query
    if (!rows[0]) return res.status(403).json({ error: 'Only the main admin can approve or reject accounts.' }); // other admins stop here
    return next(); // it's the owner: carry on
  } catch (e) { return next(e); } // pass crashes on
} // end of requireOwner

// ---------- Dashboard ----------
router.get('/stats', async (req, res, next) => { // GET /api/admin/stats
  try { // database errors go to the error handler
    const [[g]] = await pool.query('SELECT COUNT(*) AS n FROM guests'); // how many guests
    const [[t]] = await pool.query('SELECT COUNT(*) AS n FROM orders WHERE DATE(created_at) = CURDATE()'); // orders placed today
    const [[p]] = await pool.query("SELECT COUNT(*) AS n FROM orders WHERE status <> 'resolved'"); // still waiting
    const [[r]] = await pool.query("SELECT COUNT(*) AS n FROM orders WHERE status = 'resolved'"); // finished
    const [[c]] = await pool.query("SELECT COUNT(*) AS n FROM orders WHERE complaint_status = 'open'"); // v1.3: complaints still waiting
    const latest = (await listOrders({ recent: true })).slice(0, 5); // v1.3: the 5 most recently CHANGED orders, so a fresh "resolved" shows up too
    return res.json({ guests: g.n, ordersToday: t.n, pending: p.n, resolved: r.n, openComplaints: c.n, latest }); // send the numbers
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
  const conn = await pool.getConnection(); // v1.3: one connection, so the event and its menu save together
  try { // anything failing below is undone
    const { name, venue, date } = req.valid; // checked values
    await conn.beginTransaction(); // all or nothing
    const [r] = await conn.query('INSERT INTO events (name, venue, event_date) VALUES (?, ?, ?)', [name, venue, date]); // save it
    const menuCount = await copyDefaultsToEvent(conn, r.insertId); // v1.3: give it the default menu, everything switched on
    await conn.commit(); // keep both
    return res.status(201).json({ id: r.insertId, name, venue, date, guestCount: 0, menuCount }); // send the new event (and how many dishes it got)
  } catch (e) { // something failed
    await conn.rollback().catch(() => {}); // undo a half-saved event
    return next(e); // pass crashes on
  } finally { conn.release(); } // give the connection back
}); // end of POST /events

// v1.3: DELETE /api/admin/events/5 -> removes the event AND everything that belongs to it, straight away in the database:
// its order lines, orders, guests (their invite codes stop working) and its menu. We delete them in that order ourselves,
// inside one transaction, instead of trusting cascades, because a menu item that was ordered can't be deleted before its order lines.
router.delete('/events/:id', validate(schemas.idParam, 'params'), async (req, res, next) => { // delete an event
  const conn = await pool.getConnection(); // one connection for the whole job
  try { // anything failing below is undone
    const id = req.valid.id; // which event
    await conn.beginTransaction(); // all or nothing
    const [[ev]] = await conn.query('SELECT id, name FROM events WHERE id = ? FOR UPDATE', [id]); // lock it while we work
    if (!ev) { await conn.rollback(); return res.status(404).json({ error: "We couldn't find that event." }); } // no such event
    const [guests] = await conn.query('SELECT id FROM guests WHERE event_id = ?', [id]); // its guests (to sign their phones out)
    const [orders] = await conn.query('SELECT id, guest_id FROM orders WHERE event_id = ?', [id]); // its orders (to clear staff lists)
    await conn.query('DELETE oi FROM order_items oi JOIN orders o ON o.id = oi.order_id WHERE o.event_id = ?', [id]); // 1. order lines
    await conn.query('DELETE FROM orders WHERE event_id = ?', [id]); // 2. orders
    await conn.query('DELETE FROM guests WHERE event_id = ?', [id]); // 3. guests
    const [menu] = await conn.query('DELETE FROM menu_items WHERE event_id = ?', [id]); // 4. its menu
    await conn.query('DELETE FROM events WHERE id = ?', [id]); // 5. the event itself
    await conn.commit(); // make it permanent
    realtime.ordersRemoved(orders.map((o) => o.id), orders.map((o) => o.guest_id)); // staff lists drop those orders
    for (const g of guests) realtime.endSession('guest', g.id, 'This event has been removed.'); // guests' phones go back to the first screen
    return res.json({ deleted: { event: ev.name, guests: guests.length, orders: orders.length, menuItems: menu.affectedRows } }); // say what went
  } catch (e) { // something failed
    await conn.rollback().catch(() => {}); // undo everything
    return next(e); // pass crashes on
  } finally { conn.release(); } // give the connection back
}); // end of DELETE /events/:id

// v1.3: POST /api/admin/events/5/default-menu -> adds any default dishes this event is missing (all switched on).
// For events made before v1.3 that have no food. Running it twice adds nothing the second time.
router.post('/events/:id/default-menu', validate(schemas.idParam, 'params'), async (req, res, next) => { // fill a menu
  try { // database errors go to the error handler
    const id = req.valid.id; // which event
    const [[ev]] = await pool.query('SELECT id FROM events WHERE id = ?', [id]); // does it exist?
    if (!ev) return res.status(404).json({ error: "We couldn't find that event." }); // no
    const added = await copyDefaultsToEvent(pool, id); // copy what's missing
    return res.json({ added }); // how many were added
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /events/:id/default-menu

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
    realtime.endSession('guest', id, 'Your invite code was changed. Please use the new one.'); // v1.3: a phone still signed in with the old code is signed out
    return res.json({ id, inviteCode: code }); // send the new code
  } catch (e) { return next(e); } // pass crashes on
}); // end of POST /guests/:id/code

// v1.3: DELETE /api/admin/guests/5 -> removes the guest and their orders (and order lines) from the database at once.
// Their invite code stops working and a phone that is signed in as them goes back to the first screen.
router.delete('/guests/:id', validate(schemas.idParam, 'params'), async (req, res, next) => { // delete a guest
  const conn = await pool.getConnection(); // one connection for the whole job
  try { // anything failing below is undone
    const id = req.valid.id; // which guest
    await conn.beginTransaction(); // all or nothing
    const [[g]] = await conn.query('SELECT id, name FROM guests WHERE id = ? FOR UPDATE', [id]); // lock it while we work
    if (!g) { await conn.rollback(); return res.status(404).json({ error: "We couldn't find that guest." }); } // no such guest
    const [orders] = await conn.query('SELECT id FROM orders WHERE guest_id = ?', [id]); // their orders
    await conn.query('DELETE oi FROM order_items oi JOIN orders o ON o.id = oi.order_id WHERE o.guest_id = ?', [id]); // 1. order lines
    await conn.query('DELETE FROM orders WHERE guest_id = ?', [id]); // 2. orders
    await conn.query('DELETE FROM guests WHERE id = ?', [id]); // 3. the guest
    await conn.commit(); // make it permanent
    realtime.ordersRemoved(orders.map((o) => o.id)); // staff lists drop those orders
    realtime.endSession('guest', id, 'Your invite has been removed by the host.'); // their phone goes back to the first screen
    return res.json({ deleted: { guest: g.name, orders: orders.length } }); // say what went
  } catch (e) { // something failed
    await conn.rollback().catch(() => {}); // undo everything
    return next(e); // pass crashes on
  } finally { conn.release(); } // give the connection back
}); // end of DELETE /guests/:id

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
    const { name, description, category, eventId, addToDefaults } = req.valid; // checked values
    const [r] = await pool.query( // save it, switched on
      'INSERT INTO menu_items (event_id, name, description, category, available) VALUES (?, ?, ?, ?, 1)', // safe placeholders
      [eventId, name, description, category], // the values
    ); // end of insert
    if (addToDefaults) { // v1.3: the admin also wants it on every future event's menu
      await pool.query('INSERT IGNORE INTO menu_defaults (name, description, category) VALUES (?, ?, ?)', [name, description, category]); // IGNORE: already there by name = leave it
    } // end of defaults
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

// v1.3: DELETE /api/admin/orders/5 -> removes one order and its lines from the database at once
router.delete('/orders/:id', validate(schemas.idParam, 'params'), async (req, res, next) => { // delete an order
  const conn = await pool.getConnection(); // one connection for the whole job
  try { // anything failing below is undone
    const id = req.valid.id; // which order
    await conn.beginTransaction(); // all or nothing
    const [[o]] = await conn.query('SELECT id, guest_id FROM orders WHERE id = ? FOR UPDATE', [id]); // lock it while we work
    if (!o) { await conn.rollback(); return res.status(404).json({ error: "We couldn't find that order." }); } // no such order
    await conn.query('DELETE FROM order_items WHERE order_id = ?', [id]); // 1. its lines
    await conn.query('DELETE FROM orders WHERE id = ?', [id]); // 2. the order
    await conn.commit(); // make it permanent
    realtime.ordersRemoved([id], [o.guest_id]); // staff lists and the guest's screen drop it
    return res.json({ deleted: { order: id } }); // say what went
  } catch (e) { // something failed
    await conn.rollback().catch(() => {}); // undo everything
    return next(e); // pass crashes on
  } finally { conn.release(); } // give the connection back
}); // end of DELETE /orders/:id

// ---------- Activity (v1.3) ----------
// GET /api/admin/activity -> the most recently changed orders, each with who took it, who RESOLVED it and any complaint.
// Orders resolved before v1.3 have resolvedBy = null, because the old version never saved who resolved them.
router.get('/activity', validate(schemas.statusQuery, 'query'), async (req, res, next) => { // the Activity screen
  try { return res.json(await listOrders({ status: req.valid.status, eventId: req.valid.eventId, recent: true })); } catch (e) { return next(e); } // newest change first, max 200
}); // end of GET /activity

// ---------- Staff ----------
router.get('/staff', async (req, res, next) => { // GET /api/admin/staff
  try { // database errors go to the error handler
    const [rows] = await pool.query( // only people who can actually sign in (pending/rejected live under "requests")
      "SELECT id, name, email, role, status, is_owner FROM staff WHERE status IN ('approved','suspended') ORDER BY is_owner DESC, role, name", // v1.3: suspended people stay on the list so they can be brought back; password_hash is NOT selected
    ); // end of query
    return res.json(rows.map(safeStaff)); // and safeStaff() keeps only safe fields, to be doubly sure
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /staff

router.post('/staff', validate(schemas.staff), async (req, res, next) => { // POST /api/admin/staff
  try { // database errors go to the error handler
    const { name, email, password, role } = req.valid; // checked values
    if (role === 'admin') { // making another admin is a big deal...
      const [own] = await pool.query("SELECT id FROM staff WHERE id = ? AND is_owner = 1 AND status = 'approved'", [req.user.id]); // ...is this the main admin?
      if (!own[0]) return res.status(403).json({ error: 'Only the main admin can add another admin.' }); // other admins can add staff only
    } // end of admin check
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

// ---------- Staff controls (v1.3): suspend, bring back, make staff, delete ----------
// Rules, checked on the server against the DATABASE (not the token):
//  * nobody can change the main admin, and nobody can change their own account here (no locking yourself out)
//  * any admin can act on a staff account; only the main admin can act on another admin
//  * only the main admin can downgrade an admin to staff
//  * there must always be at least one approved admin left (the main admin always is one, but we check anyway)
function manageStaff(action) { // builds one route; action = 'suspend' | 'unsuspend' | 'downgrade' | 'delete'
  return async (req, res, next) => { // the route itself
    const conn = await pool.getConnection(); // one connection, so the checks and the change happen together
    try { // anything failing below is undone
      const id = req.valid.id; // which account
      await conn.beginTransaction(); // all or nothing
      const [[me]] = await conn.query("SELECT id, is_owner FROM staff WHERE id = ? AND role = 'admin' AND status = 'approved'", [req.user.id]); // the signed-in admin, as the database sees them
      const [[acc]] = await conn.query('SELECT id, name, email, role, status, is_owner, created_at FROM staff WHERE id = ? FOR UPDATE', [id]); // the target, locked
      const iAmOwner = !!(me && me.is_owner); // is the signed-in admin the main admin?
      const fail = async (code, error) => { await conn.rollback(); return res.status(code).json({ error }); }; // undo and explain
      if (!me) return fail(403, "Sorry, you don't have access to this."); // shouldn't happen (requireAuth checked), but be safe
      if (!acc || acc.status === 'pending' || acc.status === 'rejected') return fail(404, "We couldn't find that team member."); // requests live under "Waiting for approval"
      if (acc.is_owner) return fail(403, "The main admin's account can't be changed."); // protect the owner
      if (acc.id === me.id) return fail(400, "You can't do that to your own account."); // no self-lockout
      if (acc.role === 'admin' && !iAmOwner) return fail(403, 'Only the main admin can change another admin.'); // admins can't touch admins
      if (action === 'downgrade' && !iAmOwner) return fail(403, 'Only the main admin can make an admin regular staff.'); // owner only
      if (action === 'downgrade' && acc.role !== 'admin') return fail(409, `${acc.name} is already regular staff.`); // nothing to do
      if (action === 'suspend' && acc.status === 'suspended') return fail(409, `${acc.name} is already suspended.`); // nothing to do
      if (action === 'unsuspend' && acc.status !== 'suspended') return fail(409, `${acc.name} isn't suspended.`); // nothing to do
      if (acc.role === 'admin' && action !== 'unsuspend') { // taking an admin away: make sure one would be left
        const [[left]] = await conn.query("SELECT COUNT(*) AS n FROM staff WHERE role = 'admin' AND status = 'approved' AND id <> ?", [acc.id]); // other working admins
        if (Number(left.n) < 1) return fail(409, 'There must always be at least one admin.'); // would leave nobody in charge
      } // end of last-admin check
      let out; // what we send back
      if (action === 'delete') { // remove the account from the database
        // Orders they took/resolved stay. The links are set to empty by the database (ON DELETE SET NULL),
        // and orders.resolved_by_name keeps their name so Activity still shows who resolved each order.
        await conn.query('DELETE FROM staff WHERE id = ? AND is_owner = 0', [acc.id]); // never the owner, even by accident
        out = { deleted: { id: acc.id, name: acc.name } }; // say who went
      } else { // a change to role or status
        const set = action === 'downgrade' ? "role = 'staff'" : action === 'suspend' ? "status = 'suspended'" : "status = 'approved'"; // one of three fixed texts
        await conn.query(`UPDATE staff SET ${set} WHERE id = ? AND is_owner = 0`, [acc.id]); // never the owner
        out = safeStaff({ ...acc, role: action === 'downgrade' ? 'staff' : acc.role, status: action === 'suspend' ? 'suspended' : action === 'unsuspend' ? 'approved' : acc.status }); // the new state (safe fields only)
      } // end of if
      await conn.commit(); // make it permanent
      if (action === 'suspend') realtime.endSession('user', acc.id, 'Your account has been suspended. Please speak to an admin.'); // sign their phones out now
      if (action === 'delete') realtime.endSession('user', acc.id, 'Your account has been removed.'); // sign their phones out now
      if (action === 'downgrade') realtime.sessionChanged(acc.id); // their app switches to the staff screens
      return res.json(out); // send it back
    } catch (e) { // something failed
      await conn.rollback().catch(() => {}); // undo everything
      return next(e); // pass crashes on
    } finally { conn.release(); } // give the connection back
  }; // end of route
} // end of manageStaff

router.post('/staff/:id/suspend', validate(schemas.idParam, 'params'), manageStaff('suspend')); // pause an account (can't sign in)
router.post('/staff/:id/unsuspend', validate(schemas.idParam, 'params'), manageStaff('unsuspend')); // bring a suspended account back
router.post('/staff/:id/downgrade', validate(schemas.idParam, 'params'), manageStaff('downgrade')); // main admin only: admin -> staff
router.delete('/staff/:id', validate(schemas.idParam, 'params'), manageStaff('delete')); // remove an account for good

// ---------- Sign-up requests (main admin only) ----------
router.get('/accounts/pending', requireOwner, async (req, res, next) => { // GET /api/admin/accounts/pending
  try { // database errors go to the error handler
    const [rows] = await pool.query( // everyone waiting, oldest first (first come, first served)
      "SELECT id, name, email, role, status, is_owner, created_at FROM staff WHERE status = 'pending' ORDER BY created_at, id", // no password_hash
    ); // end of query
    return res.json(rows.map(safeStaff)); // only safe fields
  } catch (e) { return next(e); } // pass crashes on
}); // end of GET /accounts/pending

function decide(newStatus, allowedFrom) { // builds the approve/reject route: newStatus = what to set, allowedFrom = which states can change
  return async (req, res, next) => { // the route itself
    try { // database errors go to the error handler
      const id = req.valid.id; // which account
      const [rows] = await pool.query( // read it first
        'SELECT id, name, email, role, status, is_owner, created_at FROM staff WHERE id = ?', // no password_hash
        [id], // the value
      ); // end of query
      const acc = rows[0]; // the account, if any
      if (!acc) return res.status(404).json({ error: "We couldn't find that account." }); // no such account
      if (acc.is_owner) return res.status(400).json({ error: "The main admin's account can't be changed here." }); // protect the owner
      if (!allowedFrom.includes(acc.status)) { // e.g. approving someone already approved
        return res.status(409).json({ error: `This account is already ${acc.status}.` }); // 409 = conflict with the current state
      } // end of state check
      await pool.query( // change only the status, and only if nobody else changed it a moment ago
        'UPDATE staff SET status = ? WHERE id = ? AND status = ? AND is_owner = 0', // safe "?" placeholders
        [newStatus, id, acc.status], // the values
      ); // end of update
      const out = safeStaff({ ...acc, status: newStatus }); // the updated account (safe fields only)
      realtime.accountUpdated(out); // keep every main-admin screen in step
      return res.json(out); // send it back
    } catch (e) { return next(e); } // pass crashes on
  }; // end of route
} // end of decide

router.post('/accounts/:id/approve', requireOwner, validate(schemas.idParam, 'params'), decide('approved', ['pending', 'rejected'])); // say yes (also undoes a rejection)
router.post('/accounts/:id/reject', requireOwner, validate(schemas.idParam, 'params'), decide('rejected', ['pending'])); // say no to a waiting request

module.exports = router; // share the routes
