// Pure record logic, no DOM. Loaded by the page and by test.js.
const GESTATION_DAYS = 283;
const TYPES = ['Cow', 'Heifer', 'Bull', 'Steer', 'Calf'];

function today() {
  const d = new Date();
  return new Date(d - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}
function addDays(date, n) {
  const d = new Date(date + 'T00:00:00Z');
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}
const newestFirst = (a, b) => b.date.localeCompare(a.date);

// Due date from the latest breeding that no later calving or "open" check has closed.
function dueDate(animal) {
  const ev = [...animal.events].sort(newestFirst);
  const bred = ev.find(e => e.kind === 'bred');
  if (!bred) return null;
  const closed = ev.some(e => (e.kind === 'calved' || e.kind === 'open') && e.date >= bred.date);
  return closed ? null : addDays(bred.date, GESTATION_DAYS);
}

// Last day of any medicine withdrawal still running, else null.
function holdUntil(animal, now) {
  const ends = animal.events
    .filter(e => e.kind === 'treated' && e.holdDays > 0)
    .map(e => addDays(e.date, e.holdDays))
    .filter(d => d >= now)
    .sort();
  return ends.pop() || null;
}

function tagTaken(animals, tag, exceptId) {
  const t = tag.trim().toLowerCase();
  return animals.some(a => a.id !== exceptId && a.status === 'here' && a.tag.toLowerCase() === t);
}

function validBackup(data) {
  return !!data && Array.isArray(data.animals) && data.animals.every(a =>
    a && typeof a.id === 'string' && typeof a.tag === 'string' && Array.isArray(a.events));
}

function toCSV(animals) {
  const cell = v => {
    let s = String(v ?? '');
    if (/^[=+\-@]/.test(s)) s = "'" + s; // stop spreadsheets running it as a formula
    return '"' + s.replace(/"/g, '""') + '"';
  };
  const rows = [['Tag', 'Name', 'Type', 'Status', 'Born', 'Date', 'Record', 'Details']];
  for (const a of animals) {
    const base = [a.tag, a.name, a.type, a.status, a.born];
    if (!a.events.length) rows.push([...base, '', '', '']);
    for (const e of a.events) {
      const detail = [e.med, e.weight && e.weight + ' lb', e.holdDays && 'hold ' + e.holdDays + ' days', e.price && '$' + e.price, e.note];
      rows.push([...base, e.date, e.kind, detail.filter(Boolean).join('; ')]);
    }
  }
  return rows.map(r => r.map(cell).join(',')).join('\r\n');
}

if (typeof module !== 'undefined') {
  module.exports = { GESTATION_DAYS, TYPES, today, addDays, dueDate, holdUntil, tagTaken, validBackup, toCSV };
}
