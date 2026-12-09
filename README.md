# Event Kiosk 🍛

A little ordering app for weddings, birthdays and dinners. Guests type the invite code from their card,
see where they're sitting, order food and drinks, and watch their order move from **Received** → **Being handled** → **Resolved**
without ever pressing refresh. Catering staff get the orders on their phones the moment they're placed.
Admins look after events, guests, the menu and the staff list.

| Guest | Staff | Admin |
|---|---|---|
| ![](docs/screenshots/03-menu.png) | ![](docs/screenshots/09-live-orders.png) | ![](docs/screenshots/12-admin-dashboard.png) |

More screens are in [`docs/screenshots/`](docs/screenshots/). These were taken by the automated tests
while the app was talking to a real server and database.

## What's in here

| Folder | What it is |
|---|---|
| `android/` | The phone app (Kotlin + Jetpack Compose). Cream, orange and charcoal, Inter font, 360×800 layout, same as the Figma design. |
| `backend/` | The server (Node.js + Express + Socket.IO). It keeps the orders and sends live updates. |
| `database/` | `schema.sql` creates the tables. `seed.sql` adds demo data (Johnson Wedding at Eko Hotel, Jollof, Chapman, Small Chops…). |
| `scripts/` | `e2e-android.sh` runs the full app-plus-server tests. `start-tunnel.bat` and `start-named-tunnel.bat` put your server online with Cloudflare (Windows). |
| `docker-compose.yml` | Optional: starts MySQL and the server with one command. (Not tested, see below.) |
| `SECURITY.md` | How the app protects logins and data, in plain words. |
| `ERRORS_AND_FIXES.md` | Every problem we hit while building this, and how it was fixed. |

## Getting it running

You need **Node.js 20+**, **MySQL 8** (or MariaDB 10.6+), and **Android Studio** for the app.

### 1. The database

Make a database and a user (change the password to your own):

```sql
CREATE DATABASE event_kiosk;
CREATE USER 'kiosk'@'localhost' IDENTIFIED BY 'pick-a-password';
GRANT ALL ON event_kiosk.* TO 'kiosk'@'localhost';
```

### 2. The server

```bash
cd backend
cp .env.example .env          # then open .env and fill in DB_PASSWORD
node -e "console.log(require('crypto').randomBytes(48).toString('hex'))"   # paste the result into JWT_SECRET
npm install
npm run db:setup              # creates the tables and adds the demo data
npm start                     # → "Event Kiosk API listening on port 4000"
```

Setting up for a real event? See [Going live with real data](#going-live-with-real-data) below.
Check it's alive: open `http://localhost:4000/api/health` in a browser.

### 3. The app

Open the `android/` folder in Android Studio and press **Run**. You can also build it from the terminal:

```bash
cd android
./gradlew assembleDebug        # the APK ends up in app/build/outputs/apk/debug/
```

There's a ready-made APK on the [Releases page](../../releases) too.

## Pointing the app at your server

The app needs to know where the server is. Tap **Server settings** at the bottom of the first screen.

- **Android emulator on the same computer:** use `http://10.0.2.2:4000`. (Since v1.3.2 the built-in default is Dave's ngrok link, so type this in Server settings if you use the emulator.)
  (`10.0.2.2` is how the emulator says "the computer I'm running on".)
- **A real phone:** put the phone and the computer on the **same Wi-Fi**. Find the computer's address
  (Windows: `ipconfig`, Mac/Linux: `ip addr` or System Settings → Wi-Fi). It looks like `192.168.1.23`.
  Then enter `http://192.168.1.23:4000`.
  If it won't connect, your computer's firewall is probably blocking port 4000. Allow it.
- **A phone somewhere else (your client):** use your Cloudflare tunnel link, like `https://some-random-words.trycloudflare.com`.
  See [Letting your client use it from anywhere](#letting-your-client-use-it-from-anywhere-cloudflare-tunnel).

The app remembers the address, so you only do this once per phone (unless your quick-tunnel link changes).
If you built the APK with your own `kioskServerUrl`, the dialog also shows **Use the built-in address** to go back to it.

## Going live with real data

The demo data is great for trying things out. For a real event you want an empty database with just **your** admin account.
These steps work on Windows (use **Command Prompt** or **PowerShell**). Mac and Linux are the same, except you use `cp` instead of `copy`.

1. **Open the backend folder** in a terminal:
   ```
   cd event-kiosk-app\backend
   ```
2. **Make your settings file** (skip this if you already have `.env`):
   ```
   copy .env.example .env
   notepad .env
   ```
3. In Notepad, fill in `DB_PASSWORD` and a long random `JWT_SECRET`, and set `NODE_ENV=production`.
   You can also fill in `ADMIN_NAME`, `ADMIN_EMAIL` and `ADMIN_PASSWORD`. If you leave them empty, you'll be asked in the
   terminal. While you type the password you'll see a `*` for each key, never the password itself. Save and close.
4. **Install and set up:**
   ```
   npm install
   npm run db:setup:clean
   ```
   You'll see `Clean database "event_kiosk" is ready. Main admin (owner) account: you@example.com`.
   (Already set up with version 1.0? Don't run this. Use `npm run db:migrate` instead, see [Updating your PC](#updating-your-pc-from-version-10).)
5. **Start the server:** `npm start`. Sign in to the app with your admin email and password, then add your event,
   guests, menu and staff from the admin screens. Each guest gets their own random invite code.
6. If you put `ADMIN_PASSWORD` in `.env`, **delete that line now**. The account is already made.

**Rules and safety:**
- The admin password must be **at least 10 characters with letters and numbers**. Weak ones are refused and nothing changes.
  The password is stored only as a bcrypt hash and is never printed.
- If the database **already has data**, the command stops and changes nothing. That protects a live event from being wiped by mistake.
  To really delete everything and start over, run `npm run db:setup:clean -- --force`. It prints a warning
  and gives you 5 seconds to press **Ctrl+C** to cancel.
- `npm run db:setup` (no `:clean`) still loads the demo data. **Don't run it on your real database.** It wipes the tables.

## Adding a Nigerian menu and sample events

This adds a big Nigerian menu and 6 upcoming sample events to the database you already have.
It **does not** add guests, invite codes or staff. You add those yourself in the admin app.

```
git pull
cd backend
npm run db:add:nigerian
```

What you get:
- **6 events** (Dec 2026 to Mar 2027, in Abuja, Lagos and Port Harcourt), each with the full menu.
- **122 menu items per event**: 66 dishes (jollof, fried rice, ofada, egusi, afang, banga, oha, pepper soup, suya, asun,
  small chops, moi moi, dodo, chin chin and more) and 56 drinks (zobo, kunu, tiger nut, chapman, juices, smoothies,
  soft drinks, malt, water, beers, palm wine, wines, champagne, spirits, cream liqueur and cocktails).
- **28 drinks are alcoholic.** Their description starts with "Alcoholic (18+)." and the app shows an amber **18+** badge.
- Since 1.3 the menu is in five sections on one page: **Food** (35), **Protein** (13), **Small chops & snacks** (18, desserts
  included), **Soft drinks** (28) and **Alcoholic drinks** (28).

Safe to use:
- Run it as many times as you like. Anything that's already there (same name) is skipped. Nothing is deleted or changed.
- Every item is a normal menu item, so you can switch it off, or add your own, in the admin app's **Menu** tab.
- Your own events are left alone. If you also want the menu on them, run:
  `npm run db:add:nigerian -- --also-my-events`
  It only adds the items an event is missing.

## Staff and admin sign-up (you approve them)

New people don't need you to type their details any more. They make their own account, and you say yes or no.

1. On the first screen they tap **Working at this event?** and then **New to the team? Create an account**.
2. They choose **Staff** or **Admin**, then type their name, email and a password (at least 10 characters, with letters and numbers).
3. They see **"Request sent"**. Their account is **waiting** and can't sign in yet. If they try, the app tells them kindly
   that they're waiting for approval.
4. You (the **main admin**) get a live message right away. A card on your Dashboard says who is waiting.
   Tap it (or the face icon → **Staff**) to see **Waiting for approval**, then tap **Approve** or **Reject**.
5. Once you approve someone, they can sign in straight away. If you reject them, they get a clear "not approved" message.

**Who is the main admin?** It's the admin made by `npm run db:setup:clean` (on your PC, that's you). When you run `npm run db:migrate`
on an older database, the **first admin ever created** becomes the main admin. Only the main admin can:
- see, approve or reject sign-up requests, and
- add another **admin** from the "Add staff" box. (Other admins can still add **staff**.)

Why only one person? Admins can see every guest, invite code and order. If any admin could approve other admins,
one wrong "yes" could let a stranger hand out admin access to more strangers. With one owner, every new account
goes through you. (We can change this later if your client's team grows, for example "admins can approve staff only".)

## Sharing an invite with a guest

After you add a guest in **Guests & codes**, tap **Share invite** next to their name. The phone opens the usual
share menu (WhatsApp, Messages, Drive…). It sends a picture of their invite card (event, date, venue, their name,
table and seat, and the invite code) plus a short message with the https link and an eventkiosk:// backup.

When the guest opens the link:
- If Event Kiosk is already on their phone, it opens, signs them in with their code, and shows **Your Seat**.
  They don't have to type the code.
- If the app isn't installed, they see a friendly web page with their own invite (nobody else's), an
  **Open in Event Kiosk** button, and a note to ask you for the app. Once they install it, they can come back
  and tap the button.

The message also includes an `eventkiosk://invite?code=...` link. If they already have the app, that one opens it
directly — handy because a free ngrok link may first show a "Visit Site" warning in the browser.

Only admins share invites. (Since 1.3 the guest's own screen no longer has a share card.)

**Why the link uses the invite code (not a second token):** the code is already a secret (hundreds of billions of
possibilities) and is already printed on the card. The link is the digital version of that card. When you tap
**New code**, the old card and the old link stop working together. A second token would need its own reset and
wouldn't really be safer, because anyone with the share link can still sign in as that guest — that's the point.

**On your PC after you pull this update:**

```
git pull
```

Restart the server (stop it, then in `backend` run `npm start`). You can optionally add these to `backend\.env`:

```
PUBLIC_BASE_URL=https://waneta-baddish-bebe.ngrok-free.dev
APK_DOWNLOAD_URL=
```

`PUBLIC_BASE_URL` is optional. If you leave it empty, the page uses the address the guest already opened (your ngrok
or Cloudflare link). `APK_DOWNLOAD_URL` is a public link to your APK, if you have one (for example a Drive link).
The GitHub release is private, so don't point this at GitHub unless the APK is somewhere public. Leave it empty to
keep the "ask your host for the app" note.

Then press **▶** in Android Studio (or build a new APK) and install it. The share button and "open from a link"
need this new app; the v1.1.0 APK doesn't have them. You don't need a new database table or `db:migrate`.

To turn on Android App Links (so `https://your-server/invite/...` opens the app without a chooser), you need a
stable https domain, the APK's signing-certificate fingerprint in `ANDROID_CERT_SHA256`, and a rebuilt app.
Until then, the `eventkiosk://` link and the orange button still work.

## Version 1.3.2 (default server address)

- **The app's built-in default server address is now always `https://waneta-baddish-bebe.ngrok-free.dev`.**
  It's set in `android/gradle.properties` (`kioskServerUrl`), and the build uses the same address if that line is empty.
- **Phones that saved the old default are moved over.** If a phone saved `http://10.0.2.2:4000` (the Android emulator
  address, with or without a "/" at the end), the app replaces it with the ngrok link the next time it starts and saves
  the ngrok link. If you typed a different address on purpose, like a Wi-Fi address, the app keeps it.
  To go back to the ngrok link, open **Server settings** and tap **Use the built-in address (https://waneta-baddish-bebe.ngrok-free.dev)**.
- The first screen shows "Server settings · App 1.3.2".

On your PC: `git pull`, then build and install the new app (1.3.2). The server didn't change, so no `npm install`,
no `db:migrate` and no restart are needed.

## Version 1.3.1 (fixes from the second phone test)

- **Staying signed in is sturdier.** If the phone's Keystore won't lock the saved sign-in, the app keeps it in its own
  private file instead of dropping it. Web pages from ngrok or a proxy, server restarts and no Wi-Fi never sign you out
  any more. Only our own server saying "your session ended" does.
- **The pink complaint banner updates live** when a complaint is made or sorted. Dashboard rows show "Sorted by Name".
- **Which version am I on?** The first screen shows "Server settings · App 1.3.1", and the admin dashboard shows
  "Event Kiosk app 1.3.1" at the bottom. You can also check in Android Settings → Apps → Event Kiosk (version at the bottom).

On your PC: `git pull`, then build and install the new app (1.3.1). The server didn't change, so no `npm install`,
no `db:migrate` and no restart are needed. Sign in once on the new app, then leave and reopen it to check.

## What's new in 1.3, and updating your PC

1.3 fixes the things you found testing on your phone:

- **You stay signed in.** Guests, staff and admins stay signed in after leaving the app, or even if the phone kills it,
  until they tap **Sign out**. Each time the app opens it checks with the server and gets a fresh 30-day sign-in.
  If the server says no (suspended, deleted, new invite code), the app signs out and says why. No Wi-Fi doesn't sign you out.
- **The menu has five sections** on one page: Food, Protein, Small chops & snacks, Soft drinks and Alcoholic drinks,
  with chips at the top to jump to each one.
- **Every new event starts with the default menu** (the 122-item Nigerian menu, all switched on). Switch off what you
  don't have in the **Menu** tab, and guests only see what's on. When you add a dish, you can also put it on the default
  menu for future events. An event with an empty menu has an **Add the default menu** button.
- **Real calendar** for the event date.
- **Admin controls**, saved to the database straight away: suspend, bring back or delete a staff account; delete an order,
  a guest or an event; and (main admin only) make an admin regular staff. Admins can't touch the main admin or
  themselves, only the main admin can act on another admin, and the last admin can never be removed.
  Deleting an event removes its guests, orders and menu. Deleting a guest removes their orders. Deleting a staff account
  keeps their orders, and Activity still shows their name.
- **Resolved orders stay on the guest's page.** The guest can say what went wrong, the staff member who resolved it sees
  the complaint at the top of Live orders, fixes it and taps **I've sorted it**. The guest sees that live.
- **Activity** (Dashboard → **See all**) shows who took and who resolved each order. Orders resolved before 1.3 say "Not recorded".
- The guest's seat page no longer has the "Your seat" heading or the share card.

**On your PC, once:**

```
cd C:\Users\USER\StudioProjects\event-kiosk-app
git pull
cd backend
npm install
npm run db:migrate
```

`db:migrate` keeps all your data. It adds the new order columns, splits your menus into the five sections, saves the
default menu, and gives any event with an empty menu (like one you made yourself) the default menu. Running it again
just says `Database is already up to date`.

Then open `backend\.env` in Notepad. If it has `JWT_EXPIRES_IN=8h`, change it to `JWT_EXPIRES_IN=30d` (or delete the line).
Stop the server (Ctrl+C) and start it again with `npm start`. Then build and install the new app (version 1.3.0) from
Android Studio. Everyone signs in one more time, and after that they stay signed in.

## Updating your PC from version 1.0

You already have the app running with your own admin account. Your data stays. Do this once:

```
cd C:\Users\USER\StudioProjects\event-kiosk-app
git pull
cd backend
npm install
npm run db:migrate
```

`db:migrate` adds two new columns to the staff table. Everyone who already exists stays approved, and your admin becomes the
main admin. You'll see `Migration: made you@example.com the main admin (owner)`. Running it again is harmless:
it just says `Database is already up to date`. Then:

1. Open `backend\.env` in Notepad and make sure it has `TRUST_PROXY=loopback` (change it if it says `TRUST_PROXY=0`).
   You can also add `RATE_LIMIT_SIGNUP_MAX=5`. Look at `.env.example` to see all the settings.
2. Stop the server (Ctrl+C) and start it again with `npm start`.
3. In Android Studio, press **Sync** if it asks, then the green ▶ to put the new app on your phone. Sign out and back in once,
   so the app knows you're the main admin.

## Letting your client use it from anywhere (Cloudflare tunnel)

On Wi-Fi, phones talk to your PC directly. Your client is somewhere else, so your server needs an internet address.
A **Cloudflare tunnel** gives it one for free. Nothing on your router needs changing, and you don't need to open port 4000.
Socket.IO (the live updates) works through it too. We tested that, see [Tests](#tests-what-was-actually-run).

**While people are using the app, your PC, the server window and the tunnel window must all stay on.**
If the PC sleeps or loses internet, the app stops working for everyone outside your Wi-Fi.
(Windows: Settings → System → Power → set "Sleep" to Never while plugged in.)

### Option 1: quick tunnel (free, no account, the link changes every time)

1. **Install cloudflared once.** Open Command Prompt or PowerShell and run:
   ```
   winget install --id Cloudflare.cloudflared
   ```
   Close that window and open a new one, so Windows finds the new program. Check it with `cloudflared --version`.
2. **Start the server** as usual (`cd backend` then `npm start`).
3. **Start the tunnel.** Double-click `scripts\start-tunnel.bat`, or run this in a second window:
   ```
   cloudflared tunnel --url http://127.0.0.1:4000
   ```
4. After a few seconds it prints a box with a link like `https://some-random-words.trycloudflare.com`. **Copy it.**
5. **Wait about 30 seconds** (the new link takes a moment to work everywhere), then on each phone open the app and go to
   **Server settings** → paste the link → **Save**. You can type it without `https://`, and the app adds it.
6. Check it from any browser: open `https://your-link.trycloudflare.com/api/health`. It should say `{"ok":true,"db":"connected"}`.

⚠️ **Every time you close and restart the tunnel, you get a new link.** You then have to send the new link to your client,
and they type it in Server settings again. That's fine for testing. For a real event, use Option 2.

### Option 2: a link that never changes (free tunnel, needs a Cloudflare account and a domain)

You need a free Cloudflare account and a domain name added to it (a domain costs money, usually about $10 a year).
Do this once:

```
cloudflared tunnel login
cloudflared tunnel create event-kiosk
cloudflared tunnel route dns event-kiosk kiosk.yourdomain.com
```

- `login` opens your browser. Pick your domain.
- `create` prints an ID and makes a file called `<ID>.json` in `C:\Users\USER\.cloudflared\`.

Then make a file `C:\Users\USER\.cloudflared\config.yml` in Notepad (put in your own ID and domain):

```yaml
tunnel: event-kiosk
credentials-file: C:\Users\USER\.cloudflared\<ID>.json
ingress:
  - hostname: kiosk.yourdomain.com
    service: http://127.0.0.1:4000
  - service: http_status:404
```

After that, start it any time by double-clicking `scripts\start-named-tunnel.bat`. The link is always
`https://kiosk.yourdomain.com`, so you can build it into the app (see the next section) and your client never has to type it.
(Optional: `cloudflared service install` makes it start by itself when Windows starts.)

### Safety settings for going online

Put these in `backend\.env` once the server is on the internet:

| Setting | Why |
|---|---|
| `NODE_ENV=production` | The server refuses to start with a weak `JWT_SECRET` and hides error details. |
| `TRUST_PROXY=loopback` | The tunnel runs on your PC. This tells the server to read the visitor's real IP from it, so the brute-force limits apply to each person separately. It only believes this PC, so nobody can fake their IP. |
| `HOST=127.0.0.1` | Optional. Then the server can only be reached through the tunnel, not straight over your Wi-Fi. Leave it as `0.0.0.0` if phones on your Wi-Fi should still connect directly. |

Logins, invite codes and sign-ups all have their own limits, and passwords are only ever sent over the tunnel's https.

## Making an APK for your client

An APK is the install file for Android. You send it to your client (WhatsApp, Google Drive, email) and they tap it to install.

**The server the app opens with.** Since v1.3.2 the last line of `android\gradle.properties` is Dave's ngrok link, `kioskServerUrl=https://waneta-baddish-bebe.ngrok-free.dev`. Keep it as it is unless the link changes; if it does, change the last line, for example:

```
kioskServerUrl=https://kiosk.yourdomain.com
```

(With a quick tunnel the link changes each time, so you can leave this alone and your client types the link in **Server settings** instead.)
Each new APK you send needs a bigger `versionCode` in `android\app\build.gradle.kts` (2, then 3, then 4...), or phones won't update.

**Easy way (debug APK, fine for testing):** in Android Studio pick **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
When it's done, click **locate**. The file is `android\app\build\outputs\apk\debug\app-debug.apk`.

**Proper way (signed release APK, for real use):**
1. **Build → Generate Signed App Bundle or APK…** → choose **APK** → Next.
2. Under *Key store path* click **Create new…**. Save it somewhere safe **outside** the project folder, choose a password,
   and fill in your name. **Back this file up and don't lose the password.** You need the same key for every future update.
3. Next → choose **release** → **Create**.
4. The file is `android\app\release\app-release.apk`. Send that one.

**On your client's phone:** open the APK. Android asks to allow installs from that app (WhatsApp, Files, Chrome…).
Tap **Settings → Allow**, go back, and tap **Install**. Google Play Protect may warn that it's from an unknown developer.
That's normal for apps outside the Play Store. Tap **Install anyway**.

If a phone already has the app built from another computer (or with a different key), Android says the app "conflicts" with it.
Uninstall the old one first, then install the new APK.

## Troubleshooting the database

**"Server requested authentication using caching_sha2_password, which needs the server's RSA public key..."**
MySQL 8 wants to send your password using its public key, and the driver won't fetch that key over an unencrypted
connection unless you allow it. When `DB_HOST` is `localhost` or `127.0.0.1`, the app now allows it automatically,
so update to the latest code and try again. Still stuck, or is your database on another computer? Pick one:
- Database on the **same computer**: put `DB_ALLOW_PUBLIC_KEY_RETRIEVAL=true` in `.env`.
- Database on **another computer**: use TLS. Put `DB_SSL=true` in `.env`, and if MySQL uses its own self-made certificate,
  also put `DB_SSL_CA=C:\path\to\ca.pem` (MySQL keeps `ca.pem` in its data folder,
  e.g. `C:\ProgramData\MySQL\MySQL Server 8.0\Data\ca.pem`).
- Old-style workaround (only if nothing else works): switch that MySQL user to the older login method. Run this in MySQL
  Workbench or the MySQL command line:
  ```sql
  ALTER USER 'kiosk'@'localhost' IDENTIFIED WITH mysql_native_password BY 'your-password';
  ```
  This method is older and weaker, and MySQL 8.4+ turns it off, so prefer the options above.

**"Access denied for user 'kiosk'@'localhost'"**
`.env` says `DB_USER=kiosk`, but that MySQL user doesn't exist yet (or its password is different). Either:
- use your MySQL root account: set `DB_USER=root` and `DB_PASSWORD=` your root password (fine on your own PC), **or**
- better for a real event, create a dedicated user that can only touch this app's database. Sign in to MySQL as root
  (MySQL Workbench, or `mysql -u root -p` in the terminal) and run:
  ```sql
  CREATE DATABASE IF NOT EXISTS event_kiosk;
  CREATE USER 'kiosk'@'localhost' IDENTIFIED BY 'pick-a-strong-password';
  GRANT ALL PRIVILEGES ON event_kiosk.* TO 'kiosk'@'localhost';
  FLUSH PRIVILEGES;
  ```
  Then put `DB_USER=kiosk` and `DB_PASSWORD=pick-a-strong-password` in `.env`.

**"Unknown database 'event_kiosk'"**: update to the latest code. `npm run db:setup` and `npm run db:setup:clean` now create
the database for you if it's missing. (`DB_NAME` may only use letters, numbers and `_`.) Your MySQL user needs permission
to create it. root has it, and so does the `kiosk` user made with the SQL above.

## Demo logins

| Who | Sign in with |
|---|---|
| Guest: Ada Johnson (Table 4, Seat 3) | invite code `RVPB-XQMT` |
| Guest: Emeka Obi (Table 4, Seat 4) | invite code `DSJE-8WM4` |
| Guest: Funmi / Chidi (same wedding) | `W4CP-WQZZ` / `R7H2-DJHE` |
| Guest: Zainab (Okafor 50th) | `7FRP-HXRQ` |
| Staff: Kemi Okon | `staff@kiosk.test` / `Staff@Kiosk2026` |
| Staff: Tunde | `tunde@kiosk.test` / `Staff@Kiosk2026` |
| Admin (main admin, approves sign-ups) | `admin@kiosk.test` / `Admin@Kiosk2026` |

Codes don't care about capital letters. ⚠️ **These are demo passwords. Change them before a real event.**
Admins can add new staff from the Staff screen (the face icon on the dashboard), or people can sign up and wait for the main admin to approve them. New guests get a fresh random code.

## How live updates work

When the app signs in, it opens a **Socket.IO** connection to the server. Think of it as a phone line that stays open.
The server checks the sign-in token before it lets anyone connect.

- Staff and admins join a "staff" room. When a guest places an order, the server shouts `order:new` into that room,
  and the order pops up on every staff phone right away.
- Each guest has their own private room. When staff take or resolve an order, the server sends `order:updated`
  only to that guest, so their status screen changes by itself.
- When an admin switches a menu item off (say the water runs out), `menu:changed` greys it out on guests' menus.
- When someone signs up, `account:new` goes **only to the main admin** (their own private "owner" room), so the request
  appears on their phone right away. Other admins and staff never get it.
- Since 1.3: a guest's complaint reaches staff as `order:updated`, and the "sorted" reply goes back to the guest the same way.
  Deleted orders disappear with `orders:removed`. When an admin suspends, deletes or downgrades someone, or gives a guest a
  new code, the server sends `session:ended` (or `session:changed` for a downgrade) to that person's phone and closes
  their connection, so the change takes effect at once.

If the connection drops (bad Wi-Fi), the app reconnects on its own and reloads, so nothing is missed.
The little green dot that says "Live" tells you it's connected.

## Tests (what was actually run)

All of these were run on a Linux build machine on 1 Dec 2026 (and again for 1.3 on 3 Dec 2026), against a real database and a real running server:

| What | Command | Result |
|---|---|---|
| **1.3** server API tests | `cd backend && npm test` | **91 passed, 0 failed** on MariaDB 11.8 **and** on MySQL 8.0.46 (11 new 1.3 tests, plus a 1.2 → 1.3 migration test) |
| **1.3** `db:migrate` on a real 1.2 database | the 1.2 code's `db:setup` + `db:add:nigerian`, an event with an empty menu, then the new `npm run db:migrate` twice (MariaDB and MySQL 8.0.46) | ✅ 739 items split into the five sections, empty event got 122 items, second run "already up to date" |
| **1.3** package audit | `npm audit` | **0 vulnerabilities** (after pinning `ws` to 8.23.1, see Errors #45) |
| **1.3** app unit + UI tests | `./gradlew testDebugUnitTest` | **40 passed, 0 failed** (includes staying signed in after a restart, sign-out, tampered saves, and the five menu sections) |
| **1.3** app lint | `./gradlew lintDebug` | **No issues found** |
| **1.3** app + real server, end to end | `scripts/e2e-android.sh` | **9 passed, 0 failed** (adds: complain and get it sorted live, resolved order stays, Activity shows the resolver, new event gets the default menu and can be deleted, sign-in survives the app being killed) |
| **1.3** build the APK | `./gradlew assembleDebug` | ✅ version 1.3.0 (versionCode 4), about 11.5 MB |
| Server API tests | `cd backend && npm test` | **79 passed, 0 failed** on MariaDB 11.8 **and** on MySQL 8.0.46 (9 invite page, 2 Nigerian menu, 19 API, 10 clean-setup, 4 database-settings, 4 live-update, 14 security, 10 sign-up/approval, 4 sign-up limits & proxy, 3 migration) |
| Package security audit | `npm audit` | **0 vulnerabilities** |
| App unit + UI tests | `./gradlew testDebugUnitTest` | **30 passed, 0 failed** (includes invite-link parsing, auto sign-in to Your Seat, and a rendered invite card) |
| App lint | `./gradlew lintDebug` | **0 errors, 0 warnings** |
| App + real server, end to end | `scripts/e2e-android.sh` | **6 passed, 0 failed** (guest, staff, admin, sign-up, approval, and open-from-invite-link journeys; 24 screenshots) |
| Build the APK | `./gradlew assembleDebug` | ✅ version 1.1.0, about 11.4 MB |
| Through a real Cloudflare quick tunnel | `cloudflared tunnel --url http://127.0.0.1:4100` on the build machine | ✅ health check, wrong password → "Invalid login", owner login, live Socket.IO over **websocket** and **long-polling**, sign-up → live `account:new` → "waiting for approval" → approve → sign in. The server saw each visitor's real IP, and a faked `X-Forwarded-For` was ignored. |
| `db:add:nigerian` on a clean-setup database | run twice on MySQL 8.0.46, then `--also-my-events` twice | ✅ 6 events + 732 items first time, 0 the second time; own event got only its missing items; no guests or staff added; the menu showed and took an order through the API |
| Public invite page `GET /invite/:code` | valid code, unknown/bad code (same generic 404), HTML escaping, rate limit, on MariaDB and MySQL 8 | ✅ |
| `db:migrate` on a real 1.0 database | old `db:setup:clean`, then the new `npm run db:migrate` twice (MySQL 8.0.46) | ✅ columns added, admin became owner, second run "already up to date" |

The end-to-end tests drive the real app screens (on the computer, with Robolectric) while they talk to the real server.
They check things like this: a guest orders 2 Jollof + 1 Chapman, staff take it from "another phone",
and the guest's screen changes to "On its way to you" and then "Enjoy your meal! 🎉" with nobody tapping anything.

**What was NOT tested:**
- It was never run on a real phone or the Android emulator. The build machine can't run a virtual phone
  (its kernel crashed when we tried). Please give it a spin on a real device.
- `docker-compose.yml` was never run (no Docker on the build machine).
- The backend tests and both setup commands were also run on real MySQL 8.0.46 (Linux). MySQL on Windows itself wasn't tested.
- The APK is a debug build. It isn't signed for the Play Store.
- The Windows tunnel scripts (`start-tunnel.bat`, `start-named-tunnel.bat`) were written for Windows but couldn't be run
  on the Linux build machine. The `cloudflared` command inside them was tested on Linux.
- The permanent named tunnel (Option 2) wasn't tested, because it needs your Cloudflare account and domain.
- The new sign-up and approval screens were tested with Robolectric (see screenshots 18–23), not yet on a real phone.
- `db:add:nigerian` wasn't run on your Windows database. It was run on a fresh clean-setup database on the build machine.
- The big menu screens were tested with Robolectric only, not on a real phone.
- Share invite, the invite card, and opening a link to auto sign-in were tested with Robolectric and a real local server, not on a real phone or through WhatsApp.
- The ngrok "Visit Site" interstitial and Android App Links (assetlinks + a real signing certificate) were not tested end-to-end on a phone.
- 1.3 was tested with Robolectric and a real local server, not on your Infinix. The Android Keystore lock can't run in
  Robolectric, so the "stay signed in" tests use a stand-in lock. Please check on the phone: sign in, swipe the app away, open it again.
- The calendar date picker was only checked by building it and by the date-conversion test. Tap through it once on the phone.
- `APK_DOWNLOAD_URL` was tested as empty (the "ask your host" note). A real public APK link wasn't set, because the GitHub release is private.

## About the comments

Every line of our own code (Kotlin, JavaScript, SQL, Gradle files, shell and Docker files, Android XML) has a plain-English
comment, so you can learn from it. Files we didn't write don't have them: the Gradle wrapper (`gradlew`, `gradle/wrapper/`),
`node_modules/`, `package-lock.json`, and the Inter font files.

## Fonts

The app uses [Inter](https://rsms.me/inter/) by Rasmus Andersson, under the SIL Open Font License
(see `android/INTER_FONT_LICENSE.txt`).
