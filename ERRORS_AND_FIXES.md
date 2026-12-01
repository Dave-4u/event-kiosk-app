# Errors and fixes

Every problem I hit while building and testing Event Kiosk: what happened, why, and what fixed it.
It's here so you can learn from it, and so nobody has to fight the same thing twice.

| # | What happened | Why | Fix |
|---|---|---|---|
| 1 | My earlier backend folder was gone. | The build machine had been refreshed. | Started clean in `event-kiosk-app`. |
| 2 | `java: command not found` | No Java on the machine. | Installed OpenJDK 21. (Debian 13 has no Java 17 package, and the Android build tools work fine with 17+.) |
| 3 | No MySQL. | Not installed. | Installed MariaDB 11.8, which speaks the same language as MySQL. |
| 4 | `npm test` said "Cannot find module …/backend/test". | Node 24's test runner treats a folder name as a file. | The test script now lists `test/*.test.js`. |
| 5 | Downloading the Inter font gave 404. | Google Fonts renamed its files. | Took Inter 4.1 from the official rsms/inter release, with its licence. |
| 6 | Android lint gave 4 warnings. | An unused colour, no monochrome icon, missing backup rules, plain http allowed. | Removed the colour, added a monochrome icon and backup rules, and marked plain http as intentional for local Wi-Fi testing (see SECURITY.md). |
| 7 | The Android emulator never came online. | The machine's kernel crashed inside KVM ("kernel BUG at arch/x86/kvm/x86.c:689"). This cloud machine can't run a virtual phone inside itself. | Stopped the emulator. Ran the real app screens on the computer with Robolectric instead, against the real server. |
| 8 | Screenshots in tests timed out (`ComposeTimeoutException … 2000 ms`). | Compose's screenshot helper waits for a real screen frame, which never comes in Robolectric. | Drew the app window into a picture ourselves (`decorView.draw`). |
| 9 | The admin test waited forever for dashboard numbers (they stayed 0). | Robolectric pauses the main thread, so the "data arrived" step never ran while the test waited. | Added a `waitVm()` helper that lets the main thread run on every check. |
| 10 | An unexpected error (not from the server) could crash the app. | Only server errors were caught. | The app now catches any unexpected error and shows a friendly message. |
| 11 | The SQL-injection test got 429 instead of 401. | Rate-limit counters were shared by every copy of the server in the tests, so an earlier brute-force test had used up the tries. | Each server now gets its own fresh limiters (`createAuthRouter()`). |
| 12 | The "no stack trace" test failed on a correct answer. | It looked for the text "at ", and "That request is too big." contains "at ". | The test now looks for real stack-trace patterns (new line + "at", or ".js:"). |
| 13 | After running a code formatter, some lines had no comment. | The formatter split long lines in two. | Rewrote that file by hand. Lesson: don't auto-format after commenting. |
| 14 | The end-to-end tests had old demo codes and passwords (`ada-4821`, `staff123`). | The security work replaced them with random codes and strong passwords. | Updated the tests to `RVPB-XQMT`, `DSJE-8WM4`, `Staff@Kiosk2026`, `Admin@Kiosk2026`. All 3 pass again. |
| 15 | Lint gave 1 warning and 1 hint after the comments pass: "mipmap-anydpi-v26 folder is unnecessary" and "prefer mutableIntStateOf". | minSdk is already 26, and a plain number state was boxed. | Renamed the folder to `mipmap-anydpi` and used `mutableIntStateOf`. Lint now says "No issues found". |
| 16 | Some lines sat inside long SQL or JSON text, where `//` comments aren't allowed. | You can't put a JavaScript/Kotlin comment inside a string. | Used SQL `--` comments inside SQL text, and split test JSON into pieces with a comment on each. All tests re-run and pass. |
| 17 | Twice, a long command was cut off part-way. | A new instruction arrived while it was running. | Ran long test jobs in the background and checked their results after. |
| 18 | (Clean setup work) Nothing broke, but there was one risk: the clean-setup tests could pick up a real `ADMIN_PASSWORD` from `backend/.env`. | `dotenv` reads `.env` from the folder the command runs in. | The tests run the command from a temporary folder and pass the admin details themselves. A pseudo-terminal check confirmed that the typed password is hidden and never printed. |
| 19 | **Bug found by a Windows user:** in `npm run db:setup:clean`, after `Admin email:` the `Admin password (...)` question never appeared, so the setup looked frozen. | For hidden questions the script printed the prompt itself, then asked readline an empty question with its output muted. On Windows (PowerShell/cmd), readline redraws the line when a question starts, which wiped out the prompt we had just printed. The Linux test terminal didn't redraw it that way, so our earlier check didn't catch it. | Passwords no longer go through readline. A small key reader (`askHidden`) prints the question itself and reads keys one by one in raw mode. It shows one `*` per key, handles Backspace (both the Windows and Mac/Linux codes), Enter (`\r` or `\n`) and Ctrl+C (stops with "Nothing was changed"), and ignores arrow keys and Tab. A new test covers the key handling, and a pseudo-terminal run typed every key one at a time with Windows-style Enter and Backspace: the question showed, stars appeared, the password never appeared, and the admin could sign in. Ctrl+C and mismatched passwords were checked the same way. |

**End state:** backend 44/44, Android unit/UI 15/15, end-to-end 3/3, lint clean, `npm audit` 0 vulnerabilities.
