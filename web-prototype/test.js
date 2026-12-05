const test = require('node:test');
const assert = require('node:assert');
const L = require('./logic.js');

const cow = (...events) => ({ id: 'a', tag: '12', name: '', status: 'here', events });

test('due date is 283 days after breeding', () => {
  assert.equal(L.dueDate(cow({ kind: 'bred', date: '2026-01-01' })), '2026-10-11');
});
test('calving or open check clears the due date', () => {
  for (const kind of ['calved', 'open'])
    assert.equal(L.dueDate(cow({ kind: 'bred', date: '2026-01-01' }, { kind, date: '2026-03-01' })), null);
});
test('hold runs through its last day', () => {
  const c = cow({ kind: 'treated', date: '2026-01-01', holdDays: 10 });
  assert.equal(L.holdUntil(c, '2026-01-11'), '2026-01-11');
  assert.equal(L.holdUntil(c, '2026-01-12'), null);
});
test('duplicate tags are caught', () => {
  assert.ok(L.tagTaken([cow()], ' 12 '));
  assert.ok(!L.tagTaken([cow()], '12', 'a'));
});
test('bad backups are refused', () => {
  assert.ok(!L.validBackup({ animals: [{}] }));
  assert.ok(L.validBackup({ animals: [cow()] }));
});
test('csv escapes quotes and formulas', () => {
  const out = L.toCSV([{ ...cow(), name: '=1+1', tag: 'a"b' }]);
  assert.match(out, /"a""b","'=1\+1"/);
});
