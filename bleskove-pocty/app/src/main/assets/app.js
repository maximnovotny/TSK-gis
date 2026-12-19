'use strict';
(function () {
  const { SKILLS, BY_ID, CATS, CAT_ORDER, LEARN_ORDER, fmt, fmtAuto, pick, rnd } = window.NP;
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
  const now = () => performance.now();
  const bridge = typeof window.Android !== 'undefined' ? window.Android : null;
  const pad2 = (n) => String(n).padStart(2, '0');
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  function esc(s) {
    return String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  }
  function plural(n, one, few, many) {
    const a = Math.abs(n);
    if (a === 1) return one;
    if (a >= 2 && a <= 4) return few;
    return many;
  }
  const catVars = (cat) => '--c:' + CATS[cat].color + ';--ca:' + CATS[cat].color + '2e;--cb:' + CATS[cat].color + '59';

  // ================================================================ úložiště
  const Store = {
    get(key, fallback) {
      try {
        const raw = bridge ? bridge.load(key) : localStorage.getItem(key);
        return raw == null ? fallback : JSON.parse(raw);
      } catch (e) { return fallback; }
    },
    set(key, value) {
      try {
        const raw = JSON.stringify(value);
        if (bridge) bridge.save(key, raw); else localStorage.setItem(key, raw);
      } catch (e) { /* nic */ }
    },
  };

  function loadProfile() {
    const p = Store.get('profile', null) || {};
    p.v = 2;
    p.skills = p.skills && typeof p.skills === 'object' ? p.skills : {};
    p.days = p.days && typeof p.days === 'object' ? p.days : {};
    p.records = p.records && typeof p.records === 'object' ? p.records : {};
    p.totals = Object.assign({ solved: 0, attempts: 0, ms: 0, sessions: 0 }, p.totals || {});
    if (p.haptics === undefined) {
      const old = Store.get('settings', null);
      p.haptics = !(old && old.haptics === false);
    }
    if (!p.migrated) {
      // Převzít souhrn z první verze aplikace.
      const old = Store.get('stats', null);
      if (old && old.solved) {
        p.totals.solved += old.solved || 0;
        p.totals.attempts += (old.solved || 0) + (old.mistakes || 0) + (old.skipped || 0);
        p.totals.ms += old.timeMs || 0;
        p.totals.sessions += old.games || 0;
      }
      p.migrated = true;
    }
    if (!Array.isArray(p.sprintSkills) || !p.sprintSkills.filter((id) => BY_ID[id]).length) p.sprintSkills = ['add', 'sub', 'mul'];
    p.sprintSkills = p.sprintSkills.filter((id) => BY_ID[id] && !BY_ID[id].seq);
    return p;
  }
  let P = loadProfile();
  const save = () => Store.set('profile', P);

  function sk(id) {
    let s = P.skills[id];
    if (!s) s = P.skills[id] = { r: 1, n: 0, ok: 0, ms: 0, last: 0, seen: false };
    return s;
  }
  const lvl = (id) => clamp(Math.floor(sk(id).r), 1, 10);
  const practiced = (id) => !!(P.skills[id] && P.skills[id].n > 0);

  function dayKey(d) {
    d = d || new Date();
    return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
  }
  function today() {
    const k = dayKey();
    return P.days[k] || (P.days[k] = { solved: 0, attempts: 0, ms: 0, daily: false });
  }
  const activeDay = (d) => !!(d && (d.daily || d.solved >= 20));
  function streak() {
    const d = new Date();
    if (!activeDay(P.days[dayKey(d)])) d.setDate(d.getDate() - 1);
    let n = 0;
    while (activeDay(P.days[dayKey(d)])) { n++; d.setDate(d.getDate() - 1); }
    return n;
  }
  function bestStreak() {
    const keys = Object.keys(P.days).filter((k) => activeDay(P.days[k])).sort();
    let best = 0, cur = 0, prev = null;
    for (const k of keys) {
      const d = new Date(k + 'T12:00:00');
      if (prev && Math.round((d - prev) / 864e5) === 1) cur++; else cur = 1;
      best = Math.max(best, cur);
      prev = d;
    }
    return best;
  }
  function brainLevel() {
    const rs = SKILLS.filter((s) => practiced(s.id)).map((s) => sk(s.id).r);
    if (!rs.length) return 1;
    return rs.reduce((a, b) => a + b, 0) / rs.length;
  }
  const activeSkill = (s) => !s.seq && (s.core || (P.skills[s.id] && (P.skills[s.id].seen || P.skills[s.id].n > 0)));

  // ================================================================ hodnocení (adaptivní úroveň)
  function targetMs(id, L) { return BY_ID[id].t0 * 1000 * (1 + 0.2 * (L - 1)); }

  function rate(id, outcome, ms) {
    const s = sk(id);
    const def = BY_ID[id];
    let d;
    if (def.stream) d = outcome === 'ok' ? 0.06 : -0.1;
    else if (def.seq) d = outcome === 'ok' ? 0.5 : -0.4;
    else if (outcome === 'ok') { const t = targetMs(id, lvl(id)); d = ms <= t ? 0.3 : ms <= 2 * t ? 0.18 : 0.06; }
    else if (outcome === 'late') d = -0.1;
    else d = -0.35;
    s.r = clamp(s.r + d, 1, 10.99);
    s.n++;
    s.last = Date.now();
    const day = today();
    day.attempts++;
    P.totals.attempts++;
    if (outcome === 'ok' || outcome === 'late') {
      s.ok++; s.ms += ms;
      day.solved++; day.ms += ms;
      P.totals.solved++; P.totals.ms += ms;
    }
    save();
  }

  function haptic(kind) {
    if (!P.haptics) return;
    try {
      if (bridge && bridge.haptic) bridge.haptic(kind);
      else if (navigator.vibrate) navigator.vibrate(kind === 'error' ? [25, 40, 25] : kind === 'tap' ? 6 : 15);
    } catch (e) { /* nic */ }
  }

  // ================================================================ navigace
  const TABS = ['home', 'tricks', 'progress'];
  let current = 'home';
  let lastTab = 'home';
  let backTarget = 'home';
  function show(id) {
    $$('.screen').forEach((s) => s.classList.toggle('active', s.id === id));
    current = id;
    const isTab = TABS.indexOf(id) !== -1;
    $('#tabbar').classList.toggle('hidden', !isTab);
    if (isTab) {
      lastTab = id;
      $$('#tabbar button').forEach((b) => b.classList.toggle('on', b.dataset.tab === id));
    }
    if (id === 'home') renderHome();
    if (id === 'tricks') renderTricks();
    if (id === 'progress') renderProgress();
    const sc = $('#' + id + ' .scroll');
    if (sc) sc.scrollTop = 0;
  }
  $$('#tabbar button').forEach((b) => b.addEventListener('click', () => show(b.dataset.tab)));
  $$('[data-back]').forEach((b) => b.addEventListener('click', () => handleBack()));

  // ================================================================ neuronová mapa
  const MAP_W = 340, MAP_H = 214;
  let layout = null;
  function computeLayout() {
    const cx = 170, cy = 108, rx = 154, ry = 95;
    const pos = {};
    const base = SKILLS.filter((s) => s.cat === 'base').map((s) => s.id);
    base.forEach((id, i) => {
      const t = ((-70 + (i * 360) / base.length) * Math.PI) / 180;
      const rad = 0.27 + (i % 2) * 0.06;
      pos[id] = { x: cx + rx * rad * Math.cos(t), y: cy + ry * rad * Math.sin(t) };
    });
    const outer = CAT_ORDER.filter((c) => c !== 'base');
    const GAP = 0.8;
    const total = outer.reduce((n, c) => n + SKILLS.filter((s) => s.cat === c).length + GAP, 0);
    const RINGS = [0.6, 0.96, 0.78];
    let slot = 0;
    for (const cat of outer) {
      SKILLS.filter((s) => s.cat === cat).forEach((s, i) => {
        const t = ((-100 + ((slot + 0.5) * 360) / total) * Math.PI) / 180;
        const rad = RINGS[i % 3];
        pos[s.id] = { x: cx + rx * rad * Math.cos(t), y: cy + ry * rad * Math.sin(t) };
        slot++;
      });
      slot += GAP;
    }
    // hrany: dva nejbližší sousedé + spojení každé skupiny se základy
    const ids = Object.keys(pos);
    const dist = (a, b) => Math.hypot(pos[a].x - pos[b].x, pos[a].y - pos[b].y);
    const edges = new Set();
    const key = (a, b) => (a < b ? a + '|' + b : b + '|' + a);
    for (const a of ids) {
      ids.filter((b) => b !== a).sort((b, c) => dist(a, b) - dist(a, c)).slice(0, 2).forEach((b) => edges.add(key(a, b)));
    }
    for (const cat of CAT_ORDER) {
      if (cat === 'base') continue;
      const cs = SKILLS.filter((s) => s.cat === cat).map((s) => s.id);
      let best = null;
      for (const a of cs) for (const b of base) if (!best || dist(a, b) < best[2]) best = [a, b, dist(a, b)];
      if (best) edges.add(key(best[0], best[1]));
    }
    return { pos, edges: Array.from(edges).map((k) => k.split('|')) };
  }

  function renderBrain() {
    if (!layout) layout = computeLayout();
    const tk = dayKey();
    let svg = '<svg viewBox="0 0 ' + MAP_W + ' ' + MAP_H + '" role="img" aria-label="Neuronová mapa dovedností">';
    svg += '<defs><radialGradient id="bgl" cx="50%" cy="50%" r="50%"><stop offset="0" stop-color="#7a55ff" stop-opacity=".16"/><stop offset="1" stop-color="#7a55ff" stop-opacity="0"/></radialGradient>' +
      '<filter id="blur" x="-1" y="-1" width="3" height="3"><feGaussianBlur stdDeviation="3.2"/></filter></defs>';
    svg += '<ellipse cx="170" cy="108" rx="165" ry="104" fill="url(#bgl)"/>';
    for (const [a, b] of layout.edges) {
      const pa = layout.pos[a], pb = layout.pos[b];
      const live = practiced(a) && practiced(b);
      const color = CATS[BY_ID[a].cat].color;
      svg += '<line class="edge' + (live ? ' live' : '') + '" style="--c:' + color + '" x1="' + pa.x.toFixed(1) + '" y1="' + pa.y.toFixed(1) + '" x2="' + pb.x.toFixed(1) + '" y2="' + pb.y.toFixed(1) + '"/>';
    }
    for (const s of SKILLS) {
      const p = layout.pos[s.id];
      const on = practiced(s.id);
      const st = P.skills[s.id];
      const L = lvl(s.id);
      const r = on ? 4.2 + L * 0.55 : 4;
      const o = on ? (0.25 + 0.07 * L).toFixed(2) : 0;
      const todayCls = st && st.last && dayKey(new Date(st.last)) === tk ? ' today' : '';
      const idle = !on && !activeSkill(s) && !s.seq ? ' idle' : '';
      svg += '<g class="node' + (on ? ' on' : '') + todayCls + idle + '" data-id="' + s.id + '" style="--c:' + CATS[s.cat].color + ';--o:' + o + '">' +
        '<circle class="halo" cx="' + p.x.toFixed(1) + '" cy="' + p.y.toFixed(1) + '" r="' + (r + 5).toFixed(1) + '" fill="' + CATS[s.cat].color + '" filter="url(#blur)"/>' +
        '<circle class="core" cx="' + p.x.toFixed(1) + '" cy="' + p.y.toFixed(1) + '" r="' + r.toFixed(1) + '"/>' +
        (on && L >= 2 ? '<text x="' + p.x.toFixed(1) + '" y="' + p.y.toFixed(1) + '">' + L + '</text>' : '') +
        '<circle class="hit" cx="' + p.x.toFixed(1) + '" cy="' + p.y.toFixed(1) + '" r="15" fill="transparent"/></g>';
    }
    svg += '</svg>';
    $('#brainMap').innerHTML = svg;
    $('#brainLegend').innerHTML = CAT_ORDER.map((c) => {
      const all = SKILLS.filter((s) => s.cat === c);
      const n = all.filter((s) => practiced(s.id)).length;
      return '<span style="' + catVars(c) + '"><i></i>' + esc(CATS[c].name) + ' <b>' + n + '/' + all.length + '</b></span>';
    }).join('');
  }
  $('#brainMap').addEventListener('click', (e) => {
    const g = e.target.closest('.node');
    if (g) openLesson(g.dataset.id, 'home');
  });

  // ================================================================ domů
  function renderHome() {
    const st = streak();
    const chip = $('#streakChip');
    chip.textContent = '🔥 ' + st;
    chip.classList.toggle('dim', st === 0);
    const bl = brainLevel();
    $('#brainLevel').textContent = bl.toFixed(1).replace('.', ',');
    const act = SKILLS.filter((s) => practiced(s.id)).length;
    $('#brainSub').textContent = act ? 'Aktivních neuronů: ' + act + ' z ' + SKILLS.length + '. Klepni na neuron.' : 'Každý neuron je jeden trik. Trénuj a rozsvěcuj je.';
    renderBrain();

    const done = today().daily;
    $('#dailyBtn').classList.toggle('done', !!done);
    $('#dailyTitle').textContent = done ? 'Denní trénink splněn ✓' : 'Denní trénink';
    const nAct = SKILLS.filter(activeSkill).length;
    $('#dailySub').textContent = done ? 'Můžeš přidat další kolo · ' + nAct + ' dovedností v rotaci' : '20 příkladů na míru · ' + nAct + ' dovedností v rotaci';

    const next = LEARN_ORDER.map((id) => BY_ID[id]).find((s) => !(P.skills[s.id] && (P.skills[s.id].seen || P.skills[s.id].n > 0)));
    $('#recoCard').innerHTML = next
      ? '<button class="reco" data-open="' + next.id + '" style="' + catVars(next.cat) + '"><span class="dot"></span><div><small>Nový trik k naučení</small><b>' +
        esc(next.title) + '</b><span class="s">' + esc(next.short) + '</span></div><span class="arrow">›</span></button>'
      : '';
    $('#memModes').innerHTML = SKILLS.filter((s) => s.cat === 'mem').map((s) =>
      '<button class="mode" data-mem="' + s.id + '"><span class="mode-ico" style="--c:' + CATS.mem.color + '">' + s.ico + '</span><b>' + esc(s.title) + '</b><small>' +
      esc(s.tag) + '</small><span class="mode-lvl">' + (practiced(s.id) ? 'úr. ' + lvl(s.id) : '') + '</span></button>'
    ).join('');
  }
  $('#memModes').addEventListener('click', (e) => {
    const b = e.target.closest('[data-mem]');
    if (b) startMemory(b.dataset.mem);
  });
  $('#recoCard').addEventListener('click', (e) => {
    const b = e.target.closest('[data-open]');
    if (b) openLesson(b.dataset.open, 'home');
  });
  $('#dailyBtn').addEventListener('click', () => startDaily());
  $$('.mode[data-mode]').forEach((b) => b.addEventListener('click', () => openSetup(b.dataset.mode)));

  // ================================================================ triky
  function meterHtml(id) {
    const L = lvl(id);
    const s = BY_ID[id];
    if (!practiced(id)) {
      return activeSkill(s) || s.seq ? '<span class="r"></span>' : '<span class="badge-new" style="' + catVars(s.cat) + '">nové</span>';
    }
    return '<span class="meter" style="' + catVars(s.cat) + '"><small>úroveň <b>' + L + '</b></small><span class="track"><span class="fill" style="width:' +
      Math.round((sk(id).r / 11) * 100) + '%"></span></span></span>';
  }
  function renderTricks() {
    let html = '';
    for (const c of CAT_ORDER) {
      html += '<div class="cat-head" style="' + catVars(c) + '"><i></i><span>' + esc(CATS[c].name) + '</span></div><div class="list">';
      html += SKILLS.filter((s) => s.cat === c).map((s) =>
        '<button class="item" data-open="' + s.id + '"><span class="l"><b>' + esc(s.title) + '</b><span class="sub">' + esc(s.short) + '</span></span>' + meterHtml(s.id) + '</button>'
      ).join('');
      html += '</div>';
    }
    $('#trickList').innerHTML = html;
  }
  $('#trickList').addEventListener('click', (e) => {
    const b = e.target.closest('[data-open]');
    if (b) openLesson(b.dataset.open, 'tricks');
  });

  // ================================================================ lekce
  let lessonId = null;
  function openLesson(id, from) {
    const s = BY_ID[id];
    if (!s) return;
    lessonId = id;
    backTarget = from || lastTab;
    const st = sk(id);
    const newlyAdded = !s.core && !s.seq && !st.seen && st.n === 0;
    st.seen = true;
    save();
    $('#lessonCat').textContent = CATS[s.cat].name;
    const L = lvl(id);
    let html = '<div style="' + catVars(s.cat) + '">';
    html += '<h1 class="lesson-title">' + esc(s.title) + '</h1><p class="lesson-short">' + esc(s.short) + '</p>';
    html += '<div class="lesson-level"><span>Tvoje úroveň <b>' + L + '</b> / 10</span><span class="track"><span class="fill" style="width:' + Math.round((st.r / 11) * 100) + '%"></span></span></div>';
    if (newlyAdded) html += '<p class="added-note">✓ Trik je teď součástí tvého denního tréninku.</p>';
    html += '<section class="card" style="margin-top:12px"><h2>Jak na to</h2><ol class="how">' + s.how.map((h) => '<li>' + esc(h) + '</li>').join('') + '</ol></section>';
    html += '<section class="card example" id="exampleCard"></section>';
    html += '<section class="card history"><h2>Proč to lidé potřebovali</h2>' + s.history.map((p) => '<p>' + esc(p) + '</p>').join('') + '</section>';
    html += '</div>';
    $('#lessonBody').innerHTML = html;
    renderExample();
    $('#lessonPractice').textContent = s.seq ? 'Trénovat · 6 kol' : 'Procvičit · 10 příkladů';
    show('lesson');
  }
  function renderExample() {
    const s = BY_ID[lessonId];
    const p = s.gen(clamp(lvl(lessonId), 1, s.seq ? 3 : 4));
    const ans = p.result ? p.result : (p.approx && !p.seq ? '≈ ' : '') + (p.approx ? fmtAuto(p.answer) : fmt(p.answer));
    const isDots = p.tokens && typeof p.tokens[0] === 'object';
    $('#exampleCard').innerHTML = '<h2>Ukázka</h2><div class="ex-q" style="margin-top:10px">' + (p.cap ? '<small>' + esc(p.cap) + '</small>' : '') +
      (isDots ? dotsSvg(p.tokens[0]) : esc(p.q)) + '</div>' +
      '<ol>' + p.steps.map((x) => '<li>' + esc(x) + '</li>').join('') + '</ol>' +
      '<div class="ex-a">' + (p.result ? 'Odpovědi' : 'Výsledek') + ': <b>' + esc(ans) + (p.unit ? ' ' + esc(p.unit) : '') + '</b></div>' +
      '<button class="link-btn" id="nextExample">↻ Další ukázka</button>';
    $('#nextExample').addEventListener('click', renderExample);
  }
  $('#lessonPractice').addEventListener('click', () => {
    const s = BY_ID[lessonId];
    if (s.seq) startMemory(s.id, 'lesson');
    else startSession({ kind: 'lesson', title: s.title, skills: [s.id], count: 10, explain: true, from: 'lesson' });
  });

  // ================================================================ nastavení sprintu
  let setupMode = 'sprint';
  function openSetup(mode) {
    setupMode = mode;
    backTarget = 'home';
    $('#setupTitle').textContent = mode === 'sprint' ? 'Sprint 60 s' : '20 příkladů na čas';
    renderSetup();
    show('setup');
  }
  const recordKey = (mode, ids) => mode + '|' + ids.slice().sort().join(',');
  function renderSetup() {
    const sel = P.sprintSkills;
    let html = '<p class="hint" style="margin:4px 4px 6px">Vyber, co chceš trénovat. Obtížnost se řídí tvou úrovní v každé dovednosti.</p>';
    for (const c of CAT_ORDER) {
      if (c === 'mem') continue;
      html += '<div class="cat-head" style="' + catVars(c) + '"><i></i><span>' + esc(CATS[c].name) + '</span></div><div class="chips">';
      html += SKILLS.filter((s) => s.cat === c).map((s) =>
        '<button class="chip' + (sel.indexOf(s.id) !== -1 ? ' on' : '') + '" data-id="' + s.id + '" style="' + catVars(c) + '">' + esc(s.title) + '</button>'
      ).join('');
      html += '</div>';
    }
    $('#setupBody').innerHTML = html;
    const rec = P.records[recordKey(setupMode, sel)];
    const line = $('#setupRecord');
    if (!rec) line.textContent = 'Pro tenhle výběr zatím nemáš rekord.';
    else if (setupMode === 'sprint') line.innerHTML = 'Rekord: <b>' + rec.value + '</b> ' + plural(rec.value, 'příklad', 'příklady', 'příkladů') + ' za minutu';
    else line.innerHTML = 'Rekord: <b>' + fmtClock(rec.value, true) + '</b>';
  }
  $('#setupBody').addEventListener('click', (e) => {
    const b = e.target.closest('.chip');
    if (!b) return;
    const id = b.dataset.id;
    const i = P.sprintSkills.indexOf(id);
    if (i !== -1) {
      if (P.sprintSkills.length === 1) { haptic('error'); return; }
      P.sprintSkills.splice(i, 1);
    } else {
      P.sprintSkills.push(id);
    }
    save();
    renderSetup();
  });
  $('#setupStart').addEventListener('click', () => {
    const ids = P.sprintSkills.slice();
    if (setupMode === 'sprint') startSession({ kind: 'sprint', title: 'Sprint 60 s', skills: ids, timeMs: 60000, explain: false, from: 'setup' });
    else startSession({ kind: 'twenty', title: '20 příkladů', skills: ids, count: 20, explain: false, from: 'setup' });
  });

  // ================================================================ denní plán
  function dailyPlan() {
    const act = SKILLS.filter(activeSkill);
    const t = Date.now();
    const pool = act.map((s) => {
      const st = sk(s.id);
      const days = st.last ? (t - st.last) / 864e5 : 3;
      const w = (12 - st.r) * (1 + Math.min(days, 4) / 2) * (st.n === 0 ? 1.6 : 1) * (s.core ? 0.8 : 1);
      return { id: s.id, w, n: 0 };
    });
    const maxPer = pool.length >= 5 ? 4 : Math.ceil(20 / pool.length);
    let picked = 0;
    while (picked < 20) {
      const cand = pool.filter((p) => p.n < maxPer);
      const list = cand.length ? cand : pool;
      let r = Math.random() * list.reduce((s, p) => s + p.w, 0);
      let ch = list[list.length - 1];
      for (const p of list) { r -= p.w; if (r <= 0) { ch = p; break; } }
      ch.n++;
      picked++;
    }
    // prokládání: nikdy dvakrát stejná dovednost za sebou (pokud to jde)
    const plan = [];
    const left = pool.filter((p) => p.n > 0).map((p) => ({ id: p.id, n: p.n }));
    while (plan.length < 20) {
      const rest = 20 - plan.length;
      const prev = plan[plan.length - 1];
      let cand = left.filter((p) => p.n > 0 && p.id !== prev);
      if (!cand.length) cand = left.filter((p) => p.n > 0);
      const must = cand.find((p) => p.n * 2 > rest);
      let ch = must;
      if (!ch) {
        let r = Math.random() * cand.reduce((s, p) => s + p.n, 0);
        ch = cand[cand.length - 1];
        for (const p of cand) { r -= p.n; if (r <= 0) { ch = p; break; } }
      }
      ch.n--;
      plan.push(ch.id);
    }
    return plan;
  }
  function startDaily() {
    startSession({ kind: 'daily', title: 'Denní trénink', plan: dailyPlan(), count: 20, explain: true, from: 'home' });
  }
  function startMemory(id, from) {
    const def = BY_ID[id];
    if (def.stream) {
      startSession({ kind: 'pasat', title: def.title, skills: [id], count: 20, explain: false, pace: def.gen(lvl(id)).ms, from: from || 'home' });
    } else {
      startSession({ kind: 'mem', title: def.title, skills: [id], count: def.rounds || 6, explain: true, from: from || 'home' });
    }
  }

  // ================================================================ sezení
  const el = {
    game: $('#game'), timer: $('#timer'), score: $('#score'), bar: $('#bar'), streak: $('#streak'), feedback: $('#feedback'),
    card: $('#problemCard'), cap: $('#problemCap'), text: $('#problemText'), answer: $('#answer'), keypad: $('#keypad'),
    overlay: $('#pauseOverlay'), explain: $('#explainOverlay'), comma: $('#commaKey'), skip: $('#skipKey'),
  };
  let S = null;
  let rafId = 0;

  function startSession(cfg) {
    stopSession();
    S = Object.assign({
      phase: 'countdown', pausedFrom: null, timers: [],
      tStart: 0, tBefore: 0, pStart: 0, pBefore: 0,
      done: 0, problem: null, input: '', wrong: false, locked: false, pMist: 0,
      solved: 0, mistakes: 0, skipped: 0, streak: 0, bestStreak: 0,
      history: [], recent: [], before: {}, after: null, prev: null,
    }, cfg);
    const ids = cfg.plan || cfg.skills;
    ids.forEach((id) => { S.before[id] = sk(id).r; });
    el.game.classList.remove('paused');
    el.overlay.hidden = true;
    el.explain.hidden = true;
    el.feedback.innerHTML = '';
    el.bar.classList.toggle('timed', !!S.timeMs);
    el.bar.classList.remove('low');
    el.timer.classList.remove('low');
    el.bar.style.transform = S.timeMs ? 'scaleX(1)' : 'scaleX(0)';
    el.skip.textContent = S.explain ? 'Nevím' : 'Přeskočit';
    renderHud();
    renderTimer();
    show('game');
    runCountdown();
  }

  function later(fn, ms) {
    const s = S;
    const id = setTimeout(() => { if (S === s) fn(); }, ms);
    s.timers.push(id);
    return id;
  }
  function clearTimers() { if (S) { S.timers.forEach(clearTimeout); S.timers = []; } }
  function stopSession() {
    if (!S) return;
    clearTimers();
    cancelAnimationFrame(rafId);
    S = null;
  }

  function runCountdown() {
    el.keypad.classList.add('disabled');
    el.card.className = 'problem countdown';
    el.cap.textContent = '';
    el.answer.textContent = '';
    const steps = ['3', '2', '1'];
    let i = 0;
    const tick = () => {
      if (S.phase !== 'countdown') return;
      if (i < steps.length) { setText(steps[i++]); later(tick, 520); }
      else begin();
    };
    tick();
  }

  function begin() {
    S.phase = 'running';
    S.tStart = now();
    S.tBefore = 0;
    el.card.className = 'problem';
    el.keypad.classList.remove('disabled');
    nextProblem();
    loop();
  }

  const elapsed = () => S.tBefore + (S.phase === 'running' ? now() - S.tStart : 0);
  const pElapsed = () => S.pBefore + (S.phase === 'running' ? now() - S.pStart : 0);

  function nextProblem() {
    if (S.kind === 'pasat') { nextPasat(); return; }
    if (S.kind !== 'twenty' && S.count && S.done >= S.count) { endSession(); return; }
    S.after = null;
    const id = S.plan ? S.plan[S.done % S.plan.length] : pick(S.skills);
    const def = BY_ID[id];
    let p, tries = 0;
    do { p = def.gen(lvl(id)); } while (S.recent.indexOf(p.q) !== -1 && ++tries < 25);
    p.skill = id;
    S.recent.push(p.q);
    if (S.recent.length > 8) S.recent.shift();
    S.problem = p;
    S.input = '';
    S.wrong = false;
    S.locked = false;
    S.pMist = 0;
    S.pBefore = 0;
    S.pStart = now();
    el.comma.classList.toggle('off', !p.dec);
    el.cap.textContent = p.cap || '';
    el.cap.classList.toggle('approx', !!p.approx);
    el.cap.classList.toggle('big', !!p.capBig);
    el.cap.classList.toggle('ctx', def.cat === 'life');
    renderHud();
    if (p.seq) { playSeq(); return; }
    setText(p.q);
    renderAnswer();
  }

  // PASAT: čísla v pevném tempu, sčítá se vždy s předchozím.
  function nextPasat() {
    if (S.done >= S.count) { endSession(); return; }
    S.after = null;
    S.input = '';
    S.wrong = false;
    el.comma.classList.add('off');
    el.cap.classList.remove('approx', 'ctx');
    el.card.className = 'problem big';
    let cur;
    do { cur = rnd(1, 9); } while (cur === S.prev);
    if (S.prev == null) {
      S.prev = cur;
      S.problem = { pasat: true, intro: true, skill: S.skills[0], answer: 0 };
      S.locked = true;
      el.cap.textContent = 'první číslo · zapamatuj si ho';
      setText(String(cur));
      renderAnswer();
      renderHud();
      later(nextPasat, S.pace);
      return;
    }
    const prev = S.prev;
    S.prev = cur;
    const p = { pasat: true, q: String(cur), hq: prev + ' + ' + cur, answer: prev + cur, steps: [prev + ' + ' + cur + ' = ' + (prev + cur)], skill: S.skills[0] };
    S.problem = p;
    S.locked = false;
    S.pMist = 0;
    S.pBefore = 0;
    S.pStart = now();
    el.cap.textContent = '+ předchozí číslo';
    setText(p.q);
    renderAnswer();
    renderHud();
    later(() => {
      if (S.problem === p && !S.locked) {
        record(p, null, 'fail', pElapsed());
        S.done++;
        S.streak = 0;
        rate(p.skill, 'fail', S.pace);
        el.feedback.innerHTML = '<span class="bad">čas vypršel</span> · ' + esc(p.hq) + ' = ' + p.answer;
      }
      nextPasat();
    }, S.pace);
  }

  function dotsSvg(t) {
    return '<svg class="dots" viewBox="0 0 300 160" aria-label="tečky">' +
      t.dots.map((d) => '<circle cx="' + d[0] + '" cy="' + d[1] + '" r="' + t.r + '"/>').join('') + '</svg>';
  }
  function showToken(t) {
    if (typeof t === 'object') {
      el.text.classList.remove('pop', 'long', 'xlong');
      el.text.innerHTML = dotsSvg(t);
    } else setText(t);
  }

  // Paměťová kola: tokeny problikávají, pak se odpovídá.
  function playSeq() {
    const p = S.problem;
    S.locked = true;
    S.after = 'seq';
    S.input = '';
    el.keypad.classList.add('disabled');
    el.card.className = 'problem flash';
    el.cap.textContent = 'připrav se';
    renderAnswer();
    setText('•');
    let i = 0;
    const showNext = () => {
      if (i < p.tokens.length) {
        el.cap.textContent = p.tokens.length > 1 ? (i + 1) + ' / ' + p.tokens.length : p.flashCap || '';
        showToken(p.tokens[i++]);
        later(() => { el.text.textContent = ''; later(showNext, 140); }, p.ms);
      } else {
        el.card.className = 'problem';
        el.cap.textContent = p.cap;
        setText(p.prompt || '= ?');
        S.locked = false;
        S.after = null;
        S.pBefore = 0;
        S.pStart = now();
        el.keypad.classList.remove('disabled');
        renderAnswer();
      }
    };
    later(showNext, 700);
  }

  function setText(t) {
    el.text.textContent = t;
    el.text.classList.remove('pop', 'long', 'xlong');
    if (t.length > 22) el.text.classList.add('xlong');
    else if (t.length > 12) el.text.classList.add('long');
    void el.text.offsetWidth;
    el.text.classList.add('pop');
  }

  function displayInput(s) {
    const [i, d] = s.split(',');
    const g = i.length > 4 ? i.replace(/\B(?=(\d{3})+(?!\d))/g, '\u00a0') : i;
    return d !== undefined ? g + ',' + d : g;
  }
  function renderAnswer(reveal) {
    const a = el.answer;
    const p = S.problem;
    a.className = 'answer';
    const unit = p && p.unit ? '<span class="u">' + esc(p.unit) + '</span>' : '';
    if (reveal != null) { a.innerHTML = esc(reveal) + unit; a.classList.add('reveal'); }
    else if (S.input === '') { a.innerHTML = '?' + unit; a.classList.add('empty'); }
    else { a.innerHTML = esc(displayInput(S.input)) + unit; if (S.wrong) a.classList.add('wrong'); }
  }

  let lastTimer = '';
  function fmtClock(ms, tenths) {
    const t = Math.max(0, ms);
    let out = Math.floor(t / 60000) + ':' + pad2(Math.floor(t / 1000) % 60);
    if (tenths) out += ',' + (Math.floor(t / 100) % 10);
    return out;
  }
  function renderTimer() {
    if (!S) return;
    let html;
    if (S.kind === 'sprint') {
      const left = Math.max(0, S.timeMs - elapsed());
      html = String(Math.ceil(left / 1000));
      el.bar.style.transform = 'scaleX(' + left / S.timeMs + ')';
      const low = left <= 10000;
      el.timer.classList.toggle('low', low);
      el.bar.classList.toggle('low', low);
    } else if (S.kind === 'twenty') {
      html = fmtClock(elapsed(), true);
    } else {
      html = '<small>' + esc(S.title) + '</small>' + Math.min(S.done + 1, S.count) + ' / ' + S.count;
    }
    if (html !== lastTimer) { el.timer.innerHTML = html; lastTimer = html; }
  }
  function renderHud() {
    if (!S) return;
    if (S.kind === 'twenty') {
      el.score.textContent = S.solved + '/' + S.count;
      el.bar.style.transform = 'scaleX(' + S.solved / S.count + ')';
    } else {
      el.score.textContent = '✓ ' + S.solved;
      if (!S.timeMs) el.bar.style.transform = 'scaleX(' + S.done / S.count + ')';
    }
    el.streak.classList.toggle('show', S.streak >= 3);
    if (S.streak >= 3) el.streak.textContent = '🔥 ' + S.streak + ' v řadě';
    renderTimer();
  }
  function loop() {
    cancelAnimationFrame(rafId);
    lastTimer = '';
    const step = () => {
      if (!S || S.phase !== 'running') return;
      if (S.timeMs && elapsed() >= S.timeMs) { endSession(); return; }
      renderTimer();
      rafId = requestAnimationFrame(step);
    };
    rafId = requestAnimationFrame(step);
  }

  // ---------------------------------------------------------------- vstup
  function press(key) {
    if (!S) return;
    if (S.phase === 'explain') { if (key === 'ok') continueExplain(); return; }
    if (S.phase !== 'running' || S.locked) return;
    if (S.timeMs && elapsed() >= S.timeMs) { endSession(); return; }
    const p = S.problem;
    if (key === 'skip') { skipProblem(); return; }
    if (key === 'ok') { submit(); return; }
    if (key === 'del') {
      if (S.wrong) { S.input = ''; S.wrong = false; } else S.input = S.input.slice(0, -1);
      haptic('tap');
      renderAnswer();
      return;
    }
    if (S.wrong) { S.input = ''; S.wrong = false; }
    if (key === ',') {
      if (!p.dec || S.input.indexOf(',') !== -1) return;
      if (S.input === '') S.input = '0';
      S.input += ',';
      haptic('tap');
      renderAnswer();
      return;
    }
    if (S.input.replace(',', '').length >= 14) return;
    if (S.input === '0') S.input = '';
    S.input += key;
    if (!p.approx) {
      const ans = String(p.answer);
      if (S.input === ans) { correct(+S.input); return; }
      if (S.input.length >= ans.length) { wrong(+S.input); return; }
    }
    haptic('tap');
    renderAnswer();
  }

  function judge(p, v) {
    if (!p.approx) return v === p.answer;
    if (p.tolAbs != null) return Math.abs(v - p.answer) <= p.tolAbs + 1e-9;
    return Math.abs(v - p.answer) <= Math.abs(p.answer) * p.tol + 1e-9;
  }
  function submit() {
    if (S.input === '' || S.input === '0,') return;
    const v = parseFloat(S.input.replace(',', '.'));
    if (isNaN(v)) return;
    if (judge(S.problem, v)) correct(v); else wrong(v);
  }
  const shownAnswer = (p) => (p.approx ? fmtAuto(p.answer) : fmt(p.answer));
  function devText(p, v) {
    if (p.tolAbs != null) return 'o ' + fmt(Math.abs(v - p.answer), 1);
    return fmt((Math.abs(v - p.answer) / Math.abs(p.answer)) * 100, 1) + ' %';
  }

  function record(p, v, status, ms) {
    S.history.push({ q: p.hq || p.q, cap: p.cap, unit: p.unit, shown: shownAnswer(p), given: v, ms, mist: S.pMist, status, skill: p.skill, approx: !!p.approx });
  }

  function correct(v) {
    const p = S.problem;
    const ms = pElapsed();
    record(p, v, 'ok', ms);
    S.solved++;
    S.streak++;
    S.bestStreak = Math.max(S.bestStreak, S.streak);
    S.done++;
    rate(p.skill, S.pMist ? 'late' : 'ok', ms);
    haptic('ok');
    if (p.approx) el.feedback.innerHTML = '<span class="ok">✓ ' + esc(fmt(v)) + '</span> · přesně ' + esc(shownAnswer(p)) + ' (odchylka ' + esc(devText(p, v)) + ')';
    else if (p.seq) el.feedback.innerHTML = '<span class="ok">✓ ' + esc(fmt(p.answer)) + '</span>';
    else if (p.note) el.feedback.innerHTML = '<span class="ok">✓ ' + esc(p.note) + '</span>';
    else if (p.pasat) el.feedback.innerHTML = '<span class="ok">✓</span> ' + esc(p.hq) + ' = ' + p.answer;
    else el.feedback.innerHTML = '';
    el.card.classList.remove('shake');
    el.card.classList.add('ok');
    later(() => el.card.classList.remove('ok'), 160);
    if (S.kind === 'twenty' && S.solved >= S.count) { renderHud(); endSession(); return; }
    if (p.pasat) { S.locked = true; S.after = 'next'; renderAnswer(); renderHud(); return; }
    if (p.seq) { S.locked = true; S.after = 'next'; renderAnswer(fmt(p.answer)); later(() => nextProblem(), 650); return; }
    nextProblem();
  }

  function wrong(v) {
    const p = S.problem;
    S.mistakes++;
    S.pMist++;
    S.streak = 0;
    haptic('error');
    el.card.classList.remove('ok', 'shake');
    void el.card.offsetWidth;
    el.card.classList.add('shake');
    later(() => el.card.classList.remove('shake'), 340);
    const final = p.approx || p.seq || p.pasat || (S.explain && S.pMist >= 2);
    if (final) {
      const ms = pElapsed();
      record(p, v, 'fail', ms);
      S.done++;
      rate(p.skill, 'fail', ms);
      if (S.explain) { showExplain(p, v); return; }
      if (p.pasat) {
        el.feedback.innerHTML = '<span class="bad">✗ ' + esc(fmt(v)) + '</span> · ' + esc(p.hq) + ' = ' + p.answer;
        S.locked = true;
        S.after = 'next';
        renderAnswer(String(p.answer));
        renderHud();
        return;
      }
      el.feedback.innerHTML = '<span class="bad">✗ ' + esc(fmt(v)) + '</span> · přesně ' + esc(shownAnswer(p));
      S.locked = true;
      S.after = 'next';
      renderAnswer(shownAnswer(p));
      renderHud();
      later(() => nextProblem(), 900);
      return;
    }
    S.wrong = true;
    if (S.explain) el.feedback.innerHTML = '<span class="bad">Ještě jednou</span> · pak ti ukážu postup';
    renderAnswer();
    renderHud();
  }

  function skipProblem() {
    const p = S.problem;
    const ms = pElapsed();
    record(p, null, 'skip', ms);
    S.skipped++;
    S.streak = 0;
    S.done++;
    rate(p.skill, 'fail', ms);
    haptic('tap');
    if (S.explain) { showExplain(p, null); return; }
    S.locked = true;
    S.after = 'next';
    if (p.pasat) { el.feedback.innerHTML = esc(p.hq) + ' = ' + p.answer; renderAnswer(String(p.answer)); renderHud(); return; }
    el.feedback.innerHTML = '';
    renderAnswer(shownAnswer(p));
    renderHud();
    later(() => {
      if (S.kind === 'twenty' || !S.count || S.done < S.count) nextProblem(); else endSession();
    }, 800);
  }

  // ---------------------------------------------------------------- rozbor řešení
  function showExplain(p, v) {
    S.tBefore = elapsed();
    S.phase = 'explain';
    cancelAnimationFrame(rafId);
    const def = BY_ID[p.skill];
    $('#exLabel').textContent = p.approx ? 'Přesně je' : 'Správně je';
    $('#exAnswer').textContent = shownAnswer(p) + (p.unit ? ' ' + p.unit : '');
    $('#exGiven').innerHTML = v == null ? 'Přeskočeno, tady je postup:' : 'Tvoje odpověď: <b>' + esc(fmt(v)) + '</b>' + (p.approx ? ' (odchylka ' + esc(devText(p, v)) + ')' : '');
    const tr = $('#exTrick');
    tr.textContent = (p.seq ? '' : 'Trik: ') + def.title + ' · ' + p.q + (def.cat === 'life' && p.cap ? ' · ' + p.cap : '');
    tr.setAttribute('style', catVars(def.cat));
    $('#exSteps').innerHTML = p.steps.map((s) => '<li>' + esc(s) + '</li>').join('');
    el.feedback.innerHTML = '';
    el.explain.hidden = false;
    renderHud();
  }
  function continueExplain() {
    if (!S || S.phase !== 'explain') return;
    el.explain.hidden = true;
    S.phase = 'running';
    S.tStart = now();
    loop();
    nextProblem();
  }
  $('#exContinue').addEventListener('click', continueExplain);

  // ---------------------------------------------------------------- pauza
  function pause() {
    if (!S || (S.phase !== 'running' && S.phase !== 'countdown')) return;
    if (S.phase === 'running') { S.tBefore = elapsed(); S.pBefore = pElapsed(); }
    S.pausedFrom = S.phase;
    S.phase = 'paused';
    cancelAnimationFrame(rafId);
    clearTimers();
    el.card.classList.remove('ok', 'shake');
    el.game.classList.add('paused');
    const counted = S.kind === 'daily' || S.kind === 'lesson' || S.kind === 'mem' || S.kind === 'pasat';
    $('#pauseInfo').textContent = S.timeMs || S.kind === 'twenty'
      ? 'Čas stojí. Když skončíš, rekord se nezapočítá (procvičené příklady ale ano).'
      : 'Když skončíš teď, uvidíš vyhodnocení toho, co máš hotovo.';
    $('#quitBtn').textContent = counted && S.done > 0 ? 'Ukončit a vyhodnotit' : 'Ukončit';
    el.overlay.hidden = false;
  }
  function resume() {
    if (!S || S.phase !== 'paused') return;
    el.overlay.hidden = true;
    el.game.classList.remove('paused');
    if (S.pausedFrom === 'countdown') { S.phase = 'countdown'; runCountdown(); return; }
    S.phase = 'running';
    S.tStart = now();
    S.pStart = now();
    loop();
    // rozpracované přechody se po návratu dokončí
    if (S.kind === 'pasat') { S.prev = null; nextPasat(); return; }
    const after = S.after;
    S.after = null;
    if (after === 'seq') { playSeq(); return; }
    if (after === 'next') {
      if (S.kind === 'twenty' && S.solved >= S.count) { endSession(); return; }
      nextProblem();
    }
  }
  function quitSession() {
    if (!S) { show(lastTab); return; }
    const counted = S.kind === 'daily' || S.kind === 'lesson' || S.kind === 'mem' || S.kind === 'pasat';
    if (counted && S.done > 0) { S.quit = true; S.phase = 'running'; S.tStart = now(); endSession(); return; }
    const from = S.from;
    stopSession();
    show(from === 'lesson' ? 'lesson' : from === 'setup' ? 'setup' : lastTab);
  }
  $('#pauseBtn').addEventListener('click', () => pause());
  $('#resumeBtn').addEventListener('click', () => resume());
  $('#quitBtn').addEventListener('click', () => quitSession());

  // ---------------------------------------------------------------- konec a vyhodnocení
  let lastCfg = null;
  let lastResult = null;
  function endSession() {
    if (!S || S.phase === 'ended') return;
    const total = S.timeMs ? S.timeMs : elapsed();
    S.phase = 'ended';
    clearTimers();
    cancelAnimationFrame(rafId);
    el.overlay.hidden = true;
    el.explain.hidden = true;
    el.game.classList.remove('paused');
    el.keypad.classList.add('disabled');

    const okItems = S.history.filter((h) => h.status === 'ok');
    const okMs = okItems.reduce((s, h) => s + h.ms, 0);
    const answered = S.solved + S.mistakes + S.skipped;
    const r = {
      kind: S.kind, title: S.title, skills: S.skills, plan: S.plan, count: S.count, quit: !!S.quit,
      solved: S.solved, mistakes: S.mistakes, skipped: S.skipped, done: S.done, bestStreak: S.bestStreak,
      totalMs: total, avgMs: S.solved ? okMs / S.solved : 0,
      accuracy: S.timeMs || S.kind === 'twenty' ? (answered ? S.solved / answered : 0) : S.done ? S.solved / S.done : 0,
      history: S.history, before: S.before,
    };
    P.totals.sessions++;
    const day = today();
    let dailyNow = false;
    if (S.kind === 'daily' && !S.quit && S.done >= S.count) { if (!day.daily) dailyNow = true; day.daily = true; }
    day.lvl = brainLevel();
    let rec = { record: false, prev: null };
    if ((S.kind === 'sprint' || S.kind === 'twenty') && S.solved > 0) {
      const key = recordKey(S.kind, S.skills);
      const prev = P.records[key] || null;
      const value = S.kind === 'sprint' ? S.solved : Math.round(total);
      const better = !prev || (S.kind === 'sprint' ? value > prev.value || (value === prev.value && S.mistakes < prev.mistakes) : value < prev.value);
      if (better) P.records[key] = { kind: S.kind, skills: S.skills.slice(), value, mistakes: S.mistakes, date: Date.now() };
      rec = { record: better, prev };
    }
    save();
    lastCfg = { kind: S.kind, title: S.title, skills: S.skills, count: S.count, timeMs: S.timeMs, explain: S.explain, from: S.from };
    if (S.kind === 'pasat' || S.kind === 'mem') lastCfg.mem = S.skills[0];
    lastResult = r;
    haptic('end');
    renderResults(r, rec, dailyNow);
    stopSession();
    show('results');
  }

  function renderResults(r, rec, dailyNow) {
    let badge, title;
    if (dailyNow) { badge = '🧠'; title = 'Denní trénink splněn!'; }
    else if (rec.record) { badge = '🏆'; title = 'Nový rekord!'; }
    else if (r.accuracy >= 0.95) { badge = '⚡'; title = 'Výborně!'; }
    else if (r.accuracy >= 0.8) { badge = '👍'; title = 'Dobrá práce!'; }
    else { badge = '💪'; title = r.quit ? 'Ukončeno předčasně' : 'Hotovo!'; }
    $('#resBadge').textContent = badge;
    $('#resTitle').textContent = title;
    const st = streak();
    $('#resSub').textContent = dailyNow ? '🔥 ' + st + ' ' + plural(st, 'den', 'dny', 'dní') + ' v řadě' : r.title;

    const big = $('#resBig'), label = $('#resBigLabel');
    if (r.kind === 'sprint') { big.textContent = r.solved; label.textContent = plural(r.solved, 'příklad', 'příklady', 'příkladů') + ' za minutu'; }
    else if (r.kind === 'twenty') { big.textContent = fmtClock(r.totalMs, true); label.textContent = 'čas na 20 příkladů'; }
    else { big.textContent = r.solved + '/' + r.done; label.textContent = 'správně'; }

    const cmp = $('#resCompare');
    const mv = (v) => (r.kind === 'twenty' ? fmtClock(v, true) : String(v));
    if (rec.record && rec.prev) cmp.innerHTML = 'Předchozí rekord: <b>' + mv(rec.prev.value) + '</b>';
    else if (rec.record) cmp.textContent = 'První rekord pro tenhle výběr.';
    else if (rec.prev) cmp.innerHTML = 'Tvůj rekord: <b>' + mv(rec.prev.value) + '</b>';
    else cmp.textContent = '';

    const tiles = [
      { v: Math.round(r.accuracy * 100) + ' %', l: 'Přesnost', cls: r.accuracy >= 0.9 ? 'ok' : '' },
      { v: r.solved ? fmt(r.avgMs / 1000, 1) + ' s' : '–', l: 'Průměr na příklad' },
      r.kind === 'sprint' || r.kind === 'twenty'
        ? { v: r.mistakes + r.skipped, l: 'Chyby a přeskočené', cls: r.mistakes + r.skipped ? 'bad' : 'ok' }
        : { v: r.done - r.solved, l: 'Nevyřešeno', cls: r.done - r.solved ? 'bad' : 'ok' },
      { v: r.bestStreak, l: 'Nejdelší série' },
    ];
    $('#resTiles').innerHTML = tiles.map((t) => '<div class="tile"><div class="v ' + (t.cls || '') + '">' + esc(t.v) + '</div><div class="l">' + esc(t.l) + '</div></div>').join('');

    let html = '';
    const used = new Set(r.history.map((h) => h.skill));
    const changes = Object.keys(r.before).filter((id) => used.has(id)).map((id) => ({ id, b: r.before[id], a: sk(id).r }));
    changes.sort((x, y) => (y.a - y.b) - (x.a - x.b));
    if (changes.length) {
      html += '<div class="list-title">Posun neuronů</div><div class="list">';
      html += changes.map((c) => {
        const L0 = clamp(Math.floor(c.b), 1, 10), L1 = clamp(Math.floor(c.a), 1, 10);
        const d = c.a - c.b;
        const s = BY_ID[c.id];
        const lvlTxt = L1 !== L0 ? 'úroveň ' + L0 + ' → <b>' + L1 + '</b>' : 'úroveň <b>' + L1 + '</b>';
        return '<div class="item" style="' + catVars(s.cat) + '"><span class="l"><b>' + esc(s.title) + '</b><span class="sub">' + lvlTxt + '</span></span>' +
          '<span class="r"><span class="delta ' + (d >= 0 ? 'up' : 'down') + '">' + (d >= 0 ? '▲ +' : '▼ ') + fmt(d, 2) + '</span></span></div>';
      }).join('');
      html += '</div>';
    }
    const trouble = r.history.filter((h) => h.status !== 'ok' || h.mist > 0);
    if (trouble.length) {
      html += '<div class="list-title">Na tyhle si dej pozor</div><div class="list">';
      html += trouble.slice(0, 10).map((h) => {
        const note = h.status === 'skip' ? 'přeskočeno' : h.status === 'fail' ? (h.given != null ? 'tvoje ' + fmt(h.given) : 'čas vypršel') : h.mist + '× chyba';
        return '<div class="item"><span class="l">' + esc(h.q) + ' = <b class="inl">' + esc(h.shown) + (h.unit ? ' ' + esc(h.unit) : '') + '</b><span class="sub">' + esc(BY_ID[h.skill].title + (BY_ID[h.skill].cat === 'life' && h.cap ? ' · ' + h.cap : '')) +
          '</span></span><span class="r"><span class="bad">' + esc(note) + '</span></span></div>';
      }).join('');
      html += '</div>';
    }
    const slow = r.history.filter((h) => h.status === 'ok' && !BY_ID[h.skill].seq).sort((a, b) => b.ms - a.ms).slice(0, 3);
    if (slow.length >= 3) {
      html += '<div class="list-title">Nejdéle ti trvaly</div><div class="list">';
      html += slow.map((h) => '<div class="item"><span class="l">' + esc(h.q) + ' = <b class="inl">' + esc(h.shown) + '</b></span><span class="r">' + fmt(h.ms / 1000, 1) + ' s</span></div>').join('');
      html += '</div>';
    }
    $('#resLists').innerHTML = html;
  }
  $('#resAgainBtn').addEventListener('click', () => {
    if (!lastCfg) return;
    if (lastCfg.kind === 'daily') startDaily();
    else if (lastCfg.mem) startMemory(lastCfg.mem, lastCfg.from);
    else startSession(Object.assign({}, lastCfg));
  });
  $('#resMenuBtn').addEventListener('click', () => {
    if (lastCfg && lastCfg.from === 'lesson' && lessonId) { openLesson(lessonId, backTarget); return; }
    show(lastCfg && lastCfg.from === 'setup' ? 'home' : lastTab);
  });

  // ================================================================ pokrok
  let chartSel = null;
  function renderProgress() {
    const st = streak(), best = bestStreak();
    const T = P.totals;
    let html = '<header class="page-head"><h1>Pokrok</h1></header>';
    html += '<div class="tiles" style="margin-top:4px">';
    html += tileHtml('🔥 ' + st, plural(st, 'den', 'dny', 'dní') + ' v řadě (nejvíc ' + best + ')');
    html += tileHtml(fmt(brainLevel(), 1), 'Úroveň mozku (průměr)');
    html += tileHtml(fmt(T.solved), 'Vyřešených příkladů');
    html += tileHtml(T.attempts ? Math.round((T.solved / T.attempts) * 100) + ' %' : '–', 'Celková přesnost');
    html += '</div>';

    html += '<div class="list-title">Posledních 14 dní</div><section class="card chart-card"><div class="chart-cap" id="chartCap"></div><div class="chart" id="chart"></div></section>';

    html += '<div class="list-title">Dovednosti</div><div class="list">';
    const list = SKILLS.filter((s) => practiced(s.id)).sort((a, b) => sk(b.id).r - sk(a.id).r);
    if (!list.length) html += '<div class="empty-item">Zatím nic. Začni denním tréninkem.</div>';
    html += list.map((s) => {
      const x = sk(s.id);
      const acc = x.n ? Math.round((x.ok / x.n) * 100) : 0;
      const avg = x.ok ? fmt(x.ms / x.ok / 1000, 1) + ' s' : '–';
      return '<button class="item" data-open="' + s.id + '"><span class="l"><b>' + esc(s.title) + '</b><span class="sub">' + x.n + ' ' + plural(x.n, 'pokus', 'pokusy', 'pokusů') +
        ' · přesnost ' + acc + ' %' + (s.seq ? '' : ' · ' + avg) + '</span></span>' + meterHtml(s.id) + '</button>';
    }).join('');
    html += '</div>';

    const recs = Object.values(P.records).filter((r) => r && Array.isArray(r.skills));
    if (recs.length) {
      html += '<div class="list-title">Rekordy</div><div class="list">';
      html += recs.sort((a, b) => (a.kind < b.kind ? -1 : 1)).map((r) => {
        const names = r.skills.filter((id) => BY_ID[id]).map((id) => BY_ID[id].title).join(', ');
        const val = r.kind === 'sprint' ? '<b>' + r.value + '</b> za min' : '<b>' + fmtClock(r.value, true) + '</b>';
        return '<div class="item"><span class="l"><b>' + (r.kind === 'sprint' ? 'Sprint 60 s' : '20 příkladů') + '</b><span class="sub">' + esc(names) + '</span></span><span class="r">' + val + '</span></div>';
      }).join('');
      html += '</div>';
    }

    html += '<div class="list-title">Nastavení</div><div class="list"><label class="switch-row"><span>Vibrace</span><input type="checkbox" id="hapticsToggle"' + (P.haptics ? ' checked' : '') + '><span class="switch"></span></label></div>';
    html += '<div style="margin:22px 0 8px"><button class="btn danger" id="resetBtn">Vymazat všechna data</button></div>';
    $('#progressBody').innerHTML = html;
    renderChart();

    $('#hapticsToggle').addEventListener('change', (e) => { P.haptics = e.target.checked; save(); if (P.haptics) haptic('ok'); });
    let armed = 0;
    const rb = $('#resetBtn');
    rb.addEventListener('click', () => {
      if (Date.now() - armed < 3000) {
        const h = P.haptics;
        P = { haptics: h, migrated: true };
        Store.set('profile', P);
        P = loadProfile();
        save();
        renderProgress();
        return;
      }
      armed = Date.now();
      rb.textContent = 'Opravdu? Klepni znovu';
      setTimeout(() => { if (rb.isConnected && Date.now() - armed >= 3000) rb.textContent = 'Vymazat všechna data'; }, 3100);
    });
  }
  $('#progressBody').addEventListener('click', (e) => {
    const b = e.target.closest('[data-open]');
    if (b) openLesson(b.dataset.open, 'progress');
    const bar = e.target.closest('[data-day]');
    if (bar) { chartSel = bar.dataset.day; renderChart(); }
  });
  function tileHtml(v, l) { return '<div class="tile"><div class="v">' + esc(v) + '</div><div class="l">' + esc(l) + '</div></div>'; }

  function renderChart() {
    const days = [];
    const d = new Date();
    d.setDate(d.getDate() - 13);
    for (let i = 0; i < 14; i++) {
      const k = dayKey(d);
      days.push({ k, date: new Date(d), v: (P.days[k] && P.days[k].solved) || 0 });
      d.setDate(d.getDate() + 1);
    }
    const W = 336, H = 120, top = 16, base = 96, bw = 16, gap = (W - 14 * bw) / 14;
    const max = Math.max(10, ...days.map((x) => x.v));
    const tk = dayKey();
    const sel = chartSel && days.some((x) => x.k === chartSel) ? chartSel : tk;
    let svg = '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="Vyřešené příklady za posledních 14 dní">';
    svg += '<line class="base" x1="0" x2="' + W + '" y1="' + base + '" y2="' + base + '"/>';
    days.forEach((x, i) => {
      const xx = gap / 2 + i * (bw + gap);
      const h = x.v ? Math.max(3, ((base - top) * x.v) / max) : 0;
      const y = base - h;
      const r = Math.min(4, h);
      const cls = 'bar' + (x.k === tk ? ' today' : '') + (x.k === sel && sel !== tk ? ' sel' : '');
      if (h) svg += '<path class="' + cls + '" d="M' + xx + ' ' + base + 'V' + (y + r) + 'Q' + xx + ' ' + y + ' ' + (xx + r) + ' ' + y + 'H' + (xx + bw - r) + 'Q' + (xx + bw) + ' ' + y + ' ' + (xx + bw) + ' ' + (y + r) + 'V' + base + 'Z"/>';
      if (x.v && (x.k === sel || x.v === max)) svg += '<text class="val" x="' + (xx + bw / 2) + '" y="' + (y - 5) + '">' + x.v + '</text>';
      if (i % 2 === 1 || x.k === tk) svg += '<text x="' + (xx + bw / 2) + '" y="' + (base + 14) + '">' + x.date.getDate() + '.</text>';
      svg += '<rect class="hit" data-day="' + x.k + '" x="' + (xx - gap / 2) + '" y="0" width="' + (bw + gap) + '" height="' + H + '"/>';
    });
    svg += '</svg>';
    $('#chart').innerHTML = svg;
    const s = days.find((x) => x.k === sel);
    const sd = P.days[sel];
    $('#chartCap').innerHTML = (sel === tk ? 'Dnes' : s.date.getDate() + '. ' + (s.date.getMonth() + 1) + '.') + ': <b>' + s.v + '</b> ' +
      plural(s.v, 'příklad', 'příklady', 'příkladů') + (sd && sd.daily ? ' · denní trénink ✓' : '');
  }

  // ================================================================ klávesnice a tlačítko Zpět
  $$('.key').forEach((k) => {
    const up = () => k.classList.remove('down');
    k.addEventListener('pointerdown', (e) => {
      e.preventDefault();
      k.classList.add('down');
      setTimeout(up, 220);
      press(k.dataset.key);
    });
    k.addEventListener('pointerup', up);
    k.addEventListener('pointercancel', up);
    k.addEventListener('pointerleave', up);
  });
  document.addEventListener('keydown', (e) => {
    if (current === 'game') {
      if (/^[0-9]$/.test(e.key)) press(e.key);
      else if (e.key === ',' || e.key === '.') press(',');
      else if (e.key === 'Backspace') press('del');
      else if (e.key === 'Enter') { if (S && S.phase === 'paused') resume(); else press('ok'); }
      else if (e.key === 'Escape') handleBack();
    } else if (e.key === 'Escape') handleBack();
  });
  document.addEventListener('contextmenu', (e) => e.preventDefault());

  // Vrací true, když aplikace Zpět zpracovala sama.
  function handleBack() {
    if (current === 'game') {
      if (!S) { show(lastTab); return true; }
      if (S.phase === 'explain') continueExplain();
      else if (S.phase === 'running' || S.phase === 'countdown') pause();
      else if (S.phase === 'paused') resume();
      return true;
    }
    if (current === 'lesson' || current === 'setup') { show(backTarget && TABS.indexOf(backTarget) !== -1 ? backTarget : lastTab); return true; }
    if (current === 'results') { $('#resMenuBtn').click(); return true; }
    if (current === 'home') return false;
    show('home');
    return true;
  }
  window.onAndroidBack = handleBack;
  window.onAndroidPause = () => { if (current === 'game') pause(); };
  document.addEventListener('visibilitychange', () => { if (document.hidden && current === 'game') pause(); });

  // ================================================================ start
  save();
  show('home');

  // Pro testy v prohlížeči.
  window.__app = {
    get S() { return S; }, get P() { return P; }, get lastResult() { return lastResult; },
    dailyPlan, judge, lvl, openLesson,
  };
})();
