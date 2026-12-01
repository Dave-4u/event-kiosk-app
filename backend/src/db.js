// db.js — one shared pool of MySQL connections for the whole server.

const mysql = require('mysql2/promise'); // the MySQL driver, in its "async/await" flavour
const config = require('./config'); // our settings (host, user, password...)

const pool = mysql.createPool({ // a pool keeps a few connections open and reuses them (faster)
  ...config.db, // host, port, user, password and database name from config.js
  waitForConnections: true, // if all connections are busy, wait instead of failing
  connectionLimit: 10, // never open more than 10 connections at once
  dateStrings: true, // give dates back as plain text like "2026-12-12", easier for the app
  multipleStatements: false, // only one SQL statement per query: blocks a classic SQL-injection trick
}); // end of createPool

module.exports = pool; // let other files use the pool
