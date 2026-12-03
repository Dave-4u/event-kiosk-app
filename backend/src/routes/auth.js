// routes/auth.js — sign-in for everyone: guests use an invite code, staff/admin use email + password.

const express = require('express'); // the web framework
const rateLimit = require('express-rate-limit'); // stops people trying thousands of passwords/codes
const pool = require('../db'); // MySQL
const config = require('../config'); // settings (rate limits)
const { signToken, checkPassword, hashPassword, requireAuth, codeFingerprint } = require('../auth'); // token + password helpers (v1.3: plus the session check and the code fingerprint)
const realtime = require('../realtime'); // tells the main admin about new sign-ups live
const { validate, schemas } = require('../validate'); // input checks

const limiter = (max, message) => rateLimit({ // builds a limiter: "max" tries per IP per window
  windowMs: config.rateLimit.windowMs, // the time window (15 minutes by default)
  limit: max, // how many tries are allowed in that window
  standardHeaders: 'draft-7', // tells the app how many tries are left, using standard headers
  legacyHeaders: false, // don't send the old-style X-RateLimit headers
  message: { error: message }, // what people see when they hit the limit
}); // end of limiter

function createAuthRouter() { // builds the /api/auth routes; each app gets its own fresh rate-limit counters
  const router = express.Router(); // a mini-app for /api/auth/...
  const loginLimiter = limiter(config.rateLimit.loginMax, 'Too many sign-in attempts. Please wait a few minutes and try again.'); // staff/admin
  const codeLimiter = limiter(config.rateLimit.codeMax, 'Too many tries. Please wait a few minutes, or ask a host for help.'); // guests
  const signupLimiter = limiter(config.rateLimit.signupMax, 'Too many sign-up requests from this network. Please try again later.'); // new accounts

  // POST /api/auth/guest  { code: "K7QM-4XPA" }
  router.post('/guest', codeLimiter, validate(schemas.guestLogin), async (req, res, next) => { // limit, check, then run
    try { // database errors go to the error handler
      const code = req.valid.code.toUpperCase(); // codes are stored in capitals, so "k7qm-4xpa" also works
      const [rows] = await pool.query( // look up the guest and their event in one go
        `SELECT g.id, g.name, g.table_no, g.seat_no, g.invite_code, -- the guest's details
                e.id AS event_id, e.name AS event_name, e.venue, e.event_date -- and their event
         FROM guests g JOIN events e ON e.id = g.event_id WHERE g.invite_code = ?`, // "?" keeps it injection-safe
        [code], // the value for "?"
      ); // end of query
      const g = rows[0]; // the guest, if the code matched
      if (!g) { // no match
        return res.status(401).json({ error: "Hmm, that code didn't work. Check your invite card and try again." }); // same message for every wrong code
      } // end of no-match branch
      const token = signToken({ id: g.id, role: 'guest', eventId: g.event_id, cv: codeFingerprint(g.invite_code) }); // token: who + role + event + v1.3 code fingerprint (a new code ends old sign-ins)
      return res.json({ // send back the token and the seat details
        token, // the app keeps this and sends it with every request
        guest: { // the guest's details for the "Your Seat" screen
          id: g.id, name: g.name, table: g.table_no, seat: g.seat_no, inviteCode: g.invite_code, // seat info
          event: { id: g.event_id, name: g.event_name, venue: g.venue, date: g.event_date }, // event info
        }, // end of guest
      }); // end of response
    } catch (e) { return next(e); } // pass any crash to the error handler
  }); // end of POST /guest

  // POST /api/auth/login  { email, password }  -> staff or admin
  router.post('/login', loginLimiter, validate(schemas.staffLogin), async (req, res, next) => { // limit, check, then run
    try { // database errors go to the error handler
      const { email, password } = req.valid; // the cleaned-up email (lower case) and the password
      const [rows] = await pool.query( // find the account by email
        'SELECT id, name, email, role, status, is_owner, password_hash FROM staff WHERE email = ?', // only the columns we need
        [email], // the value for "?"
      ); // end of query
      const s = rows[0]; // the account, if any
      const ok = await checkPassword(password, s?.password_hash); // always runs bcrypt, even with no account (same timing)
      if (!s || !ok) { // wrong email OR wrong password
        return res.status(401).json({ error: 'Invalid login' }); // one vague message, so nobody can tell which emails exist
      } // end of wrong-login branch
      // Only someone who typed the RIGHT password reaches this point, so telling them their status leaks nothing to strangers.
      if (s.status === 'pending') { // signed up, but the main admin hasn't said yes yet
        return res.status(403).json({ error: 'Your account is waiting for approval. You can sign in once the main admin approves it.', status: 'pending' }); // clear, kind, safe
      } // end of pending branch
      if (s.status === 'suspended') { // v1.3: an admin paused this account
        return res.status(403).json({ error: 'This account is suspended. Please speak to an admin.', status: 'suspended' }); // clear, safe (they typed the right password)
      } // end of suspended branch
      if (s.status !== 'approved') { // rejected (or anything unexpected): never let them in
        return res.status(403).json({ error: "This account wasn't approved. Please speak to the event's main admin.", status: 'rejected' }); // clear, safe
      } // end of rejected branch
      const isOwner = s.is_owner === 1 || s.is_owner === true; // MySQL gives 1/0; turn it into true/false
      const token = signToken({ id: s.id, role: s.role, owner: isOwner }); // token: who + role + "is the main admin" (nothing secret)
      return res.json({ token, user: { id: s.id, name: s.name, email: s.email, role: s.role, isOwner } }); // NEVER includes the hash
    } catch (e) { return next(e); } // pass any crash to the error handler
  }); // end of POST /login

  // POST /api/auth/signup  { name, email, password, role: "staff" | "admin" }  -> a PENDING account the main admin must approve
  router.post('/signup', signupLimiter, validate(schemas.signup), async (req, res, next) => { // limit, check, then run
    try { // database errors go to the error handler
      const { name, email, password, role } = req.valid; // the checked values (email already lower case)
      const hash = await hashPassword(password); // ALWAYS hash first (cost 12+), so a used email takes the same time as a new one
      const reply = { // the SAME answer whether the email was new or already used, so nobody can test which emails exist
        status: 'pending', // what happens next
        message: 'Thanks! Your request was sent. You can sign in once the main admin approves it.', // friendly next step
      }; // end of reply
      let r; // the result of the insert
      try { // the email might already belong to someone
        [r] = await pool.query( // save the request; status and is_owner are FIXED here, never taken from the request
          "INSERT INTO staff (name, email, password_hash, role, status, is_owner) VALUES (?, ?, ?, ?, 'pending', 0)", // safe "?" placeholders
          [name, email, hash, role], // the values
        ); // end of insert
      } catch (e) { // known database problem
        if (e.code === 'ER_DUP_ENTRY') return res.status(202).json(reply); // email taken: say the same thing and change nothing
        throw e; // anything else goes to the error handler
      } // end of inner try/catch
      realtime.accountRequested({ id: r.insertId, name, email, role, status: 'pending' }); // ping the main admin's phone (no password, no hash)
      return res.status(202).json(reply); // 202 = "accepted, waiting for someone to act on it"
    } catch (e) { return next(e); } // pass any crash to the error handler
  }); // end of POST /signup

  // GET /api/auth/session  -> v1.3: "am I still signed in?" The app asks this every time it opens.
  // Answers with who you are right now (from the database) and a fresh token, so a sign-in only ends when you sign out,
  // or when an admin suspends/deletes your account or gives a guest a new code (then requireAuth answers 401).
  router.get('/session', requireAuth, async (req, res, next) => { // must have a valid, still-active token
    try { // database errors go to the error handler
      if (req.user.role === 'guest') { // a guest
        const [rows] = await pool.query( // the same details the invite-code sign-in sends
          `SELECT g.id, g.name, g.table_no, g.seat_no, g.invite_code, -- the guest's details
                  e.id AS event_id, e.name AS event_name, e.venue, e.event_date -- and their event
           FROM guests g JOIN events e ON e.id = g.event_id WHERE g.id = ?`, // the id comes from the checked token
          [req.user.id], // the value for "?"
        ); // end of query
        const g = rows[0]; // the guest (requireAuth already checked they exist)
        if (!g) return res.status(401).json({ error: 'Your session has ended. Please sign in again.', ended: true }); // removed a moment ago
        const token = signToken({ id: g.id, role: 'guest', eventId: g.event_id, cv: codeFingerprint(g.invite_code) }); // a fresh token
        return res.json({ token, guest: { // same shape as POST /guest
          id: g.id, name: g.name, table: g.table_no, seat: g.seat_no, inviteCode: g.invite_code, // seat info
          event: { id: g.event_id, name: g.event_name, venue: g.venue, date: g.event_date }, // event info
        } }); // end of response
      } // end of guest branch
      const [rows] = await pool.query('SELECT id, name, email, role, is_owner FROM staff WHERE id = ?', [req.user.id]); // never the password hash
      const s = rows[0]; // the account (requireAuth already checked it's approved)
      if (!s) return res.status(401).json({ error: 'Your session has ended. Please sign in again.', ended: true }); // deleted a moment ago
      const isOwner = s.is_owner === 1 || s.is_owner === true; // 1/0 -> true/false
      const token = signToken({ id: s.id, role: s.role, owner: isOwner }); // a fresh token with the CURRENT role
      return res.json({ token, user: { id: s.id, name: s.name, email: s.email, role: s.role, isOwner } }); // same shape as POST /login
    } catch (e) { return next(e); } // pass any crash to the error handler
  }); // end of GET /session

  return router; // hand back the finished routes
} // end of createAuthRouter

module.exports = createAuthRouter; // share the builder
