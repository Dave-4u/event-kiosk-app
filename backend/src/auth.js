// auth.js — login tokens (JWT), password hashing and "who is allowed in" checks.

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

function requireAuth(req, res, next) { // middleware: reads "Authorization: Bearer <token>"
  const header = req.headers.authorization || ''; // the header, or empty if missing
  const token = header.startsWith('Bearer ') ? header.slice(7) : null; // take the part after "Bearer "
  if (!token) return res.status(401).json({ error: 'Please sign in first.' }); // no token = not signed in
  try { // the token might be fake or expired
    req.user = verifyToken(token); // remember who this is for the next steps
    return next(); // carry on to the real route
  } catch { // verifyToken threw: bad signature or too old
    return res.status(401).json({ error: 'Your session has expired. Please sign in again.' }); // ask them to sign in again
  } // end of try/catch
} // end of requireAuth

function requireRole(...roles) { // middleware maker: requireRole('staff', 'admin') lets only those in
  return (req, res, next) => { // the actual middleware
    if (!req.user || !roles.includes(req.user.role)) { // wrong role (for example a guest trying admin pages)
      return res.status(403).json({ error: "Sorry, you don't have access to this." }); // 403 = forbidden
    } // end of role check
    return next(); // role is fine, carry on
  }; // end of middleware
} // end of requireRole

module.exports = { signToken, verifyToken, hashPassword, checkPassword, requireAuth, requireRole }; // share the helpers
