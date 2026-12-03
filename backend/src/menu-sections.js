// menu-sections.js — v1.3: the five menu sections Dave asked for, and how an item is put into one.
// Sections, in the order guests see them: Food, Protein, Small chops & snacks, Soft drinks, Alcoholic drinks.
// The database stores the short name (food, protein, small_chops, soft_drink, alcohol) in menu_items.category.

const { FOOD, DRINKS, ALCOHOL_LABEL } = require('../scripts/data/nigerian-menu'); // the Nigerian list, which already says which part each dish is in

const CATEGORIES = ['food', 'protein', 'small_chops', 'soft_drink', 'alcohol']; // every allowed section, in menu order

const key = (name) => String(name || '').trim().toLowerCase(); // "Beef Suya " and "beef suya" count as the same dish

const FROM_LIST = new Map(); // dish name -> section, read from the Nigerian list so nothing is guessed
for (const [name, , section] of FOOD) FROM_LIST.set(key(name), section || 'food'); // dishes: the list's own Protein / Small chops tag, otherwise Food
for (const [name, description] of DRINKS) FROM_LIST.set(key(name), description.startsWith(ALCOHOL_LABEL) ? 'alcohol' : 'soft_drink'); // drinks: the 18+ label decides

function isAlcoholic(description) { // true when a description starts with the "Alcoholic (18+)" label
  return String(description || '').trim().startsWith(ALCOHOL_LABEL.trim()); // trim so a missing space after the dot still counts
} // end of isAlcoholic

// Works out the section for an item that was saved before v1.3 (when there were only "food" and "drink").
function categoryFor(name, description, oldCategory) { // returns one of CATEGORIES
  if (oldCategory !== 'food' && CATEGORIES.includes(oldCategory)) return oldCategory; // already one of the newer sections: keep it ("food" was also a 1.2 value, so it is looked at below)
  const listed = FROM_LIST.get(key(name)); // is it a dish from the Nigerian list?
  if (oldCategory === 'drink') { // an old drink row
    if (listed === 'alcohol' || listed === 'soft_drink') return listed; // the list knows it
    return isAlcoholic(description) ? 'alcohol' : 'soft_drink'; // otherwise the 18+ label decides
  } // end of drink branch
  if (listed && listed !== 'alcohol' && listed !== 'soft_drink') return listed; // a known dish: use the list's section
  if (/small\s*chops/i.test(String(name))) return 'small_chops'; // the demo "Small Chops" plate from seed.sql
  return 'food'; // anything else we can't be sure about stays under Food (the admin can see it there)
} // end of categoryFor

module.exports = { CATEGORIES, categoryFor, isAlcoholic }; // share with migrate, the admin routes and the menu script
