// routes/invite.js — the public invite page. Anyone with the link can open it.
// We put the invite CODE in the link (not a second "share token") on purpose:
//   • The code is already a secret (about 850 billion possibilities) and is already printed on the card.
//   • The link is the digital version of that card: whoever has it can sign in as that guest, which is the point.
//   • When a host presses "New code", the old link and the old card stop working together. A separate token would need its own reset.
//   • A second token would need a new database column and wouldn't really be safer, because the share link would still let someone in.
// We rate-limit this page, give the same 404 for every bad code, and never show other guests.

const express = require('express'); // the web framework
const rateLimit = require('express-rate-limit'); // stops people trying thousands of codes through this page
const pool = require('../db'); // MySQL
const config = require('../config'); // rate limit, APK link
const page = require('../invite-page'); // HTML helpers

function sendHtml(res, status, html) { // one place that sends an HTML page with safe headers
  res.status(status); // 200, 404 or 429
  res.set('Content-Type', 'text/html; charset=utf-8'); // this is a web page, not JSON
  res.set('Content-Security-Policy', page.inviteCsp()); // no scripts; tighter than the API default
  res.set('Cache-Control', 'no-store, no-cache, must-revalidate, private'); // don't leave an invite on a shared computer's disk
  res.set('X-Content-Type-Options', 'nosniff'); // don't let the browser guess another type
  res.set('Referrer-Policy', 'no-referrer'); // don't leak the code to other websites in the Referer header
  return res.send(html); // send the page
} // end of sendHtml

function createInviteRouter() { // a fresh router (and fresh rate-limit counters) for each app, same idea as sign-in
  const router = express.Router(); // a mini-app for /invite/... and /i/...
  const limiter = rateLimit({ // how many times one visitor may open invite pages
    windowMs: config.rateLimit.windowMs, // the same time window as the other limits (15 minutes by default)
    limit: config.rateLimit.inviteMax, // how many views are allowed in that window
    standardHeaders: 'draft-7', // tells the browser how many tries are left
    legacyHeaders: false, // no old-style headers
    handler: (req, res) => sendHtml(res, 429, page.renderLimitedPage()), // a friendly HTML page, not a JSON error
  }); // end of limiter

  async function showInvite(req, res, next) { // GET /invite/:code and GET /i/:code
    try { // database errors go to the error handler
      const code = page.normalizeCode(req.params.code); // clean it up, or null if it isn't a real code shape
      if (!code) return sendHtml(res, 404, page.renderMissingPage()); // same page as "not found", so the shape isn't a hint
      const [rows] = await pool.query( // look up this one guest and their event, nothing else
        `SELECT g.name, g.table_no, g.seat_no, g.invite_code, -- this guest only
                e.name AS event_name, e.venue, -- their event
                DATE_FORMAT(e.event_date, '%Y-%m-%d') AS event_date -- the calendar day, no time-zone surprises
         FROM guests g JOIN events e ON e.id = g.event_id
         WHERE g.invite_code = ?`, // "?" keeps it injection-safe
        [code], // the cleaned-up code
      ); // end of query
      const g = rows[0]; // the guest, if the code matched
      if (!g) return sendHtml(res, 404, page.renderMissingPage()); // unknown code: same words as a bad shape
      const base = page.publicBase(req); // the public website address
      const pageUrl = `${base}/invite/${encodeURIComponent(g.invite_code)}`; // the tidy link to this same page
      return sendHtml(res, 200, page.renderInvitePage({ // the real invite
        name: g.name, // full name (escaped in the template)
        firstName: page.firstName(g.name), // first name for the greeting
        table: g.table_no, // table number
        seat: g.seat_no, // seat number
        code: g.invite_code, // the code, as stored
        eventName: g.event_name, // event title
        venue: g.venue || '', // venue (may be empty)
        date: page.formatEventDate(g.event_date), // "Saturday, 12 December 2026"
        pageUrl, // used as the Android fallback if the app isn't installed
        apkUrl: config.apkDownloadUrl, // optional download link from .env
      })); // end of send
    } catch (e) { return next(e); } // pass crashes on
  } // end of showInvite

  router.get('/:code', limiter, showInvite); // /invite/K7QM-4XPA (and /i/K7QM-4XPA when mounted there)
  return router; // hand back the finished routes
} // end of createInviteRouter

module.exports = createInviteRouter; // share the builder
