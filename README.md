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
| `scripts/` | `e2e-android.sh` runs the full app-plus-server tests. |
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

- **Android emulator on the same computer:** use `http://10.0.2.2:4000`. This is the default.
  (`10.0.2.2` is how the emulator says "the computer I'm running on".)
- **A real phone:** put the phone and the computer on the **same Wi-Fi**. Find the computer's address
  (Windows: `ipconfig`, Mac/Linux: `ip addr` or System Settings → Wi-Fi). It looks like `192.168.1.23`.
  Then enter `http://192.168.1.23:4000`.
  If it won't connect, your computer's firewall is probably blocking port 4000. Allow it.

The app remembers the address, so you only do this once per phone.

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
   You'll see `Clean database "event_kiosk" is ready. Admin account: you@example.com`.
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
| Admin | `admin@kiosk.test` / `Admin@Kiosk2026` |

Codes don't care about capital letters. ⚠️ **These are demo passwords. Change them before a real event.**
Admins can add new staff from the Staff screen (the face icon on the dashboard). New guests get a fresh random code.

## How live updates work

When the app signs in, it opens a **Socket.IO** connection to the server. Think of it as a phone line that stays open.
The server checks the sign-in token before it lets anyone connect.

- Staff and admins join a "staff" room. When a guest places an order, the server shouts `order:new` into that room,
  and the order pops up on every staff phone right away.
- Each guest has their own private room. When staff take or resolve an order, the server sends `order:updated`
  only to that guest, so their status screen changes by itself.
- When an admin switches a menu item off (say the water runs out), `menu:changed` greys it out on guests' menus.

If the connection drops (bad Wi-Fi), the app reconnects on its own and reloads, so nothing is missed.
The little green dot that says "Live" tells you it's connected.

## Tests (what was actually run)

All of these were run on a Linux build machine on 1 Dec 2026, against a real MariaDB database and a real running server:

| What | Command | Result |
|---|---|---|
| Server API tests | `cd backend && npm test` | **51 passed, 0 failed** on MariaDB 11.8 **and** on MySQL 8.0.46 (19 API, 10 clean-setup, 4 database-settings, 4 live-update, 14 security) |
| Package security audit | `npm audit` | **0 vulnerabilities** |
| App unit + UI tests | `./gradlew testDebugUnitTest` | **15 passed, 0 failed** |
| App lint | `./gradlew lintDebug` | **0 errors, 0 warnings** |
| App + real server, end to end | `scripts/e2e-android.sh` | **3 passed, 0 failed** (guest, staff, admin journeys; 17 screenshots) |
| Build the APK | `./gradlew assembleDebug` | ✅ about 11.4 MB |

The end-to-end tests drive the real app screens (on the computer, with Robolectric) while they talk to the real server.
They check things like this: a guest orders 2 Jollof + 1 Chapman, staff take it from "another phone",
and the guest's screen changes to "On its way to you" and then "Enjoy your meal! 🎉" with nobody tapping anything.

**What was NOT tested:**
- It was never run on a real phone or the Android emulator. The build machine can't run a virtual phone
  (its kernel crashed when we tried). Please give it a spin on a real device.
- `docker-compose.yml` was never run (no Docker on the build machine).
- The backend tests and both setup commands were also run on real MySQL 8.0.46 (Linux). MySQL on Windows itself wasn't tested.
- The APK is a debug build. It isn't signed for the Play Store.

## About the comments

Every line of our own code (Kotlin, JavaScript, SQL, Gradle files, shell and Docker files, Android XML) has a plain-English
comment, so you can learn from it. Files we didn't write don't have them: the Gradle wrapper (`gradlew`, `gradle/wrapper/`),
`node_modules/`, `package-lock.json`, and the Inter font files.

## Fonts

The app uses [Inter](https://rsms.me/inter/) by Rasmus Andersson, under the SIL Open Font License
(see `android/INTER_FONT_LICENSE.txt`).
