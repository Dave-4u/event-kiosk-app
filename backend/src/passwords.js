// passwords.js — the ONE strong-password rule, shared by the clean setup and the sign-up page.

function passwordProblem(pw) { // returns what's wrong with a password, or null if it's strong enough
  if (typeof pw !== 'string' || pw.length < 10) return 'The password must be at least 10 characters.'; // too short
  if (pw.length > 200) return 'The password is too long (200 characters max).'; // silly long
  if (!/[A-Za-z]/.test(pw)) return 'The password must contain at least one letter.'; // needs letters
  if (!/[0-9]/.test(pw)) return 'The password must contain at least one number.'; // needs numbers
  return null; // all good
} // end of passwordProblem

module.exports = { passwordProblem }; // share the rule
