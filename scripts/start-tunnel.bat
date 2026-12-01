@echo off
REM start-tunnel.bat - puts your Event Kiosk server on the internet with a FREE Cloudflare "quick tunnel".
REM Use it AFTER the server is running (open a terminal in the backend folder and run: npm start).
REM Keep this window open the whole time: closing it switches the link off.
REM The link changes every time you run this, so you must put the new link in the app each time.

setlocal & REM keep our settings inside this script only
set "KIOSK_LOCAL=http://127.0.0.1:4000" & REM the server on this PC (change 4000 if you changed PORT in backend\.env)

REM ---- Step 1: is cloudflared installed? ----
where cloudflared >nul 2>nul & REM look for the program; errorlevel becomes 1 if it isn't found
if errorlevel 1 goto :no_cloudflared & REM not installed: jump to the help text at the bottom

REM ---- Step 2: is the Event Kiosk server running and connected to MySQL? ----
curl -s -f -o nul -m 5 "%KIOSK_LOCAL%/api/health" & REM ask the server "are you alive?" (fails if it's off or MySQL is down)
if errorlevel 1 goto :no_server & REM no good answer: jump to the help text at the bottom

REM ---- Step 3: open the tunnel ----
echo. & REM empty line
echo  Opening your tunnel... in a few seconds look for a line like: & REM what to look for
echo      https://some-random-words.trycloudflare.com & REM an example link
echo  That is your link. Wait about 30 seconds, then type it in the app: & REM the new link needs a moment to work everywhere
echo      Event Kiosk ^> Server settings ^> paste the link ^> Save & REM where it goes in the app
echo  Keep this window open. Press Ctrl+C to stop sharing. & REM how to stop
echo. & REM empty line
cloudflared tunnel --no-autoupdate --url %KIOSK_LOCAL% & REM open the tunnel (no self-updating in the middle of an event)
echo The tunnel has stopped. People outside your Wi-Fi can't reach the server now. & REM we get here after Ctrl+C or lost internet
pause & REM wait for a key so the window doesn't vanish
exit /b 0 & REM finished normally

REM ---- Help texts ----
:no_cloudflared
echo cloudflared is not installed yet. & REM explain the problem
echo Install it once with this command, then open a NEW terminal and run this script again: & REM what to do
echo     winget install --id Cloudflare.cloudflared & REM the install command
pause & REM wait for a key so they can read it
exit /b 1 & REM stop with an error

:no_server
echo The Event Kiosk server is not answering on %KIOSK_LOCAL%. & REM explain the problem
echo Open a terminal in the backend folder, run:  npm start & REM what to do
echo and make sure it says "Event Kiosk server is up". Then run this script again. & REM how to know it worked
pause & REM wait for a key so they can read it
exit /b 1 & REM stop with an error
