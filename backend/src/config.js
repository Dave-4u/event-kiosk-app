// config.js — every setting the server needs, read from environment variables (the .env file).

const crypto = require('crypto'); // Node's built-in toolbox for random numbers and secure maths
const fs = require('fs'); // reads the TLS certificate file, if one is given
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

const LOCAL_HOSTS = ['localhost', '127.0.0.1', '::1']; // names that mean "this same computer"

function readFlag(env, name, fallback) { // reads a yes/no setting such as DB_SSL=true
  const raw = String(env[name] ?? '').trim().toLowerCase(); // the value as lower-case text ('' if not set)
  if (raw === '') return fallback; // not set: use the default
  if (['true', '1', 'yes', 'on'].includes(raw)) return true; // all the ways of saying yes
  if (['false', '0', 'no', 'off'].includes(raw)) return false; // all the ways of saying no
  throw new Error(`${name} must be true or false (got "${env[name]}").`); // anything else is a typo, so stop and say so
} // end of readFlag

function readTrustProxy(raw) { // works out which proxies we believe about the visitor's real IP address
  const v = String(raw ?? '').trim().toLowerCase(); // the TRUST_PROXY value as lower-case text
  if (v === '') return 'loopback'; // default: only believe a proxy running on THIS computer (like cloudflared), never strangers
  if (['0', 'false', 'no', 'off'].includes(v)) return false; // switched off: use the direct connection's IP
  if (v === 'true') throw new Error('TRUST_PROXY=true would let anyone fake their IP. Use loopback, or the number of proxies (e.g. 1).'); // too trusting
  if (/^\d+$/.test(v)) return Number(v); // a number = how many proxies sit in front of us (e.g. 1 for Nginx)
  return v; // a named list like "loopback" or "loopback, 10.0.0.0/8" (Express understands these)
} // end of readTrustProxy

function buildDbConfig(env) { // works out how to connect to MySQL from the .env values
  const host = env.DB_HOST || '127.0.0.1'; // the database computer (this one by default)
  const isLocal = LOCAL_HOSTS.includes(host.trim().toLowerCase()); // is the database on this same computer?
  const useSsl = readFlag(env, 'DB_SSL', false); // encrypt the connection with TLS? (off unless asked)
  const db = { // the settings handed to the MySQL driver
    host, // where the database is
    port: Number(env.DB_PORT || 3306), // MySQL's normal port
    user: env.DB_USER || 'kiosk', // the database username
    password: env.DB_PASSWORD || '', // the database password (only ever comes from .env)
    database: env.DB_NAME || 'event_kiosk', // the database name
    // MySQL 8 logins (caching_sha2_password) may need the server's public key to send the password safely.
    // Fetching it over a plain connection is only safe-ish on this same computer, so the default is "yes" only for localhost.
    allowPublicKeyRetrieval: readFlag(env, 'DB_ALLOW_PUBLIC_KEY_RETRIEVAL', isLocal), // the .env value wins, otherwise yes only when local
  }; // end of db
  if (useSsl) { // TLS was asked for
    db.ssl = { rejectUnauthorized: true }; // encrypt, and check the server's certificate is genuine
    if (env.DB_SSL_CA) db.ssl.ca = fs.readFileSync(env.DB_SSL_CA, 'utf8'); // trust this certificate file too (for your own MySQL certificates)
  } // end of TLS setup
  return db; // ready for mysql2
} // end of buildDbConfig

module.exports = { // share these settings with the rest of the server
  isProduction, // so the error handler knows whether to hide details
  port: Number(process.env.PORT || 4000), // which port the server listens on (4000 if not set)
  host: process.env.HOST || '0.0.0.0', // which network to listen on (0.0.0.0 = Wi-Fi too, 127.0.0.1 = this PC / the tunnel only)
  jwtSecret, // the token signing key worked out above
  jwtExpiresIn: process.env.JWT_EXPIRES_IN || '30d', // v1.3: a sign-in lasts 30 days and is renewed each time the app opens; suspending or deleting an account still ends it at once
  bcryptRounds: Math.max(12, Number(process.env.BCRYPT_ROUNDS || 12)), // password hashing strength, never below 12
  corsOrigins, // which websites may call the API from a browser
  readTrustProxy, // shared so tests can check the proxy setting
  trustProxy: readTrustProxy(process.env.TRUST_PROXY), // behind cloudflared/Nginx: read the real visitor IP so rate limits are per person
  rateLimit: { // limits that slow down people trying to guess passwords or codes
    windowMs: Number(process.env.RATE_LIMIT_WINDOW_MS || 15 * 60 * 1000), // the time window: 15 minutes
    loginMax: Number(process.env.RATE_LIMIT_LOGIN_MAX || 10), // max staff/admin login attempts per IP per window
    codeMax: Number(process.env.RATE_LIMIT_CODE_MAX || 20), // max invite-code attempts per IP per window
    signupMax: Number(process.env.RATE_LIMIT_SIGNUP_MAX || 5), // max "create account" requests per IP per window
    inviteMax: Number(process.env.RATE_LIMIT_INVITE_MAX || 30), // max invite-page views per IP per window (separate from login tries)
  }, // end of rateLimit
  apkDownloadUrl: String(process.env.APK_DOWNLOAD_URL || '').trim(), // optional "Download the app" link on the invite page (empty = ask a host)
  publicBaseUrl: String(process.env.PUBLIC_BASE_URL || '').trim().replace(/\/+$/, ''), // optional public website (your ngrok / tunnel link), no trailing slash
  androidPackage: String(process.env.ANDROID_PACKAGE || 'com.officialdev.eventkiosk').trim(), // the app's id, for Android App Links
  androidCertSha256: String(process.env.ANDROID_CERT_SHA256 || '').trim().replace(/:/g, '').toUpperCase(), // optional signing-cert fingerprint for assetlinks.json
  buildDbConfig, // shared so tests can check the database options
  db: buildDbConfig(process.env), // how to reach MySQL (worked out by buildDbConfig above)
}; // end of the settings object
