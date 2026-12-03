// validate.js — checks incoming data with "zod" before any route uses it.

const { z } = require('zod'); // zod describes what valid data looks like
const { passwordProblem } = require('./passwords'); // the shared strong-password rule
const { CATEGORIES } = require('./menu-sections'); // v1.3: the five menu sections

function validate(schema, where = 'body') { // middleware maker: validate(schema) checks req.body
  return (req, res, next) => { // the actual middleware
    const result = schema.safeParse(req[where] ?? {}); // check the data without throwing
    if (!result.success) { // something is wrong with what was sent
      const first = result.error.issues[0]; // we show only the first problem, in plain words
      return res.status(400).json({ error: first?.message || 'Some details are missing or wrong.' }); // 400 = bad request
    } // end of failure branch
    req.valid = result.data; // the cleaned-up data (trimmed, numbers turned into numbers)
    return next(); // all good, carry on
  }; // end of middleware
} // end of validate

const text = (max, msg) => z.string({ error: msg }).trim().min(1, msg).max(max, `Please keep it under ${max} characters.`); // non-empty text
const id = (msg) => z.coerce.number({ error: msg }).int(msg).positive(msg); // a whole number above 0

const schemas = { // every shape of data the API accepts
  guestLogin: z.object({ code: z.string({ error: 'Please type the code on your invite card.' }).trim().min(1, 'Please type the code on your invite card.').max(20, 'That code is too long.') }), // invite code
  staffLogin: z.object({ // email + password
    email: z.string({ error: 'Please enter your email and password.' }).trim().toLowerCase().min(1, 'Please enter your email and password.').max(160, 'Invalid login'), // email
    password: z.string({ error: 'Please enter your email and password.' }).min(1, 'Please enter your email and password.').max(200, 'Invalid login'), // password
  }), // end of staffLogin
  order: z.object({ // what a guest sends when ordering
    note: z.string().max(255, 'Please keep the note short.').optional().default(''), // optional note for the kitchen
    items: z.array(z.object({ // the list of things they want
      menuItemId: id('Something in your tray looks wrong.'), // which menu item
      qty: z.coerce.number().int().min(1, 'Quantity must be at least 1.').max(20, "That's a lot! Please keep each item to 20 or less."), // how many
    }), { error: 'Your tray is empty. Pick something from the menu first.' }).min(1, 'Your tray is empty. Pick something from the menu first.').max(30, 'That is too many different items in one order.'), // 1 to 30 lines
  }), // end of order
  event: z.object({ // a new event
    name: text(120, 'Give the event a name.'), // event name
    venue: z.string().trim().max(160).optional().default(''), // venue (optional)
    date: z.string({ error: 'Date should look like 2026-12-24.' }).regex(/^\d{4}-\d{2}-\d{2}$/, 'Date should look like 2026-12-24.'), // YYYY-MM-DD
  }), // end of event
  guest: z.object({ // a new guest
    name: text(120, "What's the guest's name?"), // full name
    eventId: id('Pick an event for this guest.'), // which event
    table: id('Table and seat should be numbers above 0.'), // table number
    seat: id('Table and seat should be numbers above 0.'), // seat number
  }), // end of guest
  menuItem: z.object({ // a new dish or drink
    name: text(120, 'Give the dish a name.'), // dish name
    description: z.string().trim().max(255).optional().default(''), // short description
    // v1.3: one of the five sections. "drink" from an older app still works and means Soft drinks
    category: z.preprocess((v) => (v === 'drink' ? 'soft_drink' : v), z.enum(CATEGORIES, { error: 'Pick a menu section.' })).optional().default('food'), // the section
    eventId: id('Pick an event for this item.'), // which event's menu
    addToDefaults: z.boolean().optional().default(false), // v1.3: also put it on the default menu for future events
  }), // end of menuItem
  complaint: z.object({ // v1.3: a guest saying a resolved order wasn't right
    message: text(255, 'Tell us what went wrong.'), // what happened, in their words (1 to 255 characters)
  }).strict('Some details were not expected.'), // nothing else accepted
  availability: z.object({ available: z.boolean({ error: 'Say if the item is available (true/false).' }) }), // on/off switch
  staff: z.object({ // a new staff member
    name: text(120, "What's their name?"), // name
    email: z.string().trim().toLowerCase().email("That email doesn't look right.").max(160), // email
    password: z.string().min(8, 'Password should be at least 8 characters.').max(200, 'That password is too long.'), // starting password
    role: z.enum(['staff', 'admin']).optional().default('staff'), // staff unless told otherwise
  }), // end of staff
  signup: z.object({ // someone asking for a staff or admin account
    name: text(120, "What's your name?"), // their name
    email: z.string({ error: 'Please enter your email.' }).trim().toLowerCase().email("That email doesn't look right.").max(160, 'That email is too long.'), // their email
    password: z.string({ error: 'Please choose a password.' }).superRefine((pw, ctx) => { // the same strong rule as the setup script
      const problem = passwordProblem(pw); // what's wrong, or null
      if (problem) ctx.addIssue({ code: 'custom', message: problem }); // report it in plain words
    }), // end of password
    role: z.enum(['staff', 'admin'], { error: 'Choose Staff or Admin.' }), // what they are asking to be (never "owner")
  }).strict('Some details were not expected.'), // refuse extra fields like "status" or "is_owner"
  statusQuery: z.object({ // ?status=...&eventId=... on list pages
    status: z.enum(['received', 'being_handled', 'resolved'], { error: 'Unknown status.' }).optional(), // optional status filter
    eventId: id('Unknown event.').optional(), // optional event filter
  }), // end of statusQuery
  idParam: z.object({ id: id("We couldn't find that.") }), // the :id part of a URL
}; // end of schemas

module.exports = { validate, schemas }; // share the checker and the shapes
