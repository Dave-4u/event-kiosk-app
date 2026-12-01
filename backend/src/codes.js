// codes.js — makes random invite codes that are very hard to guess.

const crypto = require('crypto'); // Node's secure random number maker

// Letters and digits that are easy to read (no 0/O or 1/I/L, which people mix up)
const ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'; // 31 easy-to-read characters

function randomCode() { // gives something like "K7QM-4XPA"
  let out = ''; // the code we are building
  for (let i = 0; i < 8; i++) { // 8 random characters
    if (i === 4) out += '-'; // a dash in the middle makes it easier to read out loud
    out += ALPHABET[crypto.randomInt(ALPHABET.length)]; // pick one character using secure randomness
  } // end of loop
  return out; // 31^8 = about 850 billion possible codes
} // end of randomCode

async function uniqueCode(pool) { // makes a code that no other guest already has
  for (let i = 0; i < 10; i++) { // try up to 10 times (a clash is extremely unlikely)
    const code = randomCode(); // a fresh random code
    const [rows] = await pool.query('SELECT id FROM guests WHERE invite_code = ?', [code]); // is it taken?
    if (rows.length === 0) return code; // free: use it
  } // end of loop
  throw new Error('Could not make a unique invite code'); // practically never happens
} // end of uniqueCode

module.exports = { randomCode, uniqueCode, ALPHABET }; // share the helpers
