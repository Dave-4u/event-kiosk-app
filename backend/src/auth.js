// auth.js — login tokens (JWT), password hashing and "who is allowed in" checks.

const crypto = require('crypto'); // v1.3: makes a short fingerprint of a guest's invite code
const jwt = require('jsonwebtoken'); // library that creates and checks JSON Web Tokens
const bcrypt = require('bcryptjs'); // library that hashes passwords so we never store the real one
const config = require('./config'); // our settings (secret key, expiry, bcrypt strength)

const ALGORITHM = 'HS256'; // the one signing method we accept (stops "algorithm swap" tricks)

// A ready-made hash used when an email doesn't exist, so a wrong email takes as long as a wrong password
const DUMMY_HASH = bcrypt.hashSync('not-a-real-password', config.bcryptRounds); // made once when the server starts

function signToken(payload) { // makes a signed token that says who the user is and their role
  return jwt.sign(payload, config.jwtSecret, { expiresIn: config.jwtExpiresIn, algorithm: ALGORITHM }); // sign with our secret
} // end of signToken

function verifyToken(token) { // checks a token is real, unchanged and not expired; throws if not
  return jwt.verify(String(token || ''), config.jwtSecret, { algorithms: [ALGORITHM] }); // only accept HS256
} // end of verifyToken

function hashPassword(plain) { // turns a password into a bcrypt hash (one-way, cannot be reversed)
  return bcrypt.hash(plain, config.bcryptRounds); // 12+ rounds = slow on purpose, so guessing is expensive
} // end of hashPassword

async function checkPassword(plain, hash) { // compares a typed password with the stored hash
  return bcrypt.compare(plain, hash || DUMMY_HASH); // if there is no user we still do the slow compare
} // end of checkPassword

// v1.3: a short fingerprint of a guest's invite code goes inside their token. When the admin makes a new code
// (or deletes the guest), the fingerprint no longer matches, so a phone that stayed signed in is signed out.
function codeFingerprint(code) { // the same code always gives the same 16 characters
  return crypto.createHash('sha256').update(String(code || '').toUpperCase()).digest('hex').slice(0, 16); // first 16 hex characters of SHA-256
} // end of codeFingerprint

// v1.3: sign-ins now last for weeks (so people stay signed in after closing the app), so every request checks the
// DATABASE too. A suspended, deleted or downgraded account, or a removed guest, loses access at once, not when the token expires.
async function currentSession(claims) { // returns the up-to-date user for a valid token, or null if it should no longer work
  const pool = require('./db'); // loaded here so tests that only sign tokens don't open a database pool
  if (claims.role === 'guest') { // a guest token
    const [rows] = await pool.query('SELECT id, event_id, invite_code FROM guests WHERE id = ?', [claims.id]); // are they still invited?
    const g = rows[0]; // the guest, if any
    if (!g) return null; // removed by an admin
    if (claims.cv && claims.cv !== codeFingerprint(g.invite_code)) return null; // the admin gave them a new code since this sign-in
    return { id: g.id, role: 'guest', eventId: g.event_id }; // the event comes from the database, not the old token
  } // end of guest branch
  if (claims.role === 'staff' || claims.role === 'admin') { // a staff or admin token
    const [rows] = await pool.query('SELECT id, role, status, is_owner FROM staff WHERE id = ?', [claims.id]); // the account as it is right now
    const s = rows[0]; // the account, if any
    if (!s || s.status !== 'approved') return null; // deleted, suspended or never approved
    return { id: s.id, role: s.role, owner: s.is_owner === 1 || s.is_owner === true }; // the CURRENT role (a downgraded admin is staff straight away)
  } // end of staff branch
  return null; // any other role is not one of ours
} // end of currentSession

async function requireAuth(req, res, next) { // middleware: reads "Authorization: Bearer <token>"
  const header = req.headers.authorization || ''; // the header, or empty if missing
  const token = header.startsWith('Bearer ') ? header.slice(7) : null; // take the part after "Bearer "
  if (!token) return res.status(401).json({ error: 'Please sign in first.' }); // no token = not signed in
  let claims; // what the token says
  try { // the token might be fake or expired
    claims = verifyToken(token); // check the signature and the expiry date
  } catch { // verifyToken threw: bad signature or too old
    return res.status(401).json({ error: 'Your session has expired. Please sign in again.' }); // ask them to sign in again
  } // end of try/catch
  try { // the database might be down
    const user = await currentSession(claims); // v1.3: is this account (or guest) still allowed in?
    if (!user) return res.status(401).json({ error: 'Your session has ended. Please sign in again.', ended: true }); // suspended, deleted or new code
    req.user = user; // remember who this is (with the current role) for the next steps
    return next(); // carry on to the real route
  } catch (e) { return next(e); } // database trouble goes to the error handler (500), never a silent pass
} // end of requireAuth

function requireRole(...roles) { // middleware maker: requireRole('staff', 'admin') lets only those in
  return (req, res, next) => { // the actual middleware
    if (!req.user || !roles.includes(req.user.role)) { // wrong role (for example a guest trying admin pages)
      return res.status(403).json({ error: "Sorry, you don't have access to this." }); // 403 = forbidden
    } // end of role check
    return next(); // role is fine, carry on
  }; // end of middleware
} // end of requireRole

module.exports = { signToken, verifyToken, hashPassword, checkPassword, requireAuth, requireRole, currentSession, codeFingerprint }; // v1.3 adds currentSession and codeFingerprint // share the helpers
