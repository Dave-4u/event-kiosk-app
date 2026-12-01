#!/usr/bin/env bash
# Runs the Android end-to-end tests against a real server + database on this computer.
# Needs: MySQL running, backend/.env filled in, Android SDK (ANDROID_HOME) and JDK 17+.
set -euo pipefail # stop at the first error, and treat unset variables as errors
cd "$(dirname "$0")/.." # go to the project's main folder
(cd backend && npm run db:setup) # reset the database to fresh demo data
(cd backend && node src/server.js > /tmp/kiosk-server.log 2>&1 &) # start the server in the background, log to a file
sleep 2 # give the server two seconds to start
trap 'pkill -f "node src/server.js" || true' EXIT # when this script ends, stop the server
cd android # go to the Android project
KIOSK_E2E_URL=http://127.0.0.1:4000 ./gradlew testDebugUnitTest --tests "*EndToEndTest*" # run only the end-to-end tests against our server
echo "Screenshots saved in android/app/build/e2e-screens/" # say where the pictures are
