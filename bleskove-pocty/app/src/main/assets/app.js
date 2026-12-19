'use strict';
(function () {
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => Array.from(r.querySelectorAll(s));
  const now = () => performance.now();
  const bridge = typeof window.Android !== 'undefined' ? window.Android : null;

  // ---------------------------------------------------------------- úložiště
  // V aplikaci se ukládá přes nativní SharedPreferences, v prohlížeči do localStorage.
  const Store = {
    get(key, fallback) {
      try {
        const raw = bridge ? bridge.load(key) : localStorage.getItem(key);
        return raw == null ? fallback : JSON.parse(raw);
      } catch (e) {
        return fallback;
      }
    },
    set(key, value) {
      try {
        const raw = JSON.stringify(value);
        if (bridge) bridge.save(key, raw);
        else localStorage.setItem(key, raw);
      } catch (e) { /* nic */ }
    },
  };

  // ---------------------------------------------------------------- definice
  const OPS = {
    add: { sym: '+' },
    sub: { sym: '−' },
    mul: { sym: '×' },
    div: { sym: '÷' },
  };
  const OP_ORDER = ['add', 'sub', 'mul', 'div'];

  const DIFFS = {
    easy: { name: 'Lehká', hint: 'Sčítání a odčítání do 20, malá násobilka.' },
    medium: { name: 'Střední', hint: 'Dvouciferná čísla, násobení až do 12 × 19.' },
    hard: { name: 'Těžká', hint: 'Trojciferná čísla, násobení dvouciferných čísel.' },
  };
  const DIFF_ORDER = ['easy', 'medium', 'hard'];

  const MODES = {
    sprint: { name: '60 s', hint: 'Kolik příkladů stihneš vyřešit za minutu?' },
    twenty: { name: '20 příkladů', hint: 'Vyřeš 20 příkladů co nejrychleji.' },
    free: { name: 'Volně', hint: 'Bez časového limitu, ukonči, kdy chceš. Nepočítá se do rekordů.' },
  };
  const MODE_ORDER = ['sprint', 'twenty', 'free'];

  const SPRINT_MS = 60000;
  const TWENTY_N = 20;
  const MAX_INPUT = 6;

  const rnd = (a, b) => a + Math.floor(Math.random() * (b - a + 1));

  // Každý generátor vrací [a, b, výsledek]. Výsledky jsou vždy kladná celá čísla.
  const GEN = {
    easy: {
      add: () => { const a = rnd(1, 10), b = rnd(1, 10); return [a, b, a + b]; },
      sub: () => { const a = rnd(2, 20), b = rnd(1, Math.min(a - 1, 10)); return [a, b, a - b]; },
      mul: () => { const a = rnd(2, 10), b = rnd(2, 10); return [a, b, a * b]; },
      div: () => { const b = rnd(2, 10), q = rnd(2, 10); return [b * q, b, q]; },
    },
    medium: {
      add: () => { const a = rnd(10, 99), b = rnd(10, 99); return [a, b, a + b]; },
      sub: () => { const a = rnd(20, 99), b = rnd(10, a - 1); return [a, b, a - b]; },
      mul: () => { const a = rnd(3, 12), b = rnd(6, 19); return [a, b, a * b]; },
      div: () => { const b = rnd(3, 12), q = rnd(3, 19); return [b * q, b, q]; },
    },
    hard: {
      add: () => { const a = rnd(100, 999), b = rnd(100, 999); return [a, b, a + b]; },
      sub: () => { const a = rnd(300, 999), b = rnd(100, a - 1); return [a, b, a - b]; },
      mul: () => {
        if (Math.random() < 0.5) { const a = rnd(12, 99), b = rnd(3, 9); return [a, b, a * b]; }
        const a = rnd(11, 29), b = rnd(11, 29); return [a, b, a * b];
      },
      div: () => { const b = rnd(4, 19), q = rnd(6, 29); return [b * q, b, q]; },
    },
  };

  function makeProblem(diff, ops, recent) {
    let p;
    let tries = 0;
    do {
      const op = ops[Math.floor(Math.random() * ops.length)];
      let [a, b, answer] = GEN[diff][op]();
      if ((op === 'add' || op === 'mul') && Math.random() < 0.5) [a, b] = [b, a];
      p = { a, b, op, answer, text: a + ' ' + OPS[op].sym + ' ' + b };
      tries++;
    } while (recent.indexOf(p.text) !== -1 && tries < 25);
    return p;
  }

  // ---------------------------------------------------------------- formátování
  const fmtDec = (x, d = 1) => x.toFixed(d).replace('.', ',');
  function fmtClock(ms, tenths) {
    const t = Math.max(0, ms);
    const m = Math.floor(t / 60000);
    const s = Math.floor(t / 1000) % 60;
    let out = m + ':' + String(s).padStart(2, '0');
    if (tenths) out += ',' + (Math.floor(t / 100) % 10);
    return out;
  }
  const fmtSec = (ms) => fmtDec(ms / 1000) + ' s';
  function plural(n, one, few, many) {
    const a = Math.abs(n);
    if (a === 1) return one;
    if (a >= 2 && a <= 4) return few;
    return many;
  }
  const opsLabel = (ops) => ops.map((o) => OPS[o].sym).join(' ');
  const configLabel = (c) => DIFFS[c.diff].name + ' · ' + opsLabel(c.ops) + ' · ' + MODES[c.mode].name;
  function fmtDate(ts) {
    const d = new Date(ts);
    return d.getDate() + '. ' + (d.getMonth() + 1) + '. ' + d.getHours() + ':' + String(d.getMinutes()).padStart(2, '0');
  }
  function esc(s) {
    return String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  }

  // ---------------------------------------------------------------- nastavení a statistiky
  const DEFAULT_SETTINGS = { ops: ['add', 'sub', 'mul'], diff: 'medium', mode: 'sprint', haptics: true };
  let settings = Object.assign({}, DEFAULT_SETTINGS, Store.get('settings', {}));
  settings.ops = OP_ORDER.filter((o) => Array.isArray(settings.ops) && settings.ops.indexOf(o) !== -1);
  if (!settings.ops.length) settings.ops = DEFAULT_SETTINGS.ops.slice();
  if (!DIFFS[settings.diff]) settings.diff = DEFAULT_SETTINGS.diff;
  if (!MODES[settings.mode]) settings.mode = DEFAULT_SETTINGS.mode;
  const saveSettings = () => Store.set('settings', settings);

  function emptyStats() {
    return { games: 0, solved: 0, mistakes: 0, skipped: 0, timeMs: 0, records: {}, recent: [] };
  }
  function loadStats() {
    const s = Object.assign(emptyStats(), Store.get('stats', {}));
    if (!s.records || typeof s.records !== 'object') s.records = {};
    if (!Array.isArray(s.recent)) s.recent = [];
    return s;
  }
  const configKey = (c) => c.mode + '|' + c.diff + '|' + c.ops.join(',');

  function haptic(kind) {
    if (!settings.haptics) return;
    try {
      if (bridge && bridge.haptic) bridge.haptic(kind);
      else if (navigator.vibrate) navigator.vibrate(kind === 'error' ? [25, 40, 25] : kind === 'tap' ? 6 : 15);
    } catch (e) { /* nic */ }
  }

  // ---------------------------------------------------------------- navigace
  let current = 'home';
  function show(id) {
    $$('.screen').forEach((s) => s.classList.toggle('active', s.id === id));
    current = id;
    if (id === 'home') renderHome();
    if (id === 'stats') renderStats();
    const sc = $('#' + id + ' .scroll');
    if (sc) sc.scrollTop = 0;
  }

  // ---------------------------------------------------------------- domovská obrazovka
  let opsHintTimer = 0;
  function renderHome() {
    $$('.op').forEach((b) => b.classList.toggle('on', settings.ops.indexOf(b.dataset.op) !== -1));
    $$('.seg').forEach((seg) => {
      const val = settings[seg.dataset.setting];
      $$('button', seg).forEach((b) => b.classList.toggle('on', b.dataset.val === val));
    });
    $('#diffHint').textContent = DIFFS[settings.diff].hint;
    $('#modeHint').textContent = MODES[settings.mode].hint;
    $('#hapticsToggle').checked = !!settings.haptics;

    const line = $('#recordLine');
    if (settings.mode === 'free') {
      line.textContent = 'Volný trénink, bez rekordů.';
      return;
    }
    const rec = loadStats().records[configKey(settings)];
    if (!rec) line.textContent = 'Pro tohle nastavení zatím nemáš rekord.';
    else if (settings.mode === 'sprint') line.innerHTML = 'Rekord: <b>' + rec.value + '</b> ' + plural(rec.value, 'příklad', 'příklady', 'příkladů') + ' za minutu';
    else line.innerHTML = 'Rekord: <b>' + fmtClock(rec.value, true) + '</b> na 20 příkladů';
  }

  $$('.op').forEach((b) => b.addEventListener('click', () => {
    const op = b.dataset.op;
    const i = settings.ops.indexOf(op);
    const hint = $('#opsHint');
    if (i !== -1) {
      if (settings.ops.length === 1) {
        hint.textContent = 'Aspoň jedna operace musí zůstat vybraná.';
        hint.classList.add('warn');
        clearTimeout(opsHintTimer);
        opsHintTimer = setTimeout(() => {
          hint.textContent = 'Můžeš jich vybrat víc – budou se míchat.';
          hint.classList.remove('warn');
        }, 2200);
        haptic('error');
        return;
      }
      settings.ops.splice(i, 1);
    } else {
      settings.ops.push(op);
    }
    settings.ops = OP_ORDER.filter((o) => settings.ops.indexOf(o) !== -1);
    saveSettings();
    renderHome();
  }));

  $$('.seg').forEach((seg) => $$('button', seg).forEach((b) => b.addEventListener('click', () => {
    settings[seg.dataset.setting] = b.dataset.val;
    saveSettings();
    renderHome();
  })));

  $('#hapticsToggle').addEventListener('change', (e) => {
    settings.haptics = e.target.checked;
    saveSettings();
    if (settings.haptics) haptic('ok');
  });

  $('#startBtn').addEventListener('click', () => newGame());
  $('#statsBtn').addEventListener('click', () => show('stats'));

  // ---------------------------------------------------------------- hra
  const el = {
    game: $('#game'),
    timer: $('#timer'),
    score: $('#score'),
    bar: $('#bar'),
    progress: $('.progress'),
    streak: $('#streak'),
    card: $('#problemCard'),
    text: $('#problemText'),
    answer: $('#answer'),
    keypad: $('#keypad'),
    overlay: $('#pauseOverlay'),
  };

  let game = null;
  let rafId = 0;

  function newGame() {
    stopGame();
    game = {
      mode: settings.mode,
      diff: settings.diff,
      ops: settings.ops.slice(),
      phase: 'countdown', // countdown | running | paused | ended
      pausedFrom: null,
      tStart: 0, tBefore: 0, // celkový čas
      pStart: 0, pBefore: 0, // čas aktuálního příkladu
      problem: null,
      input: '',
      wrong: false,
      locked: false,
      solved: 0, mistakes: 0, skipped: 0,
      streak: 0, bestStreak: 0,
      pMistakes: 0,
      history: [],
      recent: [],
      timers: [],
    };
    el.game.classList.remove('paused');
    el.overlay.hidden = true;
    el.progress.classList.toggle('hidden', game.mode === 'free');
    el.bar.classList.remove('low');
    el.timer.classList.remove('low');
    el.bar.style.transform = game.mode === 'twenty' ? 'scaleX(0)' : 'scaleX(1)';
    el.timer.textContent = game.mode === 'sprint' ? '60' : '0:00';
    renderHud();
    show('game');
    runCountdown();
  }

  function later(fn, ms) {
    const g = game;
    const id = setTimeout(() => { if (game === g) fn(); }, ms);
    g.timers.push(id);
    return id;
  }

  function stopGame() {
    if (!game) return;
    game.timers.forEach(clearTimeout);
    cancelAnimationFrame(rafId);
    game = null;
  }

  function runCountdown() {
    el.keypad.classList.add('disabled');
    el.card.classList.add('countdown');
    el.card.classList.remove('ok', 'shake');
    el.answer.textContent = '';
    const steps = ['3', '2', '1'];
    let i = 0;
    const tick = () => {
      if (game.phase !== 'countdown') return;
      if (i < steps.length) {
        setProblemText(steps[i++]);
        later(tick, 550);
      } else {
        begin();
      }
    };
    tick();
  }

  function begin() {
    game.phase = 'running';
    game.tStart = now();
    game.tBefore = 0;
    el.card.classList.remove('countdown');
    el.keypad.classList.remove('disabled');
    nextProblem();
    loop();
  }

  const elapsed = () => game.tBefore + (game.phase === 'running' ? now() - game.tStart : 0);
  const pElapsed = () => game.pBefore + (game.phase === 'running' ? now() - game.pStart : 0);

  function nextProblem() {
    game.problem = makeProblem(game.diff, game.ops, game.recent);
    game.recent.push(game.problem.text);
    if (game.recent.length > 8) game.recent.shift();
    game.input = '';
    game.wrong = false;
    game.locked = false;
    game.pMistakes = 0;
    game.pBefore = 0;
    game.pStart = now();
    setProblemText(game.problem.text);
    renderAnswer();
    renderHud();
  }

  function setProblemText(t) {
    el.text.textContent = t;
    el.text.classList.remove('pop');
    void el.text.offsetWidth; // restart animace
    el.text.classList.add('pop');
  }

  function renderAnswer(reveal) {
    const a = el.answer;
    a.classList.remove('wrong', 'reveal', 'empty');
    if (reveal != null) {
      a.textContent = reveal;
      a.classList.add('reveal');
    } else if (game.input === '') {
      a.textContent = '?';
      a.classList.add('empty');
    } else {
      a.textContent = game.input;
      if (game.wrong) a.classList.add('wrong');
    }
  }

  let lastTimerText = '';
  function renderTimer() {
    const t = elapsed();
    let txt;
    if (game.mode === 'sprint') {
      const left = Math.max(0, SPRINT_MS - t);
      txt = String(Math.ceil(left / 1000));
      el.bar.style.transform = 'scaleX(' + (left / SPRINT_MS) + ')';
      const low = left <= 10000;
      el.timer.classList.toggle('low', low);
      el.bar.classList.toggle('low', low);
    } else {
      txt = fmtClock(t, game.mode === 'twenty');
    }
    if (txt !== lastTimerText) {
      el.timer.textContent = txt;
      lastTimerText = txt;
    }
  }

  function renderHud() {
    if (!game) return;
    if (game.mode === 'twenty') {
      el.score.textContent = game.solved + '/' + TWENTY_N;
      el.bar.style.transform = 'scaleX(' + (game.solved / TWENTY_N) + ')';
    } else {
      el.score.textContent = '✓ ' + game.solved;
    }
    const s = game.streak;
    el.streak.classList.toggle('show', s >= 3);
    if (s >= 3) el.streak.textContent = '🔥 ' + s + ' v řadě';
  }

  function loop() {
    cancelAnimationFrame(rafId);
    lastTimerText = '';
    const step = () => {
      if (!game || game.phase !== 'running') return;
      if (game.mode === 'sprint' && elapsed() >= SPRINT_MS) {
        endGame();
        return;
      }
      renderTimer();
      rafId = requestAnimationFrame(step);
    };
    rafId = requestAnimationFrame(step);
  }

  function press(key) {
    if (!game || game.phase !== 'running' || game.locked) return;
    if (game.mode === 'sprint' && elapsed() >= SPRINT_MS) {
      endGame();
      return;
    }
    if (key === 'skip') {
      skip();
      return;
    }
    if (key === 'del') {
      if (game.wrong) {
        game.input = '';
        game.wrong = false;
      } else {
        game.input = game.input.slice(0, -1);
      }
      haptic('tap');
      renderAnswer();
      return;
    }
    // číslice
    if (game.wrong) {
      game.input = '';
      game.wrong = false;
    }
    if (game.input.length >= MAX_INPUT) return;
    game.input += key;
    const ans = String(game.problem.answer);
    if (game.input === ans) {
      correct();
    } else if (game.input.length >= ans.length) {
      wrong();
    } else {
      haptic('tap');
      renderAnswer();
    }
  }

  function correct() {
    const p = game.problem;
    game.history.push({ text: p.text, answer: p.answer, ms: pElapsed(), mistakes: game.pMistakes, skipped: false });
    game.solved++;
    game.streak++;
    if (game.streak > game.bestStreak) game.bestStreak = game.streak;
    haptic('ok');
    el.card.classList.remove('shake');
    el.card.classList.add('ok');
    later(() => el.card.classList.remove('ok'), 160);
    if (game.mode === 'twenty' && game.solved >= TWENTY_N) {
      renderHud();
      endGame();
      return;
    }
    nextProblem();
  }

  function wrong() {
    game.mistakes++;
    game.pMistakes++;
    game.streak = 0;
    game.wrong = true;
    haptic('error');
    renderAnswer();
    renderHud();
    el.card.classList.remove('ok', 'shake');
    void el.card.offsetWidth;
    el.card.classList.add('shake');
    later(() => el.card.classList.remove('shake'), 340);
  }

  function skip() {
    const p = game.problem;
    game.history.push({ text: p.text, answer: p.answer, ms: pElapsed(), mistakes: game.pMistakes, skipped: true });
    game.skipped++;
    game.streak = 0;
    game.locked = true;
    haptic('tap');
    renderAnswer(String(p.answer));
    renderHud();
    later(() => nextProblem(), 800);
  }

  // ---------------------------------------------------------------- pauza
  function pause() {
    if (!game || (game.phase !== 'running' && game.phase !== 'countdown')) return;
    if (game.phase === 'running') {
      game.tBefore = elapsed();
      game.pBefore = pElapsed();
    }
    game.pausedFrom = game.phase;
    game.phase = 'paused';
    cancelAnimationFrame(rafId);
    // Zastavit odložené akce (odpočet, přechod po přeskočení); po návratu se obnoví.
    game.timers.forEach(clearTimeout);
    game.timers = [];
    if (game.locked) game.pendingNext = true;
    el.card.classList.remove('ok', 'shake');
    el.game.classList.add('paused');
    $('#pauseInfo').textContent = game.mode === 'free'
      ? 'Můžeš pokračovat, nebo hru ukončit a podívat se na výsledek.'
      : 'Čas stojí. Při ukončení se hra nezapočítá.';
    $('#quitBtn').textContent = game.mode === 'free' && game.solved > 0 ? 'Ukončit a vyhodnotit' : 'Ukončit hru';
    el.overlay.hidden = false;
  }

  function resume() {
    if (!game || game.phase !== 'paused') return;
    el.overlay.hidden = true;
    el.game.classList.remove('paused');
    if (game.pausedFrom === 'countdown') {
      game.phase = 'countdown';
      runCountdown();
      return;
    }
    game.phase = 'running';
    game.tStart = now();
    game.pStart = now();
    if (game.pendingNext) {
      game.pendingNext = false;
      nextProblem();
    }
    loop();
  }

  function quitGame() {
    if (game && game.mode === 'free' && game.solved > 0) {
      // Hra je v pauze, tBefore drží odehraný čas; endGame ho změří jako běžící.
      game.phase = 'running';
      game.tStart = now();
      endGame();
      return;
    }
    stopGame();
    show('home');
  }

  $('#pauseBtn').addEventListener('click', () => pause());
  $('#resumeBtn').addEventListener('click', () => resume());
  $('#quitBtn').addEventListener('click', () => quitGame());

  // ---------------------------------------------------------------- konec hry a vyhodnocení
  let lastResult = null;

  function endGame() {
    if (!game || game.phase === 'ended') return;
    const total = game.mode === 'sprint' ? SPRINT_MS : elapsed();
    game.phase = 'ended';
    game.timers.forEach(clearTimeout);
    cancelAnimationFrame(rafId);
    el.keypad.classList.add('disabled');
    el.overlay.hidden = true;
    el.game.classList.remove('paused');

    const solvedItems = game.history.filter((h) => !h.skipped);
    const solvedMs = solvedItems.reduce((s, h) => s + h.ms, 0);
    const answered = game.solved + game.mistakes + game.skipped;
    const r = {
      mode: game.mode,
      diff: game.diff,
      ops: game.ops,
      solved: game.solved,
      mistakes: game.mistakes,
      skipped: game.skipped,
      bestStreak: game.bestStreak,
      totalMs: total,
      solvedMs,
      avgMs: game.solved ? solvedMs / game.solved : 0,
      accuracy: answered ? game.solved / answered : 0,
      history: game.history,
    };
    const saved = saveResult(r);
    lastResult = r;
    haptic('end');
    renderResults(r, saved);
    stopGame();
    show('results');
  }

  function saveResult(r) {
    const stats = loadStats();
    stats.games++;
    stats.solved += r.solved;
    stats.mistakes += r.mistakes;
    stats.skipped += r.skipped;
    stats.timeMs += Math.round(r.solvedMs);

    let record = false;
    let prev = null;
    if (r.mode !== 'free' && r.solved > 0) {
      const key = configKey(r);
      prev = stats.records[key] || null;
      if (r.mode === 'sprint') {
        record = !prev || r.solved > prev.value || (r.solved === prev.value && r.mistakes < prev.mistakes);
      } else if (r.mode === 'twenty' && r.solved >= TWENTY_N) {
        record = !prev || r.totalMs < prev.value;
      }
      if (record) {
        stats.records[key] = {
          mode: r.mode, diff: r.diff, ops: r.ops,
          value: r.mode === 'sprint' ? r.solved : Math.round(r.totalMs),
          mistakes: r.mistakes,
          date: Date.now(),
        };
      }
    }
    stats.recent.unshift({
      date: Date.now(), mode: r.mode, diff: r.diff, ops: r.ops,
      solved: r.solved, mistakes: r.mistakes, skipped: r.skipped,
      totalMs: Math.round(r.totalMs), record,
    });
    stats.recent = stats.recent.slice(0, 15);
    Store.set('stats', stats);
    return { record, prev };
  }

  function mainValue(mode, value) {
    return mode === 'twenty' ? fmtClock(value, true) : String(value);
  }

  function renderResults(r, saved) {
    const { record, prev } = saved;
    $('#resBadge').textContent = record ? '🏆' : r.accuracy >= 0.95 ? '⚡' : r.accuracy >= 0.8 ? '👍' : '💪';
    $('#resTitle').textContent = record ? 'Nový rekord!' : r.accuracy >= 0.95 ? 'Výborně!' : r.accuracy >= 0.8 ? 'Dobrá práce!' : 'Hotovo!';
    $('#resConfig').textContent = configLabel(r);

    const big = $('#resBig');
    const label = $('#resBigLabel');
    if (r.mode === 'sprint') {
      big.textContent = r.solved;
      label.textContent = plural(r.solved, 'příklad', 'příklady', 'příkladů') + ' za minutu';
    } else if (r.mode === 'twenty') {
      big.textContent = fmtClock(r.totalMs, true);
      label.textContent = 'čas na 20 příkladů';
    } else {
      big.textContent = r.solved;
      label.textContent = plural(r.solved, 'příklad', 'příklady', 'příkladů') + ' za ' + fmtClock(r.totalMs, false);
    }

    const cmp = $('#resCompare');
    if (r.mode === 'free') cmp.textContent = '';
    else if (record && prev) cmp.innerHTML = 'Předchozí rekord: <b>' + mainValue(r.mode, prev.value) + '</b>';
    else if (record) cmp.textContent = 'První rekord pro tohle nastavení.';
    else if (prev) cmp.innerHTML = 'Tvůj rekord: <b>' + mainValue(r.mode, prev.value) + '</b>';
    else cmp.textContent = '';

    const tiles = [
      { v: Math.round(r.accuracy * 100) + ' %', l: 'Přesnost', cls: r.accuracy >= 0.9 ? 'ok' : '' },
      { v: r.solved ? fmtSec(r.avgMs) : '–', l: 'Průměr na příklad' },
      { v: r.mistakes, l: plural(r.mistakes, 'Chyba', 'Chyby', 'Chyb'), cls: r.mistakes ? 'bad' : 'ok' },
      { v: r.bestStreak, l: 'Nejdelší série' },
    ];
    if (r.skipped) tiles.push({ v: r.skipped, l: 'Přeskočeno', cls: 'bad' });
    $('#resTiles').innerHTML = tiles.map((t) =>
      '<div class="tile"><div class="v ' + (t.cls || '') + '">' + esc(t.v) + '</div><div class="l">' + esc(t.l) + '</div></div>'
    ).join('');

    let html = '';
    const trouble = r.history.filter((h) => h.skipped || h.mistakes > 0);
    if (trouble.length) {
      html += '<div class="list-title">Na tyhle si dej pozor</div><div class="list">';
      html += trouble.slice(0, 8).map((h) => {
        const note = h.skipped ? '<span class="bad">přeskočeno</span>' : '<span class="bad">' + h.mistakes + '× chyba</span>';
        return '<div class="item"><span>' + esc(h.text) + ' = <b>' + h.answer + '</b></span><span class="r">' + note + '</span></div>';
      }).join('');
      html += '</div>';
    }
    const slow = r.history.filter((h) => !h.skipped).sort((a, b) => b.ms - a.ms).slice(0, 3);
    if (slow.length >= 3) {
      html += '<div class="list-title">Nejdéle ti trvaly</div><div class="list">';
      html += slow.map((h) =>
        '<div class="item"><span>' + esc(h.text) + ' = <b>' + h.answer + '</b></span><span class="r">' + fmtSec(h.ms) + '</span></div>'
      ).join('');
      html += '</div>';
    }
    $('#resLists').innerHTML = html;
  }

  $('#resAgainBtn').addEventListener('click', () => newGame());
  $('#resMenuBtn').addEventListener('click', () => show('home'));

  // ---------------------------------------------------------------- statistiky
  let resetArmed = 0;
  function renderStats() {
    const s = loadStats();
    const answered = s.solved + s.mistakes + s.skipped;
    let html = '<div class="tiles" style="margin-top:6px">';
    html += tile(s.games, plural(s.games, 'Odehraná hra', 'Odehrané hry', 'Odehraných her'));
    html += tile(s.solved, 'Vyřešených příkladů');
    html += tile(answered ? Math.round((s.solved / answered) * 100) + ' %' : '–', 'Celková přesnost');
    html += tile(s.solved ? fmtSec(s.timeMs / s.solved) : '–', 'Průměr na příklad');
    html += '</div>';

    const recs = Object.values(s.records).filter((r) => r && MODES[r.mode] && DIFFS[r.diff] && Array.isArray(r.ops));
    recs.sort((a, b) =>
      MODE_ORDER.indexOf(a.mode) - MODE_ORDER.indexOf(b.mode) ||
      DIFF_ORDER.indexOf(a.diff) - DIFF_ORDER.indexOf(b.diff) ||
      a.ops.length - b.ops.length);
    html += '<div class="list-title">Rekordy</div><div class="list">';
    if (!recs.length) html += '<div class="empty-item">Zatím žádné. Zahraj si režim 60 s nebo 20 příkladů.</div>';
    html += recs.map((r) => {
      const val = r.mode === 'sprint'
        ? '<b>' + r.value + '</b> ' + plural(r.value, 'příklad', 'příklady', 'příkladů')
        : '<b>' + fmtClock(r.value, true) + '</b>';
      return '<div class="item"><span>' + esc(MODES[r.mode].name) + ' · ' + esc(DIFFS[r.diff].name) +
        '<span class="sub">' + esc(opsLabel(r.ops)) + ' · ' + fmtDate(r.date) + '</span></span><span class="r">' + val + '</span></div>';
    }).join('');
    html += '</div>';

    html += '<div class="list-title">Poslední hry</div><div class="list">';
    if (!s.recent.length) html += '<div class="empty-item">Zatím jsi nic nehrál/a.</div>';
    html += s.recent.filter((g) => MODES[g.mode] && DIFFS[g.diff]).map((g) => {
      const main = g.mode === 'twenty'
        ? '<b>' + fmtClock(g.totalMs, true) + '</b>'
        : '<b>' + g.solved + '</b> ✓';
      const errs = g.mistakes ? ' · <span class="bad">' + g.mistakes + ' ✗</span>' : '';
      return '<div class="item"><span>' + (g.record ? '🏆 ' : '') + esc(configLabel(g)) +
        '<span class="sub">' + fmtDate(g.date) + '</span></span><span class="r">' + main + errs + '</span></div>';
    }).join('');
    html += '</div>';

    html += '<div class="stats-actions"><button class="btn danger" id="resetBtn">Vymazat statistiky</button></div>';
    $('#statsBody').innerHTML = html;

    const btn = $('#resetBtn');
    btn.addEventListener('click', () => {
      if (Date.now() - resetArmed < 3000) {
        Store.set('stats', emptyStats());
        resetArmed = 0;
        renderStats();
        return;
      }
      resetArmed = Date.now();
      btn.textContent = 'Opravdu vymazat? Klepni znovu';
      setTimeout(() => {
        if (btn.isConnected && Date.now() - resetArmed >= 3000) btn.textContent = 'Vymazat statistiky';
      }, 3100);
    });
  }
  function tile(v, l) {
    return '<div class="tile"><div class="v">' + esc(v) + '</div><div class="l">' + esc(l) + '</div></div>';
  }
  $('#statsBackBtn').addEventListener('click', () => show('home'));

  // ---------------------------------------------------------------- vstup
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
    k.addEventListener('contextmenu', (e) => e.preventDefault());
  });

  document.addEventListener('keydown', (e) => {
    if (current === 'game') {
      if (/^[0-9]$/.test(e.key)) press(e.key);
      else if (e.key === 'Backspace') press('del');
      else if (e.key === 'Escape') handleBack();
      else if (e.key === 'Enter' && game && game.phase === 'paused') resume();
    } else if (e.key === 'Escape') {
      handleBack();
    }
  });
  document.addEventListener('contextmenu', (e) => e.preventDefault());

  // Tlačítko Zpět na Androidu. Vrací true, pokud ho aplikace zpracovala.
  function handleBack() {
    if (current === 'game') {
      if (!game) { show('home'); return true; }
      if (game.phase === 'running' || game.phase === 'countdown') pause();
      else if (game.phase === 'paused') resume();
      return true;
    }
    if (current === 'home') return false;
    show('home');
    return true;
  }
  window.onAndroidBack = handleBack;
  window.onAndroidPause = () => { if (current === 'game') pause(); };
  document.addEventListener('visibilitychange', () => {
    if (document.hidden && current === 'game') pause();
  });

  // ---------------------------------------------------------------- start
  saveSettings();
  renderHome();

  // Pro testy v prohlížeči.
  window.__app = { makeProblem, GEN, get game() { return game; }, get lastResult() { return lastResult; } };
})();
