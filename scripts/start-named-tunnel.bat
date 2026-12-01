@echo off
REM start-named-tunnel.bat - starts your PERMANENT Cloudflare tunnel (same link every time).
REM Only use this after the one-time setup in the README ("Option 2: a link that never changes").
REM Keep this window open the whole time: closing it switches the link off.

setlocal & REM keep our settings inside this script only
set "KIOSK_TUNNEL=event-kiosk" & REM the tunnel name from the one-time setup (change it if you used another name)

where cloudflared >nul 2>nul & REM look for the program; errorlevel becomes 1 if it isn't found
if errorlevel 1 goto :no_cloudflared & REM not installed: jump to the help text at the bottom

echo Starting tunnel "%KIOSK_TUNNEL%". Your app link stays the same as last time. & REM tell the person what's happening
echo Keep this window open. Press Ctrl+C to stop. & REM how to stop
cloudflared tunnel --no-autoupdate run %KIOSK_TUNNEL% & REM run it (settings live in %USERPROFILE%\.cloudflared\config.yml)
echo The tunnel has stopped. & REM we get here after Ctrl+C or lost internet
pause & REM wait for a key so the window doesn't vanish
exit /b 0 & REM finished normally

REM ---- Help text ----
:no_cloudflared
echo cloudflared is not installed yet. Install it with:  winget install --id Cloudflare.cloudflared & REM what to do
pause & REM wait for a key so they can read it
exit /b 1 & REM stop with an error
