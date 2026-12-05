const KEY = 'cattlerecords';
const $app = document.getElementById('app');
let db = { animals: [], lastBackup: null };
let broken = false;

try {
  const raw = localStorage.getItem(KEY);
  if (raw) {
    const parsed = JSON.parse(raw);
    if (!validBackup(parsed)) throw new Error('bad data');
    db = parsed;
  }
} catch (e) {
  broken = true; // never save over records we could not read
}

function save() {
  try {
    localStorage.setItem(KEY, JSON.stringify(db));
    return true;
  } catch (e) {
    alert('COULD NOT SAVE. The phone may be full.');
    return false;
  }
}

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
const nice = d => d ? new Date(d + 'T12:00').toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' }) : '';
const find = id => db.animals.find(a => a.id === id);
const go = hash => { location.hash = hash; };

const LOGS = {
  treated: { label: 'Gave medicine', fields: ['med', 'holdDays'] },
  weighed: { label: 'Weighed', fields: ['weight'] },
  bred:    { label: 'Bred', fields: [], only: ['Cow', 'Heifer'] },
  calved:  { label: 'Had a calf', fields: ['calfTag', 'calfSex'], only: ['Cow', 'Heifer'] },
  open:    { label: 'Not pregnant', fields: [], only: ['Cow', 'Heifer'] },
  note:    { label: 'Note', fields: [] },
  sold:    { label: 'Sold', fields: ['price'] },
  died:    { label: 'Died', fields: [] },
};
const PAST = { treated: 'Medicine', weighed: 'Weight', bred: 'Bred', calved: 'Calved', open: 'Not pregnant', note: 'Note', sold: 'Sold', died: 'Died' };

const FIELDS = {
  med: '<label>What medicine?<input name="med" required list="meds"></label>',
  holdDays: '<label>Withdrawal days (from the label)<input name="holdDays" type="number" min="0" inputmode="numeric"></label>',
  weight: '<label>Weight (lb)<input name="weight" type="number" min="1" inputmode="numeric" required></label>',
  calfTag: '<label>Calf tag number<input name="calfTag" required></label>',
  calfSex: '<label>Calf is a<select name="calfSex"><option>Heifer</option><option>Bull</option></select></label>',
  price: '<label>Sale price ($)<input name="price" type="number" min="0" step="0.01" inputmode="decimal"></label>',
};

function header(title, back) {
  return `<header>${back ? `<a class="back" href="${back}">&lsaquo; Back</a>` : ''}<h1>${esc(title)}</h1></header>`;
}

function row(a, extra) {
  return `<a class="row" href="#a/${a.id}"><b>${esc(a.tag)}</b><span>${esc([a.name, a.type, a.status === 'here' ? '' : a.status].filter(Boolean).join(' · '))}${extra ? `<em>${esc(extra)}</em>` : ''}</span></a>`;
}

function home() {
  const now = today();
  const here = db.animals.filter(a => a.status === 'here');
  const due = here.map(a => [a, dueDate(a)]).filter(([, d]) => d && d <= addDays(now, 30)).sort((x, y) => x[1].localeCompare(y[1]));
  const hold = db.animals.map(a => [a, holdUntil(a, now)]).filter(([, d]) => d);
  const stale = db.animals.length && (!db.lastBackup || db.lastBackup < addDays(now, -30));

  $app.innerHTML = header('My Herd') + `
    <a class="btn primary" href="#find">Find a cow</a>
    <a class="btn" href="#new">Add a cow</a>
    ${due.length ? `<h2>Calving soon</h2>${due.map(([a, d]) => row(a, (d < now ? 'Overdue: ' : 'Due ') + nice(d))).join('')}` : ''}
    ${hold.length ? `<h2>Do not sell yet</h2>${hold.map(([a, d]) => row(a, 'Medicine hold through ' + nice(d))).join('')}` : ''}
    <p class="count">${here.length} head on the place</p>
    ${stale ? '<p class="warn">Your records are not backed up.</p>' : ''}
    <a class="btn quiet" href="#backup">Backup</a>`;
}

function findPage() {
  $app.innerHTML = header('Find a cow', '#') + `
    <input id="q" type="search" placeholder="Tag number or name" autocomplete="off">
    <label class="check"><input id="gone" type="checkbox"> Show sold and dead</label>
    <div id="list"></div>`;
  const q = document.getElementById('q');
  const gone = document.getElementById('gone');
  const draw = () => {
    const s = q.value.trim().toLowerCase();
    const hits = db.animals
      .filter(a => (gone.checked || a.status === 'here') && (a.tag + ' ' + a.name).toLowerCase().includes(s))
      .sort((a, b) => a.tag.localeCompare(b.tag, undefined, { numeric: true }));
    document.getElementById('list').innerHTML = hits.map(a => row(a)).join('') || '<p>No cattle found.</p>';
  };
  q.oninput = gone.onchange = draw;
  draw();
  q.focus();
}

function animalForm(a) {
  $app.innerHTML = header(a ? 'Edit' : 'Add a cow', a ? '#a/' + a.id : '#') + `
    <form>
      <label>Tag number<input name="tag" required value="${esc(a?.tag)}"></label>
      <label>Name (if any)<input name="name" value="${esc(a?.name)}"></label>
      <label>Type<select name="type">${TYPES.map(t => `<option ${a?.type === t ? 'selected' : ''}>${t}</option>`).join('')}</select></label>
      <label>Birth date (if known)<input name="born" type="date" max="${today()}" value="${esc(a?.born)}"></label>
      <button class="btn primary">Save</button>
    </form>
    ${a ? '<button class="btn danger" id="del">Delete this animal</button>' : ''}`;
  $app.querySelector('form').onsubmit = ev => {
    ev.preventDefault();
    const f = Object.fromEntries(new FormData(ev.target));
    f.tag = f.tag.trim();
    f.name = f.name.trim();
    if (!f.tag) return alert('Type a tag number.');
    if (tagTaken(db.animals, f.tag, a?.id) && !confirm('Another animal already has tag ' + f.tag + '. Save anyway?')) return;
    const target = a || { id: uid(), status: 'here', events: [] };
    Object.assign(target, f);
    if (!a) db.animals.push(target);
    if (save()) go('#a/' + target.id);
  };
  const del = document.getElementById('del');
  if (del) del.onclick = () => {
    if (!confirm('Delete tag ' + a.tag + ' and all its records? This cannot be undone.')) return;
    db.animals = db.animals.filter(x => x !== a);
    if (save()) go('#');
  };
}

function animalPage(a) {
  const now = today();
  const due = dueDate(a);
  const hold = holdUntil(a, now);
  const mom = a.motherId && find(a.motherId);
  const calves = db.animals.filter(x => x.motherId === a.id);
  const buttons = Object.entries(LOGS)
    .filter(([, l]) => !l.only || l.only.includes(a.type))
    .map(([k, l]) => `<a class="btn" href="#log/${a.id}/${k}">${l.label}</a>`).join('');

  $app.innerHTML = header('Tag ' + a.tag, '#find') + `
    <p class="sub">${esc([a.name, a.type, a.sex, a.born && 'born ' + nice(a.born)].filter(Boolean).join(' · '))}</p>
    ${a.status !== 'here' ? `<p class="warn">${a.status === 'sold' ? 'Sold' : 'Died'}</p>` : ''}
    ${hold ? `<p class="warn">Do not sell. Medicine hold through ${nice(hold)}.</p>` : ''}
    ${due && a.status === 'here' ? `<p class="info">Calf due about ${nice(due)}</p>` : ''}
    ${a.status === 'here' ? `<div class="grid">${buttons}</div>` : ''}
    ${mom ? `<h2>Mother</h2>${row(mom)}` : ''}
    ${calves.length ? `<h2>Calves</h2>${calves.map(c => row(c)).join('')}` : ''}
    <h2>History</h2>
    ${[...a.events].sort(newestFirst).map(e => `
      <div class="event">
        <div><b>${PAST[e.kind] || esc(e.kind)}</b> ${nice(e.date)}<br>
        ${esc([e.med, e.weight && e.weight + ' lb', e.price && '$' + e.price, e.calfTag && 'calf ' + e.calfTag, e.note].filter(Boolean).join(' · '))}</div>
        <button data-del="${e.id}" aria-label="Remove record">&times;</button>
      </div>`).join('') || '<p>Nothing recorded yet.</p>'}
    <a class="btn quiet" href="#edit/${a.id}">Edit tag, name, type</a>`;

  $app.querySelectorAll('[data-del]').forEach(b => b.onclick = () => {
    if (!confirm('Remove this record?')) return;
    const e = a.events.find(x => x.id === b.dataset.del);
    a.events = a.events.filter(x => x !== e);
    if (e.kind === 'sold' || e.kind === 'died') a.status = 'here';
    if (save()) render();
  });
}

function logPage(a, kind) {
  const l = LOGS[kind];
  const meds = [...new Set(db.animals.flatMap(x => x.events.map(e => e.med)).filter(Boolean))];
  $app.innerHTML = header(l.label + ' · ' + a.tag, '#a/' + a.id) + `
    <form>
      <label>Date<input name="date" type="date" required value="${today()}" max="${today()}"></label>
      ${l.fields.map(f => FIELDS[f]).join('')}
      <label>Note${kind === 'note' ? '<textarea name="note" required rows="4"></textarea>' : '<textarea name="note" rows="2"></textarea>'}</label>
      <button class="btn primary">Save</button>
    </form>
    <datalist id="meds">${meds.map(m => `<option value="${esc(m)}">`).join('')}</datalist>`;
  $app.querySelector('form').onsubmit = ev => {
    ev.preventDefault();
    const f = Object.fromEntries(new FormData(ev.target));
    const { calfSex, ...rest } = f;
    if (kind === 'calved') {
      rest.calfTag = rest.calfTag.trim();
      if (!rest.calfTag) return alert('Type the calf tag number.');
      if (tagTaken(db.animals, rest.calfTag) && !confirm('Tag ' + rest.calfTag + ' is already used. Save anyway?')) return;
      db.animals.push({ id: uid(), tag: rest.calfTag, name: '', type: 'Calf', sex: calfSex, born: f.date, motherId: a.id, status: 'here', events: [] });
      if (a.type === 'Heifer') a.type = 'Cow';
    }
    if (rest.holdDays) rest.holdDays = Number(rest.holdDays);
    a.events.push({ id: uid(), kind, ...rest });
    if (kind === 'sold' || kind === 'died') a.status = kind;
    if (save()) history.back();
  };
}

function download(name, text, type) {
  const url = URL.createObjectURL(new Blob([text], { type }));
  const link = Object.assign(document.createElement('a'), { href: url, download: name });
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function backupPage() {
  $app.innerHTML = header('Backup', '#') + `
    <p>Your records live only on this phone. Save a copy and send it somewhere safe.</p>
    <p class="sub">Last backup: ${db.lastBackup ? nice(db.lastBackup) : 'never'}</p>
    <button class="btn primary" id="save">Save a backup</button>
    <button class="btn" id="csv">Save spreadsheet</button>
    <label class="btn quiet">Load a backup<input id="load" type="file" accept=".json,application/json" hidden></label>`;
  document.getElementById('save').onclick = () => {
    db.lastBackup = today();
    download(`cattle-backup-${today()}.json`, JSON.stringify(db), 'application/json');
    save();
    render();
  };
  document.getElementById('csv').onclick = () => download(`cattle-${today()}.csv`, toCSV(db.animals), 'text/csv');
  document.getElementById('load').onchange = async ev => {
    try {
      const data = JSON.parse(await ev.target.files[0].text());
      if (!validBackup(data)) throw new Error('bad file');
      if (!confirm(`Replace the ${db.animals.length} animals on this phone with the ${data.animals.length} in this backup?`)) return;
      db = data;
      if (save()) go('#');
    } catch (e) {
      alert('That file is not a cattle backup. Nothing was changed.');
    }
  };
}

function render() {
  if (broken) {
    $app.innerHTML = header('Problem') + '<p class="warn">The saved records could not be read. Nothing has been changed. Get help before clearing anything.</p>';
    return;
  }
  const [page, id, kind] = location.hash.slice(1).split('/');
  const a = id && find(id);
  if (page === 'find') findPage();
  else if (page === 'new') animalForm();
  else if (page === 'backup') backupPage();
  else if (page === 'a' && a) animalPage(a);
  else if (page === 'edit' && a) animalForm(a);
  else if (page === 'log' && a && LOGS[kind]) logPage(a, kind);
  else home();
  window.scrollTo(0, 0);
}

window.onhashchange = render;
render();
navigator.storage?.persist?.();
if ('serviceWorker' in navigator && location.protocol.startsWith('http')) navigator.serviceWorker.register('sw.js');
