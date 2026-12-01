// routes/auth.js — sign-in for everyone: guests use an invite code, staff/admin use email + password.

const express = require('express'); // the web framework
const rateLimit = require('express-rate-limit'); // stops people trying thousands of passwords/codes
const pool = require('../db'); // MySQL
const config = require('../config'); // settings (rate limits)
const { signToken, checkPassword } = require('../auth'); // token + password helpers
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
      const token = signToken({ id: g.id, role: 'guest', eventId: g.event_id }); // token: who + role + event (nothing secret inside)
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
        'SELECT id, name, email, role, password_hash FROM staff WHERE email = ?', // only the columns we need
        [email], // the value for "?"
      ); // end of query
      const s = rows[0]; // the account, if any
      const ok = await checkPassword(password, s?.password_hash); // always runs bcrypt, even with no account (same timing)
      if (!s || !ok) { // wrong email OR wrong password
        return res.status(401).json({ error: 'Invalid login' }); // one vague message, so nobody can tell which emails exist
      } // end of wrong-login branch
      const token = signToken({ id: s.id, role: s.role }); // token: who + role
      return res.json({ token, user: { id: s.id, name: s.name, email: s.email, role: s.role } }); // NEVER includes the hash
    } catch (e) { return next(e); } // pass any crash to the error handler
  }); // end of POST /login

  return router; // hand back the finished routes
} // end of createAuthRouter

module.exports = createAuthRouter; // share the builder
