# Security, in plain words

This is how Event Kiosk keeps logins and data safe. One honest thing first: **no system is 100% unhackable.**
These protections make attacks much harder and catch the common ones. Each protection below has an automated
test, and all of them pass (see "Test results" at the bottom).

## Passwords

- **Passwords are never stored.** Only a bcrypt "hash" is kept. That's a scrambled fingerprint that can't be turned back
  into the password. We use strength **12** (`BCRYPT_ROUNDS`, and the server won't go lower), so guessing millions of
  passwords is very slow.
- **Passwords and hashes never leave the server.** Every staff answer is built from an explicit list of safe fields
  (id, name, email, role). The hash is never selected for a response, and nothing is logged with a password in it.
  A test signs in as every role, calls every endpoint, and checks that no answer has a `password` or `hash` field anywhere.
- **The app doesn't keep your password.** It is only held while you type, and it is dropped once you sign in.
- **Same message for every bad login.** A wrong email and a wrong password both get `Invalid login`, so nobody can tell
  which emails exist. Checking a fake email takes as long as a real one, so timing doesn't give it away either.

## Sign-in tokens (JWT)

- After signing in you get a token that says who you are and what you're allowed to do (guest, staff or admin).
- It's signed with a **secret from the `.env` file**. In production the server **refuses to start** if the secret is missing
  or shorter than 32 characters.
- Tokens **expire** (30 days by default since 1.3, `JWT_EXPIRES_IN`). Each time the app opens it asks
  `GET /api/auth/session` for a fresh one, so people stay signed in until they tap **Sign out**.
- **Every request also checks the database (since 1.3)**, not just the token. A staff/admin token stops working the moment
  that account is suspended, deleted or made regular staff (the role is read from the database, so an old "admin" token
  can't open admin pages). A guest token stops working when the guest is deleted or gets a **New code**. The live-update
  connection is checked the same way, and the server closes it straight away when one of those things happens.
- **On the phone (since 1.3)** the saved sign-in (token and name, never a password) is locked with AES-256-GCM using a key
  kept in Android's Keystore, in a private file that isn't backed up. Since 1.3.1, if the phone's Keystore can't lock or
  unlock it, the sign-in is kept unlocked in that same app-private, not-backed-up file, so people aren't signed out.
  Other apps can't read that file on a normal (not rooted) phone. Passwords are never saved. The app only signs out when
  our own server answers 401 (or `"ended": true`), so a fake web page or proxy can't sign anyone out.
- The token is checked on **every protected request** and on the **live-update (Socket.IO) connection**. Only the HS256
  method is accepted, so tricks like `alg: none` don't work.
- **Roles are enforced.** A guest calling staff or admin pages, or staff calling admin pages, gets **403 Forbidden**.
  A guest can only see their own orders.

## Brute-force protection

- **Login:** 10 tries per 15 minutes per address (`RATE_LIMIT_LOGIN_MAX`), then "Too many sign-in attempts".
- **Sign-up:** 5 requests per 15 minutes per address (`RATE_LIMIT_SIGNUP_MAX`).
- **Invite codes:** 20 tries per 15 minutes (`RATE_LIMIT_CODE_MAX`).
- **Invite codes are random**: 8 characters like `K7QM-4XPA` from 31 easy-to-read characters, chosen by a cryptographic
  random generator. That's about 850 billion possibilities, so guessing one isn't realistic, especially with the rate limit.

## Sign-up and approval

- **Anyone can ask, nobody gets in by asking.** A new staff/admin account is saved as `pending`. The server sets that itself,
  and the request can't choose it. Sending extra fields like `status` or `is_owner` gets the whole request refused.
  Pending and rejected accounts can't sign in, so they never get a token.
- **Only the main admin (owner) decides.** Approve, reject and the requests list check the database each time
  (`is_owner = 1`, approved admin), not just the token. Other admins and staff get **403**. The owner's own account can't be rejected.
  Only the owner can create another **admin** from "Add staff" too, so approval can't be skipped that way.
- **Status is only told to the right person.** "Waiting for approval" or "not approved" is shown **only after the correct
  password**. A wrong password on a pending account still gets the same `Invalid login` as an unknown email.
- **Sign-up doesn't reveal which emails exist.** An email that's already used gets exactly the same answer ("request sent"),
  and nothing changes. The password is hashed first in both cases, so the timing matches too.
- **Same strong password rule as setup:** 10+ characters with letters and numbers, checked on the phone and again on the server.
  Stored with bcrypt cost 12+, and never sent back.
- **Rate limited:** 5 sign-ups per 15 minutes per visitor (`RATE_LIMIT_SIGNUP_MAX`).
- **Live requests stay private.** The `account:new` message goes only to the owner's private room, with name, email and role. Never a password.

## Going online (Cloudflare tunnel)

- The tunnel gives the app an **https** address, so passwords and tokens are encrypted between the phone and Cloudflare.
  From Cloudflare to your PC they travel inside the tunnel's own encrypted connection.
- **Real visitor IPs for rate limits:** `TRUST_PROXY=loopback` (the default) means the server reads `X-Forwarded-For` **only**
  from a proxy on the same PC (cloudflared). Someone connecting straight to port 4000 can't fake their IP with that header.
  Without this, every tunnel visitor would look like `127.0.0.1` and share one login limit, so one attacker could lock everyone out.
  We tested both cases (see below). `TRUST_PROXY=true` is refused because it would trust anyone.
- `HOST=127.0.0.1` closes the direct Wi-Fi door, so the server can only be reached through the tunnel.
- Socket.IO checks the same token over the tunnel (websocket or long-polling).
- Remember: while the tunnel runs, your server is on the internet. Keep `NODE_ENV=production`, a strong `JWT_SECRET`,
  and the PC's Windows updates on.

## The database

- **Every query is parameterized.** User input is passed separately from the SQL text, so input like
  `' OR 1=1 --` is treated as plain text, never as a command. Running several statements at once is switched off.
- Tests try SQL injection in the login, the invite code, filters, IDs and stored names, and the database stays untouched.

## The database connection (MySQL 8 and TLS)

- MySQL 8 normally logs in with `caching_sha2_password`. On an unencrypted connection, the driver may have to ask the
  server for its **public key** to send the password. The catch: if someone could sit between the app and the database,
  they could hand over a fake key and learn the database password. That's why the driver blocks it unless you allow it.
- **Our choice:** allow it automatically **only when the database is on the same computer** (`localhost`, `127.0.0.1`, `::1`).
  That traffic never leaves the machine, so nobody can sit in the middle. For any other host it stays **off**.
- **For a database on another computer, use TLS:** `DB_SSL=true`. The connection is encrypted and the server's certificate
  is checked (a fake one is refused). With TLS the public-key question goes away. Use `DB_SSL_CA` for your own certificate.
- You can override the default with `DB_ALLOW_PUBLIC_KEY_RETRIEVAL=true/false`. Turning it on for a remote database without
  TLS works, but it means trusting the network. Avoid it.
- The setup commands create the database if it's missing. The name from `DB_NAME` must be letters, numbers and `_` only,
  so it can't be used to sneak in SQL.
- The `mysql_native_password` workaround in the README is older and weaker. Use it only if you must.

## Everything else

- **Input checking (zod):** every request body, filter and ID is checked for type and length, and unknown fields are dropped.
- **helmet** sets safe browser headers, and Express's "powered by" header is hidden.
- **CORS** is locked down. No website can call the API from a browser unless you list it in `CORS_ORIGINS`.
  (The Android app doesn't need CORS.)
- **Body size limit:** requests over 10 KB are refused (413). Live-update messages are limited too.
- **Errors are friendly and private.** A central error handler returns a short message. Stack traces and database details
  are never sent, and in production they aren't even logged. Logs never include request bodies.
- **No secrets in the repo.** Only `.env.example` is committed. `.env` is in `.gitignore`.
- **`npm audit`:** 0 known vulnerabilities at the time of writing.
- **The app doesn't back up sign-ins** to the cloud or to a new phone.

## Things you must do before a real event

1. **Don't use the demo data.** Set up with `npm run db:setup:clean`. It creates no demo accounts, just one admin with a
   strong password you choose (see README → "Going live with real data").
2. **Set a strong `JWT_SECRET`** (the README shows a one-line command) and `NODE_ENV=production`.
3. **Use HTTPS.** Out of the box the app talks plain `http://` so it works easily on a local Wi-Fi. On an open or shared
   network, traffic could be read. The easiest fix is the Cloudflare tunnel (README → "Letting your client use it from anywhere"):
   it gives you an `https://` address, with `TRUST_PROXY=loopback`. If you use Nginx or Caddy on another machine instead,
   set `TRUST_PROXY=1`.
4. Keep the server and database off the public internet unless you need them there. Keep `npm audit` clean.

## Test results (1 Dec 2026)

`backend/test/security.test.js`: **14 of 14 passed**, plus **17 new** sign-up, approval, rate-limit and migration tests, as part of **68 of 68** backend tests
(run on MariaDB 11.8 and on MySQL 8.0.46).

| Test | Result |
|---|---|
| Passwords hashed with bcrypt cost ≥ 12 | ✅ |
| No `password`/`hash` keys or hash values in any response | ✅ |
| Same "Invalid login" for wrong email and wrong password | ✅ |
| Login brute force blocked (429 after the limit) | ✅ |
| Invite-code guessing blocked (429 after the limit) | ✅ |
| 5,000 generated invite codes: all unique and well-formed | ✅ |
| Fake tokens refused: `alg:none`, wrong secret, expired, tampered, guest self-promoted to admin | ✅ |
| Wrong role gets 403 (guest→staff/admin, staff→admin) | ✅ |
| SQL injection attempts do nothing | ✅ |
| helmet headers present, `X-Powered-By` hidden | ✅ |
| CORS blocks unknown websites | ✅ |
| Oversized body gets 413 with no stack trace | ✅ |
| Server refuses to start in production with a weak secret | ✅ |
| Live-update connection refuses missing/fake/expired tokens | ✅ (in `realtime.test.js`) |
| Sign-up saves `pending`, bcrypt 12+, no password/hash in the reply | ✅ (in `signup.test.js`) |
| Pending account refused with "waiting for approval"; wrong password on it still gets "Invalid login" | ✅ |
| Already-used email gets the same reply and changes nothing | ✅ |
| Weak password, bad email, unknown role, sneaky `status`/`is_owner` fields refused | ✅ |
| Owner sees requests live, approves; approved person can sign in; rejected person gets "not approved" | ✅ |
| Non-owner admin, staff and signed-out users get 403/401 on approve/reject/list; non-owner can't add an admin | ✅ |
| Owner account can't be rejected; non-owner sockets never hear `account:new` | ✅ |
| Sign-up rate limit (429), separate limits per real visitor behind the tunnel | ✅ (in `signup-limit.test.js`) |
| Faked `X-Forwarded-For` from a direct (non-tunnel) connection is ignored | ✅ |
| `db:migrate` on a 1.0 database: no data lost, old accounts approved, first admin made owner, safe to run twice | ✅ (in `migrate.test.js`) |
| 1.3: suspended or deleted staff, a downgraded admin, a deleted guest and a guest with a new code are refused at once (HTTP 401/403 and the live connection is closed) | ✅ (in `v13.test.js`) |
| 1.3: staff can't suspend/delete anyone; admins can't touch the main admin or themselves; only the main admin can suspend, delete or downgrade another admin; the last admin can't be removed | ✅ (in `v13.test.js`) |
| 1.3: a guest can only complain about their own resolved order; only the resolver (or an admin, or anyone if the resolver is gone) can mark it sorted | ✅ (in `v13.test.js`) |
| 1.3: saved sign-in is unreadable in the settings file, cleared on Sign out, refused if tampered with | ✅ (in `SessionPersistenceTest.kt`) |
| Through a real Cloudflare quick tunnel: health, login, sign-up, live `account:new`, approve, Socket.IO websocket + polling | ✅ (manual run, see README) |
| Through the tunnel, the server sees the visitor's real IP, and a faked `X-Forwarded-For` is ignored | ✅ (manual run) |

Found a problem? Please tell the maintainer privately instead of opening a public issue.
