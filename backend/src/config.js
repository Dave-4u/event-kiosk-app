// config.js — every setting the server needs, read from environment variables (the .env file).

const crypto = require('crypto'); // Node's built-in toolbox for random numbers and secure maths
require('dotenv').config({ quiet: true }); // loads the values from the .env file into process.env

const isProduction = process.env.NODE_ENV === 'production'; // true when the server runs "for real"

let jwtSecret = process.env.JWT_SECRET || ''; // the secret key used to sign login tokens
if (jwtSecret.length < 32) { // a short secret is easy to guess, so we treat it as missing
  if (isProduction) { // on a real event server we refuse to start with a weak secret
    throw new Error('JWT_SECRET must be set to at least 32 random characters in production.'); // stop the server
  } // end of the production check
  jwtSecret = crypto.randomBytes(48).toString('hex'); // in development we make a strong random one for this run
  if (process.env.NODE_ENV !== 'test') console.warn('JWT_SECRET is missing or short; using a temporary random one (logins reset on restart).'); // warn the developer
} // end of the secret check

// turns "a.com, b.com" into ["a.com", "b.com"]; an empty value means "no browser sites allowed"
const corsOrigins = (process.env.CORS_ORIGINS || '').split(',').map((s) => s.trim()).filter(Boolean); // split by commas, trim spaces, drop empties

module.exports = { // share these settings with the rest of the server
  isProduction, // so the error handler knows whether to hide details
  port: Number(process.env.PORT || 4000), // which port the server listens on (4000 if not set)
  jwtSecret, // the token signing key worked out above
  jwtExpiresIn: process.env.JWT_EXPIRES_IN || '8h', // tokens die after 8 hours (about one event shift)
  bcryptRounds: Math.max(12, Number(process.env.BCRYPT_ROUNDS || 12)), // password hashing strength, never below 12
  corsOrigins, // which websites may call the API from a browser
  trustProxy: process.env.TRUST_PROXY === '1', // set to 1 when running behind a proxy like Nginx, so real IPs are seen
  rateLimit: { // limits that slow down people trying to guess passwords or codes
    windowMs: Number(process.env.RATE_LIMIT_WINDOW_MS || 15 * 60 * 1000), // the time window: 15 minutes
    loginMax: Number(process.env.RATE_LIMIT_LOGIN_MAX || 10), // max staff/admin login attempts per IP per window
    codeMax: Number(process.env.RATE_LIMIT_CODE_MAX || 20), // max invite-code attempts per IP per window
  }, // end of rateLimit
  db: { // how to reach MySQL
    host: process.env.DB_HOST || '127.0.0.1', // the database computer (this one by default)
    port: Number(process.env.DB_PORT || 3306), // MySQL's normal port
    user: process.env.DB_USER || 'kiosk', // the database username
    password: process.env.DB_PASSWORD || '', // the database password (only ever comes from .env)
    database: process.env.DB_NAME || 'event_kiosk', // the database name
  }, // end of db
}; // end of the settings object
