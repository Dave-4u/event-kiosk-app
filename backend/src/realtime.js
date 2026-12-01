// realtime.js — live updates with Socket.IO.
// Staff and admins join the "staff" room and hear about every order.
// Each guest joins their own room "guest:<id>" and only hears about their own orders.

const { Server } = require('socket.io'); // the Socket.IO server library
const { verifyToken } = require('./auth'); // to check the login token of each connection
const config = require('./config'); // for the allowed browser origins

let io = null; // the Socket.IO server, created in attach()

function attach(httpServer) { // starts Socket.IO on the same server/port as the API
  io = new Server(httpServer, { // create it
    cors: { origin: config.corsOrigins.length ? config.corsOrigins : false }, // browsers only from allowed sites
    maxHttpBufferSize: 10 * 1024, // ignore huge messages (10 KB max) — the app never sends big ones
  }); // end of new Server

  io.use((socket, next) => { // runs once for every new connection, before it is accepted
    try { // the token could be missing, fake or expired
      socket.user = verifyToken(socket.handshake.auth?.token); // the app sends { auth: { token } }
      return next(); // token is good: let them in
    } catch { // bad token
      return next(new Error('unauthorized')); // refuse the connection
    } // end of try/catch
  }); // end of io.use

  io.on('connection', (socket) => { // a phone has connected successfully
    const u = socket.user; // who it is (from the token)
    if (u.role === 'staff' || u.role === 'admin') socket.join('staff'); // staff hear about all orders
    if (u.role === 'admin' && u.owner === true) socket.join('owner'); // only the main admin hears about new sign-up requests
    if (u.role === 'guest') socket.join(`guest:${u.id}`); // a guest only hears about their own
    socket.emit('hello', { role: u.role }); // say hi so the app knows it is connected
  }); // end of connection handler
  return io; // hand it back (used by tests)
} // end of attach

function orderCreated(order) { // call this after a new order is saved
  if (!io) return; // Socket.IO not started (should not happen)
  io.to('staff').emit('order:new', order); // ping every staff phone
  io.to(`guest:${order.guest.id}`).emit('order:updated', order); // and the guest who ordered
} // end of orderCreated

function orderUpdated(order) { // call this after an order changes status
  if (!io) return; // Socket.IO not started
  io.to('staff').emit('order:updated', order); // staff lists update
  io.to(`guest:${order.guest.id}`).emit('order:updated', order); // the guest's status screen updates
} // end of orderUpdated

function menuChanged(item) { // call this after a menu item is added or switched on/off
  if (!io) return; // Socket.IO not started
  io.emit('menu:changed', item); // everyone connected gets the new menu item info
} // end of menuChanged

function accountRequested(account) { // call this after someone signs up (their account is "pending")
  if (!io) return; // Socket.IO not started
  io.to('owner').emit('account:new', account); // only the main admin's phone gets it (name, email, role; never a password)
} // end of accountRequested

function accountUpdated(account) { // call this after the main admin approves or rejects someone
  if (!io) return; // Socket.IO not started
  io.to('owner').emit('account:updated', account); // keeps the list right if the main admin has two phones open
} // end of accountUpdated

module.exports = { attach, orderCreated, orderUpdated, menuChanged, accountRequested, accountUpdated }; // share the functions
