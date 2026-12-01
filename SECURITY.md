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
- Tokens **expire** (8 hours by default, `JWT_EXPIRES_IN`).
- The token is checked on **every protected request** and on the **live-update (Socket.IO) connection**. Only the HS256
  method is accepted, so tricks like `alg: none` don't work.
- **Roles are enforced.** A guest calling staff or admin pages, or staff calling admin pages, gets **403 Forbidden**.
  A guest can only see their own orders.

## Brute-force protection

- **Login:** 10 tries per 15 minutes per address (`RATE_LIMIT_LOGIN_MAX`), then "Too many sign-in attempts".
- **Invite codes:** 20 tries per 15 minutes (`RATE_LIMIT_CODE_MAX`).
- **Invite codes are random**: 8 characters like `K7QM-4XPA` from 31 easy-to-read characters, chosen by a cryptographic
  random generator. That's about 850 billion possibilities, so guessing one isn't realistic, especially with the rate limit.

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
   network, traffic could be read. Put the server behind HTTPS (for example Nginx or Caddy with a certificate),
   set `TRUST_PROXY=1`, and use the `https://` address in the app.
4. Keep the server and database off the public internet unless you need them there. Keep `npm audit` clean.

## Test results (1 Dec 2026)

`backend/test/security.test.js`: **14 of 14 passed**, as part of **51 of 51** backend tests.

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

Found a problem? Please tell the maintainer privately instead of opening a public issue.
