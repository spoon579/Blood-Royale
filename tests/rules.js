'use strict';
/* node tests/rules.js [games]
 * Checks the rulebook's own worked examples, then plays whole games by tapping at random. */
const assert = require('assert'), path = require('path');
const file = path.join(__dirname, '../app/src/main/assets/engine.js');
const fresh = () => { delete require.cache[require.resolve(file)]; return require(file); };
const pickOne = l => l[Math.floor(Math.random() * l.length)];

function examples() {
  const E = fresh(), t = E._t;
  t.S = { year: 1335, order: ['ger'], ch: [], pl: { ger: { mon: null, held: null } }, con: [], pass: [], pv: {}, log: [] };
  const m = (name, sex, born, fa, dead) => t.mk({ name, sex, born, fa, dead, house: 'ger', ctl: 'ger' }).id;
  const names = id => t.line(id, 'ger').map(c => c.name).join(' ');
  const k1 = m('KarlFranz1', 'M', 1300, null, 1335), k2 = m('KarlFranz2', 'M', 1315, k1), j = m('JohannElder', 'M', 1316, k1);
  const k = m('Karl', 'M', 1330, k2), e = m('Elizabet', 'F', 1335, k2), jy = m('JohannYounger', 'M', 1335, j);
  assert.equal(names(k1), 'KarlFranz2 Karl Elizabet JohannElder JohannYounger');       // Example 6, 1335
  const w = m('Wilhelm', 'M', 1340, k2); m('Rudolf', 'M', 1345, k2); m('Sigismund', 'M', 1355, w); m('Catharine', 'F', 1360, w);
  m('Franz', 'M', 1350, e); m('Joachim', 'M', 1350, jy); m('Florenz', 'F', 1355, jy);
  t.ch(k2).dead = 1360; t.ch(e).dead = t.ch(j).dead = 1355;
  assert.equal(names(k2), 'Karl Wilhelm Sigismund Catharine Rudolf Franz JohannYounger Joachim Florenz');       // 1360
  t.ch(k1).pc = 'K'; t.ch(k2).pc = 1;
  const force = (ar, roy) => ({ ar, cas: 0, roy });
  assert.deepEqual([t.hits(force(7, [k1, k2]), 3), t.hits(force(6, [k2]), 4), t.hits(force(3, [k1, k2]), 6), t.hits(force(3, [k2]), 5)], [3, 4, 0, 0]);       // Example 12
}

const strip = h => h.replace(/<[^>]+>/g, ' ');
const attrs = s => Object.fromEntries([...s.matchAll(/data-([a-z]+)="([^"]*)"/g)].map(m => [m[1], m[2]]));
const buttons = h => [...h.matchAll(/<(button|input)([^>]*data-a="[^"]+"[^>]*)>/g)].filter(m => !/ disabled/.test(m[2])).map(m => attrs(m[2]));

function answer(q) {
  const f = {};
  for (const m of q.b.matchAll(/<select name="(\w+)">(.*?)<\/select>/gs)) { const o = [...m[2].matchAll(/<option(?: value="([^"]*)")?[^>]*>([^<]*)/g)].map(x => x[1] ?? x[2]); f[m[1]] = pickOne(o); }
  const r = [...q.b.matchAll(/type="radio" name="(\w+)" value="([^"]*)"/g)]; if (r.length) f[r[0][1]] = Math.random() < .7 ? r[0][2] : pickOne(r)[2];
  for (const m of q.b.matchAll(/<input name="(\w+)" type="number"/g)) f[m[1]] = String(Math.floor(Math.random() * 30));
  const n = q.b.match(/<input name="n" (?:maxlength|value)[^>]*value="([^"]*)"/); if (n) f.n = n[1];
  const v = [...q.b.matchAll(/<button value="([^"]+)"/g)].map(m => m[1]);
  return { a: 'answer', id: q.id, v: v.length ? pickOne(v) : q.btn.length ? pickOne(q.btn)[0] : '', f };
}

async function game(n, dice, end) {
  const E = fresh(), t = E._t, on = ['eng', 'fra', 'ger', 'ita', 'spa'].sort(() => Math.random() - .5).slice(0, n), tok = {}, errors = [];
  const log = console.error; console.error = e => errors.push(e);
  E.presence([]);
  for (const k of on) { tok[k] = 'p' + k + 'aaaaaaaaaaaa'; await E.send(tok[k], { a: 'join', k, who: '<b>' + k, dyn: '' }); }
  await E.send('table', { a: 'opt', d: { f: 'end' }, v: String(end) });
  await E.send('table', { a: 'opt', d: { f: 'dice' }, v: dice });
  await E.send('table', { a: 'start' });
  assert(t.S, 'started');
  let taps = 0, stuck = 0, last = '', battles = 0, unions = 0, weddings = 0;
  while (!t.S.over) {
    const at = t.S.year + '/' + t.S.step + '/' + t.S.mv.turn; stuck = at === last ? stuck + 1 : 0; last = at;
    if (stuck > 260) { if (process.env.V) log('nudge', at, t.stp()); await tableTap(E, 'force_next'); if (stuck > 330) throw new Error('stuck at ' + at + ' ' + t.stp() + ' ' + JSON.stringify(E.views().table.toast) + t.waiting()); }
    const k = pickOne(on), v = E.views()[tok[k]]; taps++;
    if (v.ask) await E.send(tok[k], answer(v.ask));
    else {
      let b = buttons(v.tabs.turn).filter(x => x.a !== 'rename');
      const alert = b.filter(x => x.a === 'crown' || x.a === 'regent');
      if (alert.length) b = alert; else if (Math.random() < .12) b = buttons(v.tabs[pickOne(['family', 'realm', 'deals'])]);
      const done = b.find(x => ['ready', 'endmove', 'surv', 'mt', 'rebel', 'event'].includes(x.a)); if (done && Math.random() < .3 && !(done.a === 'ready' && t.S.rdy[k])) b = [done];
      b = b.filter(x => !(x.a === 'ready' && t.S.rdy[k]) || Math.random() < .1);
      if (b.length) { const d = pickOne(b); await E.send(tok[k], { a: d.a, d, v: true }); }
    }
    if (taps % 4 === 0) check(E, t, on, tok);
    if (errors.length) { log(errors[0]); throw new Error('error after a tap in ' + t.stp()); }
    if (Math.random() < .004) { const saved = E.save(); E.load(saved); }
    if (Math.random() < .002) await E.send('table', { a: 'undo' });
    weddings = Math.max(weddings, t.S.con.filter(c => c.wed).length); if (on.some(q => t.S.pl[q].held)) unions = 1;
    battles = Math.max(battles, t.S.log.filter(x => /^Battle/.test(x.x)).length);
  }
  assert.match(strip(E.views()[tok[on[0]]].tabs.turn), /wins/);
  console.error = log;
  console.log(`${n} players, ${dice ? 'real dice' : 'app dice'}: ${taps} taps, ${t.S.ch.length} people, ${weddings} weddings, battles ${battles ? 'yes' : 'no'}, union ${unions ? 'yes' : 'no'}, Crowns ${on.map(k => t.S.pl[k].cash).join(' ')}`);
}
async function tableTap(E, a) { await E.send('table', { a, d: {} }); for (let q; (q = E.views().table.ask);) await E.send('table', answer(q)); }

function check(E, t, on, tok) {
  const S = t.S, v = E.views();
  // Plant tell-tale values, and make sure they only reach the right people.
  const real = on.map(k => S.pl[k].cash), terms = S.con.concat(S.off).map(c => c.c);
  if (!S.over && Math.random() < .1) {
    on.forEach((k, i) => { S.pl[k].cash = 777001 + i; });
    S.con.concat(S.off).forEach((c, i) => { c.c = 'SECRET' + i + 'X'; c.s = true; });
    const w = E.views();
    on.forEach((k, i) => on.forEach((q, j) => { if (i !== j) assert(!JSON.stringify(w[tok[q]]).includes(String(777001 + i)), 'money leaked'); }));
    S.con.concat(S.off).forEach((c, i) => { for (const id in w) { const who = on.find(k => tok[k] === id), may = who && (c.by || [c.from, c.to]).includes(who); if (!may && !w[id].ask) assert(!JSON.stringify(w[id]).includes('SECRET' + i + 'X'), 'terms leaked to ' + id); } });
    for (const id of ['watch', 'guest', 'table']) assert(!/77700\d/.test(JSON.stringify(w[id])), 'money on ' + id);
    on.forEach((k, i) => { S.pl[k].cash = real[i]; }); S.con.concat(S.off).forEach((c, i) => { c.c = terms[i]; });
  }
  for (const id in v) { const h = JSON.stringify(v[id]); const bad = h.search(/undefined|NaN|\[object|>null/); assert(bad < 0, 'bad text on ' + id + ': ' + h.slice(bad - 60, bad + 20)); assert(!h.includes('<b>eng<'), 'unescaped name'); }
  for (const c of S.ch) if (t.up(c) && c.sp) { const s = t.ch(c.sp); assert(t.up(s) && s.sp === c.id && s.ctl === c.ctl, 'marriage broken: ' + c.name); }
  for (const k of on) { const p = S.pl[k]; assert(!p.mon || t.up(t.ch(p.mon)), 'dead monarch'); assert(p.ar >= 0 && p.ar + p.dead[0] + p.dead[5] <= 20 && p.fl >= 0 && p.fl <= 4, 'armies ' + k + JSON.stringify(p)); assert(p.held !== k && (!p.held || !S.pl[p.held].held), 'circular rule'); assert(S.year > 1300 || p.cash >= 0); }
}

(async () => {
  examples(); console.log('Rulebook examples match.');
  const n = +process.argv[2] || 6;
  for (let i = 0; i < n; i++) await game(3 + i % 3, i % 4 === 3, i % 2 ? 1400 : 1360);
})().catch(e => { console.log(e); process.exit(1); });
