// server.js — starts the HTTP API and Socket.IO together on one port.

const http = require('http'); // Node's built-in web server
const config = require('./config'); // settings (port)
const { createApp } = require('./app'); // our Express app
const realtime = require('./realtime'); // live updates

const server = http.createServer(createApp()); // a web server that runs our app
realtime.attach(server); // put Socket.IO on the same server

server.listen(config.port, '0.0.0.0', () => { // listen on every network card, so phones on Wi-Fi can reach it
  console.log(`Event Kiosk server is up on http://localhost:${config.port}`); // happy message
}); // end of listen
