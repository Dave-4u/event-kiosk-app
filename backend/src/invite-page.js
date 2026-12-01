// invite-page.js — builds the public "open your invite" HTML page, and helpers for codes and dates.
// The page only ever shows one guest's own details (name, seat, event). It never lists other guests.

const { ALPHABET } = require('./codes'); // the same easy-to-read letters used in invite codes
const config = require('./config'); // APK link and optional public website address

const CODE_SHAPE = new RegExp(`^[${ALPHABET}]{4}-[${ALPHABET}]{4}$`); // XXXX-XXXX using only those letters and digits

function escapeHtml(value) { // makes text safe to put inside HTML (stops <script> tricks)
  return String(value ?? '') // treat missing values as empty
    .replace(/&/g, '&amp;') // & first, so later replacements stay safe
    .replace(/</g, '&lt;') // <
    .replace(/>/g, '&gt;') // >
    .replace(/"/g, '&quot;') // "
    .replace(/'/g, '&#39;'); // '
} // end of escapeHtml

function normalizeCode(raw) { // turns "k7qm4xpa" or "k7qm-4xpa" into "K7QM-4XPA", or null if it isn't a code
  const s = String(raw || '').trim().toUpperCase().replace(/\s+/g, ''); // capitals, no spaces
  if (/^[A-HJ-NP-Z2-9]{8}$/.test(s)) return `${s.slice(0, 4)}-${s.slice(4)}`; // 8 characters: add the dash
  if (CODE_SHAPE.test(s)) return s; // already in the normal shape
  return null; // anything else is not a real code (we still answer with the same 404 page)
} // end of normalizeCode

function formatEventDate(ymd) { // "2026-12-12" -> "Saturday, 12 December 2026"
  const m = String(ymd || '').match(/^(\d{4})-(\d{2})-(\d{2})/); // only the calendar day, no time zones
  if (!m) return String(ymd || ''); // if it isn't that shape, show it as-is
  const date = new Date(Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]))); // noon-safe: UTC midnight of that day
  const weekday = date.toLocaleDateString('en-GB', { weekday: 'long', timeZone: 'UTC' }); // Saturday
  const day = Number(m[3]); // 12 (no leading zero)
  const month = date.toLocaleDateString('en-GB', { month: 'long', timeZone: 'UTC' }); // December
  return `${weekday}, ${day} ${month} ${m[1]}`; // "Saturday, 12 December 2026"
} // end of formatEventDate

function publicBase(req) { // the website address used in links on the page
  const fromEnv = String(config.publicBaseUrl || '').trim().replace(/\/+$/, ''); // optional PUBLIC_BASE_URL, no trailing slash
  if (fromEnv) return fromEnv; // Dave set it (e.g. the ngrok link): use that
  const host = req.get('x-forwarded-host') || req.get('host') || 'localhost'; // the host the visitor used
  const proto = req.get('x-forwarded-proto') || req.protocol || 'http'; // https when behind the tunnel
  return `${proto}://${host}`.replace(/\/+$/, ''); // e.g. https://waneta-baddish-bebe.ngrok-free.dev
} // end of publicBase

function pageShell(title, bodyHtml) { // the shared cream page wrapper (same look as the app)
  const safeTitle = escapeHtml(title); // title is also escaped
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="robots" content="noindex, nofollow">
  <title>${safeTitle}</title>
  <style>
    :root { --cream:#FFF8F0; --orange:#E8590C; --ink:#2B2B2B; --muted:#7A7068; --card:#fff; --line:#F0E4D8; --soft:#FDE6D8; }
    * { box-sizing: border-box; }
    body { margin:0; font-family: Inter, "Segoe UI", Roboto, Arial, sans-serif; background:var(--cream); color:var(--ink); }
    .wrap { max-width: 28rem; margin: 0 auto; padding: 2rem 1.25rem 3rem; }
    .brand { display:flex; align-items:center; gap:.5rem; color:var(--orange); font-weight:700; letter-spacing:.02em; }
    .dot { width:.6rem; height:.6rem; border-radius:50%; background:var(--orange); }
    h1 { font-size:1.85rem; line-height:1.2; margin:1.4rem 0 .4rem; }
    p { line-height:1.5; color:var(--muted); margin:.4rem 0; }
    .card { background:var(--card); border:1px solid var(--line); border-radius:1.1rem; padding:1.15rem 1.2rem; margin:1.3rem 0; }
    .event { font-size:1.2rem; font-weight:700; margin:0 0 .25rem; color:var(--ink); }
    .seat { display:flex; gap:.7rem; margin-top:1rem; }
    .seat div { flex:1; background:var(--cream); border-radius:.8rem; text-align:center; padding:.8rem .4rem; }
    .seat span { display:block; color:var(--muted); font-size:.8rem; font-weight:600; }
    .seat strong { display:block; color:var(--orange); font-size:1.7rem; }
    .code { margin-top:1rem; background:var(--soft); color:var(--orange); text-align:center; border-radius:.8rem; padding:.85rem; font-weight:800; letter-spacing:.12em; font-size:1.15rem; }
    .code small { display:block; letter-spacing:0; font-weight:600; color:var(--muted); font-size:.75rem; margin-bottom:.25rem; }
    .btn { display:block; text-align:center; background:var(--orange); color:#fff; text-decoration:none; font-weight:700; border-radius:.9rem; padding:.95rem 1rem; margin:1rem 0 .6rem; }
    .btn.secondary { background:transparent; color:var(--orange); border:1.5px solid var(--orange); }
    .note { font-size:.85rem; }
    a.plain { color:var(--orange); }
  </style>
</head>
<body>
  <div class="wrap">${bodyHtml}</div>
</body>
</html>`; // the finished page
} // end of pageShell

function renderInvitePage({ name, firstName, table, seat, code, eventName, venue, date, pageUrl, apkUrl }) { // the page for a real invite
  const openHref = escapeHtml(`eventkiosk://invite?code=${encodeURIComponent(code)}`); // custom scheme: opens the app if it's installed
  const intentHref = escapeHtml( // Android Chrome "intent" link: opens the app, or stays on this page if it isn't installed
    `intent://invite?code=${encodeURIComponent(code)}#Intent;scheme=eventkiosk;package=com.officialdev.eventkiosk;S.browser_fallback_url=${encodeURIComponent(pageUrl)};end`,
  ); // end of intent href
  const venueLine = venue ? `<p>${escapeHtml(venue)}</p>` : ''; // venue, if the event has one
  const apkBlock = apkUrl // a download button, only when Dave set APK_DOWNLOAD_URL
    ? `<a class="btn secondary" href="${escapeHtml(apkUrl)}">Download Event Kiosk</a>
       <p class="note">It's an Android app. After it installs, come back and tap <strong>Open in Event Kiosk</strong>.</p>`
    : `<p class="note">Don't have the app yet? Ask your host to send you Event Kiosk. Once it's installed, come back and tap the button above.</p>`; // no public APK link yet
  const body = `
    <div class="brand"><span class="dot"></span> Event Kiosk</div>
    <h1>You're invited, ${escapeHtml(firstName)}!</h1>
    <p>We've saved a place for you. Open the app and you'll go straight to your seat — no need to type the code.</p>
    <div class="card">
      <p class="event">${escapeHtml(eventName)}</p>
      <p>${escapeHtml(date)}</p>
      ${venueLine}
      <div class="seat">
        <div><span>Table</span><strong>${escapeHtml(String(table))}</strong></div>
        <div><span>Seat</span><strong>${escapeHtml(String(seat))}</strong></div>
      </div>
      <div class="code"><small>Your invite code</small>${escapeHtml(code)}</div>
    </div>
    <a class="btn" href="${intentHref}" data-app-link="${openHref}">Open in Event Kiosk</a>
    ${apkBlock}
    <p class="note">If a "Visit Site" warning appears first, that's just the secure tunnel — tap <strong>Visit Site</strong>, then the orange button.</p>
    <p class="note">Already have the app, but the button didn't open it? This link will: <a class="plain" href="${openHref}">Open Event Kiosk</a></p>
  `; // end of body
  return pageShell(`${firstName}, you're invited — ${eventName}`, body); // tab title uses the guest's first name
} // end of renderInvitePage

function renderMissingPage() { // the SAME page for a missing or badly shaped code (so nobody can probe which codes exist)
  const body = `
    <div class="brand"><span class="dot"></span> Event Kiosk</div>
    <h1>We couldn't find that invite</h1>
    <p>The link may have been copied wrong, or the host may have made a new code. Ask a host to look it up for you, or open the Event Kiosk app and type the code on your card.</p>
  `; // no code, no guest name, no event — nothing a stranger could use
  return pageShell("We couldn't find that invite", body); // generic title
} // end of renderMissingPage

function renderLimitedPage() { // shown when someone tries this page too many times from one network
  const body = `
    <div class="brand"><span class="dot"></span> Event Kiosk</div>
    <h1>Please wait a few minutes</h1>
    <p>Too many invite links were opened from this network. Take a short break, then try again, or ask a host for help.</p>
  `; // friendly, no details
  return pageShell('Please wait a few minutes', body); // title
} // end of renderLimitedPage

function firstName(name) { // "Ada Johnson" -> "Ada"
  return String(name || '').trim().split(/\s+/)[0] || 'there'; // "there" if the name is somehow empty
} // end of firstName

function inviteCsp() { // tight Content-Security-Policy for this page: no scripts, inline CSS only
  return "default-src 'none'; style-src 'unsafe-inline'; img-src 'none'; form-action 'none'; base-uri 'none'; frame-ancestors 'none'"; // nothing but this HTML and its CSS
} // end of inviteCsp

module.exports = { // share the helpers
  escapeHtml, // used by tests too
  normalizeCode, // used by the route
  formatEventDate, // used by the route
  publicBase, // used by the route
  renderInvitePage, // the real invite
  renderMissingPage, // generic 404
  renderLimitedPage, // generic 429
  firstName, // "Ada"
  inviteCsp, // CSP header
  CODE_SHAPE, // the official shape
}; // end of exports
