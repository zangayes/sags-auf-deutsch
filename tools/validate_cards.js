// Checks app/src/main/assets/cards.json. Exit code 1 if anything is wrong.
// Usage: node tools/validate_cards.js [path]
const fs = require('fs');
const path = process.argv[2] || 'app/src/main/assets/cards.json';
let cards;
try { cards = JSON.parse(fs.readFileSync(path, 'utf8')); }
catch (e) { console.error('Invalid JSON:', e.message); process.exit(1); }
const CATS = ['friends', 'errands', 'opinions', 'idioms', 'work', 'mine'];
const ids = new Set(); const byCat = {}; const problems = [];
const wholeWord = (s, w) => {
  let i = s.indexOf(w);
  while (i >= 0) {
    const b = i === 0 ? ' ' : s[i - 1], a = s[i + w.length] || ' ';
    if (!/\p{L}/u.test(b) && !/\p{L}/u.test(a)) return true;
    i = s.indexOf(w, i + 1);
  }
  return false;
};
for (const c of cards) {
  const p = (m) => problems.push(`${c.id || '?'}: ${m}`);
  if (!c.id) p('missing id');
  if (ids.has(c.id)) p('duplicate id');
  ids.add(c.id);
  if (!CATS.includes(c.cat)) p(`unknown cat "${c.cat}"`);
  byCat[c.cat] = (byCat[c.cat] || 0) + 1;
  if (!c.en || !c.en.trim()) p('missing en');
  if (!Array.isArray(c.de) || !c.de.length) p('missing de');
  if (c.gap) {
    if (!wholeWord(c.de[0], c.gap)) p(`gap "${c.gap}" is not a whole word in de[0]`);
    if (!Array.isArray(c.wrong) || c.wrong.length !== 3) p('needs exactly 3 wrong options');
    else if (c.wrong.includes(c.gap)) p('gap word is among the wrong options');
  }
}
console.log(`total ${cards.length}`, byCat);
if (problems.length) { console.error(problems.join('\n')); process.exit(1); }
console.log('OK');
