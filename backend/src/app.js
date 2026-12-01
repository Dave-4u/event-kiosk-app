// app.js — builds the Express app (kept apart from server.js so tests can start it too).

const express = require('express'); // the web framework
const helmet = require('helmet'); // adds safe HTTP headers in one line
const cors = require('cors'); // controls which websites may call us from a browser
const pool = require('./db'); // MySQL
const config = require('./config'); // settings

function createApp() { // makes a fresh app
  const app = express(); // the app itself
  app.set('trust proxy', config.trustProxy); // believe X-Forwarded-For only from trusted proxies (default: cloudflared on this PC), for fair rate limits
  app.use(helmet()); // safe headers + hides "X-Powered-By: Express"
  app.use(cors({ origin: config.corsOrigins.length ? config.corsOrigins : false })); // only listed websites (the phone app doesn't need CORS)
  app.use(express.json({ limit: '10kb' })); // read JSON bodies, but refuse anything bigger than 10 KB

  app.get('/api/health', async (req, res) => { // quick "is everything alive?" check
    try { // the database may be down
      await pool.query('SELECT 1'); // tiny query
      res.json({ ok: true, db: 'connected' }); // all good
    } catch { // database didn't answer
      res.status(503).json({ ok: false, db: 'unreachable' }); // 503 = service unavailable
    } // end of try/catch
  }); // end of /api/health

  app.use('/api/auth', require('./routes/auth')()); // sign-in routes (with this app's own rate limits)
  app.use('/api/guest', require('./routes/guest')); // guest routes
  app.use('/api/staff', require('./routes/staff')); // staff routes
  app.use('/api/admin', require('./routes/admin')); // admin routes

  app.use((req, res) => res.status(404).json({ error: 'Nothing here.' })); // any other address

  // eslint-disable-next-line no-unused-vars
  app.use((err, req, res, next) => { // ONE place where every error ends up
    if (err.type === 'entity.parse.failed') return res.status(400).json({ error: 'That request was not valid JSON.' }); // broken JSON
    if (err.type === 'entity.too.large') return res.status(413).json({ error: 'That request is too big.' }); // body over 10 KB
    // Log only safe facts. Never the request body (it can hold passwords) or the SQL values.
    console.error(`[error] ${req.method} ${req.path}: ${err.code || err.name || 'Error'} ${config.isProduction ? '' : err.message}`); // short log line
    return res.status(500).json({ error: 'Something went wrong on our side. Please try again.' }); // no stack trace ever goes to the user
  }); // end of error handler
  return app; // hand back the finished app
} // end of createApp

module.exports = { createApp }; // share it
