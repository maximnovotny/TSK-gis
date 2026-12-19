'use strict';
/*
 * Obsah aplikace: dovednosti (triky), jejich lekce a generátory příkladů.
 * Každý generátor dostane úroveň 1–10 a vrátí příklad:
 *   { q, cap?, unit?, answer, approx?, tol? (relativní), tolAbs?, dec?, steps: [...] }
 * steps je rozbor řešení přesně tohoto příkladu pomocí daného triku.
 */
(function () {
  const rnd = (a, b) => a + Math.floor(Math.random() * (b - a + 1));
  const pick = (arr) => arr[Math.floor(Math.random() * arr.length)];
  const lv = (L, arr) => arr[Math.max(1, Math.min(arr.length, L)) - 1];
  const pad2 = (n) => String(n).padStart(2, '0');
  const gcd = (a, b) => (b ? gcd(b, a % b) : a);

  // Číslo po česku: desetinná čárka, mezery v tisících (od pěti číslic).
  function fmt(x, maxDec) {
    if (typeof x !== 'number' || !isFinite(x)) return '–';
    if (maxDec === undefined) maxDec = 3;
    let s = Math.abs(x).toFixed(maxDec);
    if (s.indexOf('.') !== -1) s = s.replace(/0+$/, '').replace(/\.$/, '');
    const neg = x < 0 && parseFloat(s) !== 0;
    let [i, d] = s.split('.');
    if (i.length > 4) i = i.replace(/\B(?=(\d{3})+(?!\d))/g, '\u00a0');
    return (neg ? '−' : '') + i + (d ? ',' + d : '');
  }
  // Přesnost zobrazení podle velikosti čísla.
  function fmtAuto(x) {
    const a = Math.abs(x);
    return fmt(x, a >= 1000 ? 0 : a >= 100 ? 1 : a >= 10 ? 2 : 3);
  }
  const SUP = '⁰¹²³⁴⁵⁶⁷⁸⁹';
  const sup = (n) => String(n).split('').map((d) => SUP[+d]).join('');
  const sgn = (v) => (v >= 0 ? '+' + fmt(v) : '−' + fmt(-v));

  // 475 -> [400, 70, 5]
  function parts(n) {
    const s = String(n);
    const out = [];
    for (let i = 0; i < s.length; i++) {
      const d = +s[i];
      if (d) out.push(d * Math.pow(10, s.length - 1 - i));
    }
    return out;
  }
  const dr = (n) => (n === 0 ? 0 : 1 + ((n - 1) % 9));
  function drText(n) {
    let cur = n;
    const chain = [];
    while (cur >= 10) {
      const ds = String(cur).split('');
      const sum = ds.reduce((a, d) => a + +d, 0);
      chain.push(ds.join(' + ') + ' = ' + sum);
      cur = sum;
    }
    return chain.length ? fmt(n) + ': ' + chain.join(' → ') : fmt(n) + ' je už jednociferné';
  }
  function roundSig(v, s) {
    if (v === 0) return 0;
    const digits = Math.floor(Math.log10(Math.abs(v))) + 1;
    const f = Math.pow(10, digits - s);
    return Math.round(v / f) * f;
  }
  function halves(v, k) {
    const out = [];
    for (let i = 0; i < k; i++) { v /= 2; out.push(fmt(v)); }
    return out.join(' → ');
  }

  // ======================================================================= ZÁKLADY

  const ADD_R = [
    [[1, 9], [1, 9]], [[10, 50], [2, 9]], [[10, 60], [10, 39]], [[10, 99], [10, 99]], [[100, 999], [10, 99]],
    [[100, 499], [100, 499]], [[100, 999], [100, 999]], [[1000, 9999], [100, 999]], [[1000, 9999], [1000, 9999]],
    [[10000, 99999], [1000, 9999]],
  ];
  function genAdd(L) {
    const [[a1, a2], [b1, b2]] = lv(L, ADD_R);
    const a = rnd(a1, a2), b = rnd(b1, b2), s = a + b;
    let steps;
    if (a < 10 && b < 10) {
      steps = s > 10
        ? ['Doplň do desítky: ' + a + ' + ' + (10 - a) + ' = 10', 'Zbývá ' + (b - (10 - a)) + ' → 10 + ' + (b - (10 - a)) + ' = ' + s]
        : [a + ' + ' + b + ' = ' + s];
    } else {
      const ps = parts(b);
      steps = ps.length > 1 ? ['Rozděl ' + fmt(b) + ' na řády: ' + ps.map((p) => fmt(p)).join(' + ')] : [];
      let run = a;
      for (const p of ps) { steps.push(fmt(run) + ' + ' + fmt(p) + ' = ' + fmt(run + p)); run += p; }
    }
    return { q: fmt(a) + ' + ' + fmt(b), answer: s, steps };
  }

  const SUB_R = [
    [[11, 18], [2, 9]], [[20, 60], [2, 9]], [[30, 99], [10, 29]], [[50, 99], [11, 49]], [[100, 999], [11, 99]],
    [[300, 999], [100, 299]], [[200, 999], [100, 999]], [[1000, 9999], [100, 999]], [[2000, 9999], [1000, 9999]],
    [[10000, 99999], [1000, 9999]],
  ];
  function genSub(L) {
    const [[a1, a2], [b1, b2]] = lv(L, SUB_R);
    const a = rnd(a1, a2), b = rnd(b1, Math.min(b2, a - 1)), r = a - b;
    let steps;
    if (a < 20 && b < 10 && a % 10 < b) {
      const u = a % 10;
      steps = ['Přes desítku: ' + a + ' − ' + u + ' = 10', '10 − ' + (b - u) + ' = ' + r];
    } else {
      const ps = parts(b);
      steps = ps.length > 1 ? ['Odečítej po řádech: ' + fmt(b) + ' = ' + ps.map((p) => fmt(p)).join(' + ')] : [];
      let run = a;
      for (const p of ps) { steps.push(fmt(run) + ' − ' + fmt(p) + ' = ' + fmt(run - p)); run -= p; }
    }
    return { q: fmt(a) + ' − ' + fmt(b), answer: r, steps };
  }

  const MUL_R = [
    [[2, 5], [2, 10]], [[2, 10], [2, 10]], [[2, 9], [11, 20]], [[2, 9], [11, 50]], [[2, 9], [11, 99]],
    [[11, 19], [11, 19]], [[2, 9], [100, 999]], [[11, 30], [11, 30]], [[11, 99], [11, 20]], [[11, 99], [11, 99]],
  ];
  function mulSteps(a, b) {
    if (a <= 10 && b <= 10) return ['Malá násobilka: ' + a + ' × ' + b + ' = ' + a * b];
    const x = Math.max(a, b), y = Math.min(a, b);
    const split = y >= 10 ? y : x;
    const other = y >= 10 ? x : y;
    const ps = parts(split);
    if (ps.length === 1) return [fmt(other) + ' × ' + fmt(split) + ' = ' + fmt(a * b)];
    const terms = ps.map((p) => other * p);
    return [
      'Rozlož ' + fmt(split) + ' = ' + ps.map((p) => fmt(p)).join(' + '),
      ps.map((p, i) => fmt(other) + ' × ' + fmt(p) + ' = ' + fmt(terms[i])).join(', '),
      'Sečti: ' + terms.map((t) => fmt(t)).join(' + ') + ' = ' + fmt(a * b),
    ];
  }
  function genMul(L) {
    const [[a1, a2], [b1, b2]] = lv(L, MUL_R);
    let a = rnd(a1, a2), b = rnd(b1, b2);
    if (Math.random() < 0.5) [a, b] = [b, a];
    return { q: fmt(a) + ' × ' + fmt(b), answer: a * b, steps: mulSteps(a, b) };
  }

  const DIV_R = [
    [[2, 5], [2, 9]], [[2, 9], [2, 10]], [[2, 9], [11, 20]], [[2, 9], [11, 50]], [[3, 12], [11, 99]],
    [[11, 19], [2, 12]], [[3, 9], [100, 250]], [[11, 25], [11, 30]], [[12, 50], [11, 40]], [[13, 99], [13, 99]],
  ];
  function genDiv(L) {
    const [[b1, b2], [q1, q2]] = lv(L, DIV_R);
    const b = rnd(b1, b2), q = rnd(q1, q2), a = b * q;
    let steps;
    const ps = parts(q);
    if (q <= 10 || ps.length === 1) {
      steps = [fmt(b) + ' × ' + fmt(q) + ' = ' + fmt(a) + ', takže ' + fmt(a) + ' ÷ ' + fmt(b) + ' = ' + fmt(q)];
    } else {
      steps = ['Kolikrát se ' + fmt(b) + ' vejde do ' + fmt(a) + '? Ukusuj po kusech:'];
      let rem = a;
      for (const p of ps) {
        const take = b * p, after = rem - take;
        steps.push(fmt(b) + ' × ' + fmt(p) + ' = ' + fmt(take) + (after > 0 ? ', zbývá ' + fmt(rem) + ' − ' + fmt(take) + ' = ' + fmt(after) : ''));
        rem = after;
      }
      steps.push('Dohromady ' + ps.map((p) => fmt(p)).join(' + ') + ' = ' + fmt(q));
    }
    return { q: fmt(a) + ' ÷ ' + fmt(b), answer: q, steps };
  }

  const SQ_R = [[2, 10], [4, 15], [11, 20], [11, 30], [21, 50], [31, 60], [41, 80], [51, 99], [61, 99], [101, 130]];
  function sqSteps(n) {
    if (n <= 10) return [n + ' × ' + n + ' = ' + n * n];
    const u = n % 10, t = n - u;
    if (u === 0) return [fmt(t / 10) + '² = ' + fmt((t / 10) * (t / 10)) + ', připiš dvě nuly → ' + fmt(n * n)];
    if (u <= 5) {
      return [
        n + ' = ' + t + ' + ' + u,
        '(' + t + ' + ' + u + ')² = ' + t + '² + 2 × ' + t + ' × ' + u + ' + ' + u + '²',
        '= ' + fmt(t * t) + ' + ' + fmt(2 * t * u) + ' + ' + u * u + ' = ' + fmt(n * n),
      ];
    }
    const T = t + 10, d = T - n;
    return [
      n + ' = ' + T + ' − ' + d,
      '(' + T + ' − ' + d + ')² = ' + T + '² − 2 × ' + T + ' × ' + d + ' + ' + d + '²',
      '= ' + fmt(T * T) + ' − ' + fmt(2 * T * d) + ' + ' + d * d + ' = ' + fmt(n * n),
    ];
  }
  function genSq(L) {
    const [a, b] = lv(L, SQ_R);
    const n = rnd(a, b);
    return { q: fmt(n) + '²', answer: n * n, steps: sqSteps(n) };
  }

  // ======================================================================= PROCENTA

  const PCT_L = [
    () => [pick([10, 50]), 10 * rnd(2, 20)],
    () => [pick([10, 20, 25, 50]), 20 * rnd(1, 20)],
    () => [pick([5, 10, 15, 20, 25, 30, 50, 75]), 20 * rnd(2, 30)],
    () => [5 * rnd(1, 19), 20 * rnd(1, 50)],
    () => [rnd(1, 99), 100 * rnd(1, 9)],
    () => [5 * rnd(1, 19), 20 * rnd(50, 250)],
    () => [rnd(1, 99), 100 * rnd(1, 50)],
    () => [rnd(1, 99), 50 * rnd(2, 400)],
    () => [pick([2.5, 7.5, 12.5, 17.5, 37.5, 62.5, 87.5]), 40 * rnd(1, 50)],
    () => [pick([110, 120, 125, 150, 175, 200, 250, 300]), 4 * rnd(5, 100)],
  ];
  function pctSteps(x, y) {
    const r = (x * y) / 100;
    const ten = y / 10;
    if (x === 50) return ['50 % je polovina: ' + fmt(y) + ' ÷ 2 = ' + fmt(r)];
    if (x === 25) return ['25 % je čtvrtina: ' + fmt(y) + ' ÷ 4 = ' + fmt(r)];
    if (x === 75) return ['25 % = ' + fmt(y) + ' ÷ 4 = ' + fmt(y / 4), '75 % = 3 × ' + fmt(y / 4) + ' = ' + fmt(r)];
    if (x === 12.5) return ['12,5 % je osmina: ' + fmt(y) + ' ÷ 8 = ' + fmt(r)];
    if (x > 100) {
      const e = x - 100;
      return [fmt(x) + ' % = 100 % + ' + fmt(e) + ' %', fmt(e) + ' % z ' + fmt(y) + ' = ' + fmt((e * y) / 100), fmt(y) + ' + ' + fmt((e * y) / 100) + ' = ' + fmt(r)];
    }
    if (x === 10) return ['10 % z ' + fmt(y) + ' = ' + fmt(r) + ' (posuň čárku o místo doleva)'];
    if (Number.isInteger(x) && x % 10 === 0) return ['10 % z ' + fmt(y) + ' = ' + fmt(ten) + ' (posuň čárku)', x + ' % = ' + x / 10 + ' × ' + fmt(ten) + ' = ' + fmt(r)];
    if (Number.isInteger(x) && x % 5 === 0) {
      const k = (x - 5) / 10;
      return [
        '10 % z ' + fmt(y) + ' = ' + fmt(ten) + ', 5 % je polovina = ' + fmt(ten / 2),
        k ? x + ' % = ' + (k > 1 ? k + ' × ' : '') + fmt(ten) + ' + ' + fmt(ten / 2) + ' = ' + fmt(r) : '5 % = ' + fmt(r),
      ];
    }
    return ['1 % z ' + fmt(y) + ' = ' + fmt(y / 100) + ' (čárka o dvě místa)', fmt(x) + ' % = ' + fmt(x) + ' × ' + fmt(y / 100) + ' = ' + fmt(r)];
  }
  function genPct(L) {
    let x, y, tries = 0;
    do { [x, y] = lv(L, PCT_L)(); } while (!Number.isInteger((x * y) / 100) && ++tries < 60);
    if (!Number.isInteger((x * y) / 100)) { x = 10; y = 200; }
    return { q: fmt(x) + ' % z ' + fmt(y), answer: (x * y) / 100, steps: pctSteps(x, y) };
  }

  const SWAP_L = [
    () => [2 * rnd(1, 20), 50],
    () => pick([[2 * rnd(1, 30), 50], [4 * rnd(1, 15), 25]]),
    () => pick([[2 * rnd(1, 40), 50], [4 * rnd(1, 20), 25], [5 * rnd(1, 15), 20], [10 * rnd(1, 9), 10]]),
    () => pick([[4 * rnd(1, 20), 75], [4 * rnd(1, 20), 25], [5 * rnd(1, 15), 20], [2 * rnd(10, 45), 50]]),
    () => pick([[5 * rnd(1, 15), 40], [5 * rnd(1, 15), 60], [5 * rnd(1, 15), 80]]),
    () => pick([[8 * rnd(1, 10), 125], [2 * rnd(5, 40), 250], [rnd(3, 49), 200]]),
    () => pick([[4 * rnd(5, 24), 75], [8 * rnd(2, 12), 125], [5 * rnd(3, 19), 60]]),
    () => pick([[rnd(11, 99), 300], [4 * rnd(5, 24), 25], [8 * rnd(3, 12), 375]]),
    () => pick([[5 * rnd(3, 19), 140], [8 * rnd(2, 12), 625], [rnd(11, 99), 400]]),
    () => pick([[4 * rnd(5, 24), 175], [8 * rnd(2, 12), 875], [5 * rnd(3, 19), 180]]),
  ];
  function swapExplain(y, x) {
    const r = (x * y) / 100;
    const m = {
      10: 'desetina z ' + x + ' = ' + fmt(r),
      20: 'pětina z ' + x + ': ' + x + ' ÷ 5 = ' + fmt(r),
      25: 'čtvrtina z ' + x + ': ' + x + ' ÷ 4 = ' + fmt(r),
      50: 'polovina z ' + x + ' = ' + fmt(r),
      75: 'tři čtvrtiny z ' + x + ': ' + x + ' ÷ 4 × 3 = ' + fmt(r),
      125: x + ' + čtvrtina (' + fmt(x / 4) + ') = ' + fmt(r),
      200: '2 × ' + x + ' = ' + fmt(r),
      250: '2,5 × ' + x + ' = ' + fmt(2 * x) + ' + ' + fmt(x / 2) + ' = ' + fmt(r),
      300: '3 × ' + x + ' = ' + fmt(r),
      400: '4 × ' + x + ' = ' + fmt(r),
      375: 'osmina z ' + x + ' je ' + fmt(x / 8) + ', × 30 = ' + fmt(r),
      625: 'osmina z ' + x + ' je ' + fmt(x / 8) + ', × 50 = ' + fmt(r),
      875: 'osmina z ' + x + ' je ' + fmt(x / 8) + ', × 70 = ' + fmt(r),
      175: x + ' + tři čtvrtiny (' + fmt((3 * x) / 4) + ') = ' + fmt(r),
    };
    if (m[y]) return y + ' % z ' + x + ' = ' + m[y];
    return y + ' % z ' + x + ' = ' + fmt(y / 100) + ' × ' + x + ' = ' + fmt(r);
  }
  function genSwap(L) {
    let x, y, tries = 0;
    do { [x, y] = lv(L, SWAP_L)(); } while ([10, 20, 25, 40, 50, 60, 75, 80, 100].indexOf(x) !== -1 && ++tries < 30);
    return {
      q: x + ' % z ' + fmt(y),
      answer: (x * y) / 100,
      steps: ['Prohoď: ' + x + ' % z ' + fmt(y) + ' = ' + fmt(y) + ' % z ' + x, swapExplain(y, x)],
    };
  }

  const CHG_L = [
    () => ({ t: 'sleva', p: 100 * rnd(1, 10), r: pick([10, 20, 50]) }),
    () => pick([{ t: 'sleva', p: 20 * rnd(2, 30), r: pick([10, 20, 25, 50]) }, { t: 'zdraz', p: 10 * rnd(2, 50), r: pick([10, 20]) }]),
    () => ({ t: 'dph', p: 100 * rnd(1, 20) }),
    () => ({ t: 'sleva', p: 20 * rnd(2, 50), r: pick([15, 30, 35, 40]) }),
    () => pick([{ t: 'sleva', p: 4 * rnd(10, 250), r: pick([25, 75]) }, { t: 'zdraz', p: 20 * rnd(2, 50), r: pick([15, 25, 30]) }]),
    () => ({ t: 'dve', p: 1000 * rnd(1, 9), r: pick([10, 20]) }),
    () => ({ t: 'zpet', p: 20 * rnd(2, 50), r: pick([20, 25, 50]) }),
    () => ({ t: 'vic', a: 20 * rnd(1, 25), r: pick([10, 20, 25, 50, 75, 100]) }),
    () => ({ t: 'min', a: 20 * rnd(1, 25), r: pick([10, 20, 25, 40, 50, 75]) }),
    () => pick([CHG_L[3](), CHG_L[5](), CHG_L[6](), CHG_L[7](), CHG_L[8]()]),
  ];
  function genChange(L) {
    const c = lv(L, CHG_L)();
    if (c.t === 'sleva' || c.t === 'zdraz') {
      const d = (c.p * c.r) / 100;
      const up = c.t === 'zdraz';
      const ans = up ? c.p + d : c.p - d;
      return {
        q: fmt(c.p) + ' Kč ' + (up ? '+ ' : '− ') + c.r + ' %',
        cap: up ? 'cena po zdražení' : 'cena po slevě',
        unit: 'Kč',
        answer: ans,
        steps: [c.r + ' % z ' + fmt(c.p) + ' = ' + fmt(d), fmt(c.p) + (up ? ' + ' : ' − ') + fmt(d) + ' = ' + fmt(ans),
          up ? '(Nebo rovnou × ' + fmt(1 + c.r / 100) + ')' : '(Nebo rovnou zaplatíš ' + (100 - c.r) + ' %)'],
      };
    }
    if (c.t === 'dph') {
      const ans = (c.p * 121) / 100;
      return {
        q: fmt(c.p) + ' Kč + DPH 21 %', cap: 'cena s daní', unit: 'Kč', answer: ans,
        steps: ['21 % = 20 % + 1 %', '20 % z ' + fmt(c.p) + ' = ' + fmt(c.p / 5) + ', 1 % = ' + fmt(c.p / 100), fmt(c.p) + ' + ' + fmt(c.p / 5) + ' + ' + fmt(c.p / 100) + ' = ' + fmt(ans)],
      };
    }
    if (c.t === 'dve') {
      const p1 = c.p + (c.p * c.r) / 100, ans = p1 - (p1 * c.r) / 100;
      return {
        q: fmt(c.p) + ' Kč +' + c.r + ' %, pak −' + c.r + ' %', cap: 'výsledná cena', unit: 'Kč', answer: ans,
        steps: ['+' + c.r + ' %: ' + fmt(c.p) + ' + ' + fmt((c.p * c.r) / 100) + ' = ' + fmt(p1), '−' + c.r + ' %: ' + fmt(p1) + ' − ' + fmt((p1 * c.r) / 100) + ' = ' + fmt(ans),
          'Druhé procento se počítá z vyšší částky, proto chybí ' + (c.r * c.r) / 100 + ' %.'],
      };
    }
    if (c.t === 'zpet') {
      const x = (c.p * (100 - c.r)) / 100;
      const how = c.r === 50 ? fmt(x) + ' je polovina → ' + fmt(x) + ' × 2 = ' + fmt(c.p)
        : c.r === 25 ? fmt(x) + ' jsou 3/4 ceny → ' + fmt(x) + ' ÷ 3 × 4 = ' + fmt(c.p)
          : fmt(x) + ' je 80 % = 4/5 ceny → ' + fmt(x) + ' ÷ 4 × 5 = ' + fmt(c.p);
      return {
        q: 'po slevě ' + c.r + ' %: ' + fmt(x) + ' Kč', cap: 'kolik stálo zboží původně?', unit: 'Kč', answer: c.p,
        steps: ['Po slevě platíš ' + (100 - c.r) + ' % původní ceny.', how],
      };
    }
    const up = c.t === 'vic';
    const a = c.a, b = up ? a + (a * c.r) / 100 : a - (a * c.r) / 100;
    if (!Number.isInteger(b) || b <= 0) return genChange(Math.min(L, 5));
    return {
      q: fmt(a) + ' → ' + fmt(b), cap: up ? 'o kolik % víc?' : 'o kolik % méně?', unit: '%', answer: c.r,
      steps: ['Rozdíl: ' + fmt(Math.abs(b - a)), 'Kolik % je ' + fmt(Math.abs(b - a)) + ' z původních ' + fmt(a) + '? ' + fmt(Math.abs(b - a)) + ' ÷ ' + fmt(a) + ' = ' + fmt(c.r / 100) + ' → ' + c.r + ' %'],
    };
  }

  function genRule72(L) {
    if (L <= 3) {
      const r = pick(L === 1 ? [2, 3, 4, 6, 8, 9, 12] : [2, 3, 4, 5, 6, 7, 8, 9, 10, 12]);
      const ex = Math.log(2) / Math.log(1 + r / 100);
      return {
        q: 'úrok ' + r + ' % ročně', cap: 'za kolik let se peníze zdvojnásobí?', unit: 'let',
        answer: ex, approx: true, tol: 0.1, dec: true,
        steps: ['72 ÷ ' + r + ' = ' + fmt(72 / r, 1) + ' let', 'Přesně: ' + fmt(ex, 1) + ' let'],
      };
    }
    if (L <= 6) {
      const n = pick([4, 6, 8, 9, 12, 18, 24, 36]);
      const ex = (Math.pow(2, 1 / n) - 1) * 100;
      return {
        q: 'zdvojnásobit za ' + n + ' let', cap: 'jaký roční výnos je potřeba?', unit: '%',
        answer: ex, approx: true, tol: L <= 5 ? 0.1 : 0.07, dec: true,
        steps: ['Pravidlo 72 obráceně: 72 ÷ ' + n + ' = ' + fmt(72 / n, 1) + ' %', 'Přesně: ' + fmt(ex, 2) + ' %'],
      };
    }
    const r = rnd(2, 12);
    const ex = Math.log(2) / Math.log(1 + r / 100);
    if (L <= 8) {
      return {
        q: 'inflace ' + r + ' % ročně', cap: 'za kolik let ztratí peníze polovinu hodnoty?', unit: 'let',
        answer: ex, approx: true, tol: 0.07, dec: true,
        steps: ['Funguje stejně jako zdvojnásobení: 72 ÷ ' + r + ' = ' + fmt(72 / r, 1) + ' let', 'Přesně: ' + fmt(ex, 1) + ' let'],
      };
    }
    return {
      q: 'úrok ' + r + ' % ročně', cap: 'za kolik let se peníze zčtyřnásobí?', unit: 'let',
      answer: 2 * ex, approx: true, tol: 0.07, dec: true,
      steps: ['Zčtyřnásobení = dvakrát zdvojnásobení', '2 × 72 ÷ ' + r + ' = ' + fmt(144 / r, 1) + ' let', 'Přesně: ' + fmt(2 * ex, 1) + ' let'],
    };
  }

  // ======================================================================= RYCHLÉ TRIKY

  const X5_L = [
    () => ({ n: 2 * rnd(6, 24), m: 5 }),
    () => ({ n: rnd(11, 99), m: 5 }),
    () => ({ n: 2 * rnd(50, 499), m: 5 }),
    () => ({ n: rnd(101, 999), m: 5 }),
    () => ({ n: 5 * rnd(10, 100), d: 5 }),
    () => (Math.random() < 0.5 ? { n: rnd(1000, 9999), m: 5 } : { n: 5 * rnd(20, 400), d: 5 }),
    () => ({ n: rnd(12, 99), m: 50 }),
    () => (Math.random() < 0.5 ? { n: 50 * rnd(10, 200), d: 50 } : { n: rnd(101, 999), m: 50 }),
    () => (Math.random() < 0.5 ? { n: rnd(1000, 9999), m: 5 } : { n: rnd(12, 99), m: 500 }),
    () => pick([{ n: rnd(10000, 99999), m: 5 }, { n: rnd(101, 999), m: 50 }, { n: 5 * rnd(200, 2000), d: 5 }]),
  ];
  function genX5(L) {
    const c = lv(L, X5_L)();
    const n = c.n;
    if (c.d) {
      const k = c.d === 5 ? 10 : 100;
      return {
        q: fmt(n) + ' ÷ ' + c.d, answer: n / c.d,
        steps: ['÷ ' + c.d + ' = × 2 a pak ÷ ' + k, fmt(n) + ' × 2 = ' + fmt(2 * n), fmt(2 * n) + ' ÷ ' + k + ' = ' + fmt(n / c.d)],
      };
    }
    const k = c.m * 2;
    const r = n * c.m;
    const steps = n % 2 === 0
      ? ['× ' + c.m + ' = půlka a × ' + k, fmt(n) + ' ÷ 2 = ' + fmt(n / 2), fmt(n / 2) + ' × ' + k + ' = ' + fmt(r)]
      : ['× ' + c.m + ' = × ' + k + ' a půlka', fmt(n) + ' × ' + k + ' = ' + fmt(n * k), fmt(n * k) + ' ÷ 2 = ' + fmt(r)];
    return { q: fmt(n) + ' × ' + c.m, answer: r, steps };
  }

  const X9_L = [
    () => [rnd(3, 12), 9], () => [rnd(12, 30), 9], () => [rnd(21, 99), 9], () => [rnd(100, 999), 9],
    () => [rnd(11, 50), 99], () => [rnd(51, 99), 99], () => [rnd(100, 999), 99], () => [rnd(11, 99), 999],
    () => [rnd(12, 99), pick([19, 29, 39, 49])], () => [rnd(12, 99), pick([98, 97, 49, 199])],
  ];
  function genX9(L) {
    const [n, m] = lv(L, X9_L)();
    const R = Math.ceil((m + 1) / 10) * 10;
    const d = R - m, r = n * m;
    const steps = [fmt(m) + ' = ' + fmt(R) + ' − ' + d, fmt(n) + ' × ' + fmt(R) + ' = ' + fmt(n * R)];
    steps.push(d === 1 ? fmt(n * R) + ' − ' + fmt(n) + ' = ' + fmt(r) : d + ' × ' + fmt(n) + ' = ' + fmt(d * n) + ' → ' + fmt(n * R) + ' − ' + fmt(d * n) + ' = ' + fmt(r));
    return { q: fmt(n) + ' × ' + fmt(m), answer: r, steps };
  }

  function x11Steps(n) {
    const d = String(n).split('').map(Number);
    if (d.length === 2 && d[0] + d[1] < 10) {
      return ['Krajní číslice: ' + d[0] + ' a ' + d[1], 'Doprostřed jejich součet: ' + d[0] + ' + ' + d[1] + ' = ' + (d[0] + d[1]), 'Výsledek: ' + fmt(n * 11)];
    }
    const lines = ['Poslední číslice zůstává: ' + d[d.length - 1]];
    let carry = 0;
    for (let i = d.length - 1; i >= 1; i--) {
      const s = d[i - 1] + d[i] + carry;
      lines.push(d[i - 1] + ' + ' + d[i] + (carry ? ' + 1 (přenos)' : '') + ' = ' + s + ' → píšeš ' + (s % 10) + (s >= 10 ? ', 1 přenášíš' : ''));
      carry = s >= 10 ? 1 : 0;
    }
    lines.push(carry ? 'První číslice ' + d[0] + ' + 1 (přenos) = ' + (d[0] + 1) : 'První číslice zůstává: ' + d[0]);
    lines.push('Výsledek (čti zleva): ' + fmt(n * 11));
    return lines;
  }
  function noCarry(n) {
    const d = String(n).split('').map(Number);
    for (let i = 1; i < d.length; i++) if (d[i - 1] + d[i] > 9) return false;
    return true;
  }
  const X11_L = [
    () => { let a, b; do { a = rnd(1, 9); b = rnd(1, 9); } while (a + b > 9); return [10 * a + b, 11]; },
    () => [rnd(10, 99), 11],
    () => { let a, b; do { a = rnd(1, 9); b = rnd(1, 9); } while (a + b < 10); return [10 * a + b, 11]; },
    () => { let n; do { n = rnd(100, 999); } while (!noCarry(n)); return [n, 11]; },
    () => [rnd(100, 999), 11],
    () => [rnd(12, 99), pick([22, 33])],
    () => [rnd(1000, 9999), 11],
    () => [rnd(100, 999), pick([22, 33])],
    () => [rnd(1000, 9999), 22],
    () => [rnd(10000, 99999), 11],
  ];
  function genX11(L) {
    const [n, m] = lv(L, X11_L)();
    if (m === 11) return { q: fmt(n) + ' × 11', answer: n * 11, steps: x11Steps(n) };
    const k = m / 11;
    return {
      q: fmt(n) + ' × ' + m, answer: n * m,
      steps: [m + ' = 11 × ' + k + ' → nejdřív × 11, pak × ' + k].concat(x11Steps(n), [fmt(n * 11) + ' × ' + k + ' = ' + fmt(n * m)]),
    };
  }

  const X25_L = [
    () => ({ n: 4 * rnd(1, 10), m: 25 }), () => ({ n: 4 * rnd(3, 24), m: 25 }), () => ({ n: rnd(11, 99), m: 25 }),
    () => ({ n: 4 * rnd(25, 249), m: 25 }), () => ({ n: rnd(101, 999), m: 25 }), () => ({ n: 25 * rnd(4, 100), d: 25 }),
    () => ({ n: rnd(12, 99), m: 250 }), () => ({ n: 8 * rnd(2, 12), m: 125 }),
    () => (Math.random() < 0.5 ? { n: rnd(11, 99), m: 125 } : { n: 125 * rnd(2, 40), d: 125 }),
    () => ({ n: 4 * rnd(3, 30), m: 75 }),
  ];
  function genX25(L) {
    const c = lv(L, X25_L)();
    const n = c.n;
    if (c.d === 25) return { q: fmt(n) + ' ÷ 25', answer: n / 25, steps: ['÷ 25 = × 4 a ÷ 100', fmt(n) + ' × 4 = ' + fmt(4 * n), fmt(4 * n) + ' ÷ 100 = ' + fmt(n / 25)] };
    if (c.d === 125) return { q: fmt(n) + ' ÷ 125', answer: n / 125, steps: ['÷ 125 = × 8 a ÷ 1000', fmt(n) + ' × 8 = ' + fmt(8 * n), fmt(8 * n) + ' ÷ 1000 = ' + fmt(n / 125)] };
    if (c.m === 25) return { q: fmt(n) + ' × 25', answer: n * 25, steps: ['× 25 = × 100 a čtvrtina', fmt(n) + ' × 100 = ' + fmt(100 * n), '÷ 4 = dvakrát půlka: ' + fmt(100 * n) + ' → ' + halves(100 * n, 2)] };
    if (c.m === 250) return { q: fmt(n) + ' × 250', answer: n * 250, steps: ['× 250 = × 1000 a čtvrtina', fmt(n) + ' × 1000 = ' + fmt(1000 * n), '÷ 4: ' + fmt(1000 * n) + ' → ' + halves(1000 * n, 2)] };
    if (c.m === 125) return { q: fmt(n) + ' × 125', answer: n * 125, steps: ['× 125 = × 1000 a osmina', fmt(n) + ' × 1000 = ' + fmt(1000 * n), '÷ 8 = třikrát půlka: ' + fmt(1000 * n) + ' → ' + halves(1000 * n, 3)] };
    return { q: fmt(n) + ' × 75', answer: n * 75, steps: ['75 = 3 × 25', fmt(n) + ' × 3 = ' + fmt(3 * n), fmt(3 * n) + ' × 100 = ' + fmt(300 * n) + ', ÷ 4 = ' + fmt(75 * n)] };
  }

  const SQ5_L = [
    () => ({ t: rnd(1, 4) }), () => ({ t: rnd(1, 9) }), () => ({ t: rnd(10, 19) }), () => ({ t: rnd(1, 19) }),
    () => ({ t: rnd(1, 9), dec: true }), () => ({ t: rnd(20, 99) }), () => ({ pair: true, t: rnd(1, 9) }),
    () => (Math.random() < 0.5 ? { pair: true, t: rnd(1, 9) } : { t: rnd(10, 30) }),
    () => ({ pair: true, t: rnd(10, 19) }),
    () => (Math.random() < 0.5 ? { t: rnd(20, 99) } : { pair: true, t: rnd(10, 19) }),
  ];
  function genSq5(L) {
    const c = lv(L, SQ5_L)();
    const t = c.t;
    if (c.pair) {
      const u = pick([1, 2, 3, 4, 6, 7, 8, 9]), v = 10 - u;
      const a = 10 * t + u, b = 10 * t + v;
      return {
        q: fmt(a) + ' × ' + fmt(b), answer: a * b,
        steps: ['Stejné desítky (' + t + '), jednotky ' + u + ' + ' + v + ' = 10', t + ' × ' + (t + 1) + ' = ' + t * (t + 1) + ' a ' + u + ' × ' + v + ' = ' + pad2(u * v), 'Slep za sebe: ' + fmt(a * b)],
      };
    }
    if (c.dec) {
      const ans = t * (t + 1) + 0.25;
      return {
        q: t + ',5²', answer: ans, approx: true, tolAbs: 0.0001, dec: true,
        steps: ['Před pětkou je ' + t + ': ' + t + ' × ' + (t + 1) + ' = ' + t * (t + 1), 'Připiš ,25 → ' + fmt(ans)],
      };
    }
    const n = 10 * t + 5;
    return { q: fmt(n) + '²', answer: n * n, steps: ['Před pětkou je ' + t + ': ' + t + ' × ' + (t + 1) + ' = ' + fmt(t * (t + 1)), 'Připiš 25 → ' + fmt(n * n)] };
  }

  const NEAR_L = [
    () => [rnd(91, 99), rnd(91, 99), 100], () => [rnd(85, 99), rnd(85, 99), 100], () => [rnd(80, 99), rnd(80, 99), 100],
    () => [rnd(101, 112), rnd(101, 112), 100], () => [rnd(101, 120), rnd(101, 120), 100], () => [rnd(90, 99), rnd(101, 110), 100],
    () => [rnd(990, 999), rnd(985, 999), 1000],
    () => (Math.random() < 0.5 ? [rnd(1001, 1012), rnd(1001, 1015), 1000] : [rnd(985, 999), rnd(1001, 1012), 1000]),
    () => [rnd(44, 56), rnd(44, 56), 50],
    () => pick([[rnd(190, 210), rnd(190, 210), 200], [rnd(88, 112), rnd(88, 112), 100]]),
  ];
  function nearSteps(a, b, B) {
    const da = a - B, db = b - B, left = a + db, right = da * db;
    return [
      'Základ ' + fmt(B) + '. Odchylky: ' + fmt(a) + ' → ' + sgn(da) + ', ' + fmt(b) + ' → ' + sgn(db),
      'Křížem: ' + fmt(a) + (db >= 0 ? ' + ' : ' − ') + Math.abs(db) + ' = ' + fmt(left) + ' → × ' + fmt(B) + ' = ' + fmt(left * B),
      'Odchylky vynásob: (' + sgn(da) + ') × (' + sgn(db) + ') = ' + sgn(right).replace(/^\+/, ''),
      fmt(left * B) + (right < 0 ? ' − ' : ' + ') + fmt(Math.abs(right)) + ' = ' + fmt(a * b),
    ];
  }
  function genNear(L) {
    let a, b, B, tries = 0;
    do { [a, b, B] = lv(L, NEAR_L)(); } while ((a === B || b === B) && ++tries < 20);
    return { q: fmt(a) + ' × ' + fmt(b), answer: a * b, steps: nearSteps(a, b, B) };
  }

  const DSQ_L = [
    () => [10 * rnd(2, 5), rnd(1, 3)], () => [10 * rnd(2, 9), rnd(1, 5)], () => [10 * rnd(2, 9), rnd(1, 9)],
    () => [5 * rnd(5, 19), rnd(1, 4)], () => [10 * rnd(10, 20), rnd(1, 9)], () => [rnd(11, 40), rnd(1, 6)],
    () => [5 * rnd(10, 40), rnd(1, 9)], () => [rnd(21, 60), rnd(2, 9)], () => [10 * rnd(20, 50), rnd(5, 19)],
    () => [rnd(31, 99), rnd(3, 12)],
  ];
  function genDiffSq(L) {
    const [a, d] = lv(L, DSQ_L)();
    const x = a + d, y = a - d;
    const [p, q] = Math.random() < 0.5 ? [x, y] : [y, x];
    return {
      q: fmt(p) + ' × ' + fmt(q), answer: x * y,
      steps: ['Střed ' + fmt(a) + ', vzdálenost ' + d + ': ' + fmt(x) + ' = ' + fmt(a) + ' + ' + d + ', ' + fmt(y) + ' = ' + fmt(a) + ' − ' + d,
        fmt(a) + '² − ' + d + '² = ' + fmt(a * a) + ' − ' + d * d + ' = ' + fmt(x * y)],
    };
  }

  const SPLIT_L = [
    () => [rnd(3, 9), 10 * rnd(2, 9), pick([-1, 1])],
    () => [rnd(3, 9), 10 * rnd(2, 9), pick([-2, -1, 1, 2])],
    () => [rnd(3, 9), 100 * rnd(1, 9), pick([-3, -2, -1, 1, 2, 3])],
    () => [rnd(11, 19), 10 * rnd(2, 9), pick([-2, -1, 1, 2])],
    () => [rnd(11, 25), 100 * rnd(1, 9), pick([-3, -2, -1, 1, 2, 3])],
    () => [rnd(3, 9), 100 * rnd(2, 9), pick([-9, -8, -7, -5, 5, 7])],
    () => [rnd(12, 30), 10 * rnd(3, 9), pick([-3, -2, -1, 1, 2, 3])],
    () => [rnd(21, 49), 100 * rnd(1, 9), pick([-5, -4, -3, -2, -1, 1, 2, 3, 4, 5])],
    () => [rnd(3, 9), 1000 * rnd(1, 9), pick([-9, -5, -3, -2, -1, 1, 2, 3, 5, 9])],
    () => [rnd(21, 99), 100 * rnd(2, 9), pick([-5, -4, -3, -2, -1, 1, 2, 3, 4, 5])],
  ];
  function genSplit(L) {
    const [a, R, off] = lv(L, SPLIT_L)();
    const b = R + off, o = Math.abs(off);
    return {
      q: fmt(a) + ' × ' + fmt(b), answer: a * b,
      steps: [fmt(b) + ' = ' + fmt(R) + (off < 0 ? ' − ' : ' + ') + o, fmt(a) + ' × ' + fmt(R) + ' = ' + fmt(a * R), fmt(a) + ' × ' + o + ' = ' + fmt(a * o),
        fmt(a * R) + (off < 0 ? ' − ' : ' + ') + fmt(a * o) + ' = ' + fmt(a * b)],
    };
  }

  const DBL_L = [
    () => [pick([4, 6, 8, 12, 14, 16, 18]), pick([15, 25, 35, 45])],
    () => [2 * rnd(2, 24), pick([5, 15, 25, 35, 45, 55, 65, 75, 85, 95])],
    () => [4 * rnd(1, 12), pick([25, 75, 125, 175])],
    () => [2 * rnd(6, 49), 5 * (2 * rnd(1, 9) + 1)],
    () => [4 * rnd(3, 24), 5 * (2 * rnd(1, 19) + 1)],
    () => [2 * rnd(50, 250), pick([15, 25, 35, 45])],
    () => [8 * rnd(2, 12), pick([125, 375, 625, 875])],
    () => [8 * rnd(2, 12), pick([225, 175, 375, 450])],
    () => [16 * rnd(1, 6), pick([125, 625, 375, 1250])],
    () => [4 * rnd(5, 50), pick([225, 275, 325, 475])],
  ];
  function genDouble(L) {
    const [a, b] = lv(L, DBL_L)();
    const lines = [];
    let x = a, y = b, k = 0;
    while (x % 2 === 0 && k < 6 && (y % 10 !== 0 || (x > 9 && y % 100 !== 0))) {
      lines.push(fmt(x) + ' × ' + fmt(y) + ' = ' + fmt(x / 2) + ' × ' + fmt(y * 2) + '  (půl × dvojnásobek)');
      x /= 2; y *= 2; k++;
    }
    lines.push(fmt(x) + ' × ' + fmt(y) + ' = ' + fmt(a * b));
    return { q: fmt(a) + ' × ' + fmt(b), answer: a * b, steps: lines };
  }

  const nz = (n) => (n % 10 === 0 ? n + 1 : n);
  const COMPL_L = [
    () => [100, nz(rnd(11, 89))], () => [100, nz(rnd(2, 98))], () => [1000, nz(rnd(100, 998))], () => [1000, nz(rnd(11, 998))],
    () => { const T = pick([200, 300, 500]); return [T, nz(rnd(T / 2, T - 2))]; },
    () => { const T = pick([2000, 5000]); return [T, nz(rnd(T / 2, T - 2))]; },
    () => [10000, nz(rnd(1000, 9998))],
    () => { const T = pick([2000, 5000, 3000]); return [T, nz(rnd(Math.ceil(T / 3), T - 2))]; },
    () => [10000, nz(rnd(100, 9998))],
    () => [100000, nz(rnd(10000, 99998))],
  ];
  function genCompl(L) {
    const [T, n] = lv(L, COMPL_L)();
    const r = T - n;
    const zeros = String(T).length - 1;
    let steps;
    if (T === Math.pow(10, zeros)) {
      const ds = String(n).padStart(zeros, '0').split('').map(Number);
      steps = ['Všechny číslice od 9, poslední od 10' + (String(n).length < zeros ? ' (' + fmt(n) + ' ber jako ' + ds.join('') + ')' : '') + ':',
        ds.map((d, i) => (i === ds.length - 1 ? '10 − ' + d + ' = ' + (10 - d) : '9 − ' + d + ' = ' + (9 - d))).join(', '),
        'Výsledek: ' + fmt(r)];
    } else {
      let cur = n;
      const chunks = [];
      for (const st of [10, 100, 1000, 10000]) {
        const nx = Math.ceil(cur / st) * st;
        if (cur % st !== 0 && nx <= T) { chunks.push([cur, nx]); cur = nx; }
      }
      if (cur < T) chunks.push([cur, T]);
      steps = ['Dopočítej od ' + fmt(n) + ' nahoru:'].concat(chunks.map(([f, t]) => fmt(f) + ' → ' + fmt(t) + ': +' + fmt(t - f)),
        ['Sečti: ' + chunks.map(([f, t]) => fmt(t - f)).join(' + ') + ' = ' + fmt(r)]);
    }
    return { q: fmt(T) + ' − ' + fmt(n), answer: r, steps };
  }

  function nearRound(t) {
    for (const u of [1000, 100, 10]) {
      const R = Math.round(t / u) * u;
      if (R > 0 && Math.abs(R - t) <= 9) return R;
    }
    return Math.round(t / 10) * 10 || 10;
  }
  const COMP_L = [
    () => ({ terms: [rnd(21, 79), 10 * rnd(2, 8) - pick([1, 2])], ops: ['+'] }),
    () => { const b = 10 * rnd(2, 8) - pick([1, 2]); return { terms: [rnd(b + 5, 99), b], ops: ['−'] }; },
    () => ({ terms: [rnd(101, 599), 100 * rnd(1, 4) - pick([1, 2, 3])], ops: ['+'] }),
    () => { const b = 100 * rnd(1, 5) - pick([1, 2, 3]); return { terms: [rnd(b + 20, 999), b], ops: ['−'] }; },
    () => { const b = 100 * rnd(1, 5) + pick([-5, -4, -3, -2, -1, 1, 2, 3, 4, 5]); const s = Math.random() < 0.5; return { terms: [rnd(s ? b + 20 : 101, 999), b], ops: [s ? '−' : '+'] }; },
    () => { const b = 1000 * rnd(1, 4) - pick([1, 2, 3, 5, 9]); const s = Math.random() < 0.5; return { terms: [rnd(s ? b + 50 : 1001, 9999), b], ops: [s ? '−' : '+'] }; },
    () => ({ terms: [pick([99, 149, 199, 249, 299, 349, 399, 499]), pick([49, 99, 149, 199, 299]), pick([9, 19, 29, 39, 49, 99])], ops: ['+', '+'] }),
    () => ({ terms: [pick([999, 1499, 1999, 2499]), pick([499, 999, 1299]), pick([199, 299, 399])], ops: ['+', '+'] }),
    () => { const b = 1000 * rnd(1, 5) - rnd(1, 9); return { terms: [rnd(b + 100, 9999), b], ops: ['−'] }; },
    () => ({ terms: [pick([199, 299, 399, 499]), pick([99, 199, 299]), pick([49, 99, 149]), pick([19, 29, 39, 49])], ops: ['+', '+', '+'] }),
  ];
  function genComp(L) {
    const { terms, ops } = lv(L, COMP_L)();
    let ans = terms[0];
    ops.forEach((o, i) => { ans = o === '+' ? ans + terms[i + 1] : ans - terms[i + 1]; });
    const q = terms.map((t, i) => (i ? ops[i - 1] + ' ' : '') + fmt(t)).join(' ');
    let steps;
    if (ops.length === 1) {
      const [a, b] = terms, R = nearRound(b), d = R - b;
      steps = [fmt(b) + ' je skoro ' + fmt(R) + ' (o ' + Math.abs(d) + (d > 0 ? ' méně)' : ' více)')];
      if (ops[0] === '+') {
        const x = a + R;
        steps.push(fmt(a) + ' + ' + fmt(R) + ' = ' + fmt(x));
        steps.push(d > 0 ? 'Přičteno o ' + d + ' víc → ' + fmt(x) + ' − ' + d + ' = ' + fmt(x - d) : 'Přičteno o ' + -d + ' míň → ' + fmt(x) + ' + ' + -d + ' = ' + fmt(x - d));
      } else {
        const x = a - R;
        steps.push(fmt(a) + ' − ' + fmt(R) + ' = ' + fmt(x));
        steps.push(d > 0 ? 'Odečteno o ' + d + ' víc → ' + fmt(x) + ' + ' + d + ' = ' + fmt(x + d) : 'Odečteno o ' + -d + ' míň → ' + fmt(x) + ' − ' + -d + ' = ' + fmt(x + d));
        steps.push('Nebo posuň obě čísla o ' + (d > 0 ? '+' : '−') + Math.abs(d) + ': ' + fmt(a + d) + ' − ' + fmt(R) + ' = ' + fmt(a - b));
      }
    } else {
      const Rs = terms.map(nearRound), D = Rs.reduce((s, R, i) => s + R - terms[i], 0), sumR = Rs.reduce((s, R) => s + R, 0);
      steps = ['Zaokrouhli: ' + terms.map((t, i) => fmt(t) + ' → ' + fmt(Rs[i])).join(', '), Rs.map((R) => fmt(R)).join(' + ') + ' = ' + fmt(sumR),
        'Přidáno ' + D + ' → ' + fmt(sumR) + ' − ' + D + ' = ' + fmt(sumR - D)];
    }
    return { q, answer: ans, steps };
  }

  const NINES_L = [
    () => ({ k: 'n', n: rnd(100, 999) }), () => ({ k: 'n', n: rnd(1000, 9999) }), () => ({ k: 'n', n: rnd(100000, 999999) }),
    () => ({ k: '+', a: rnd(100, 999), b: rnd(100, 999) }), () => ({ k: '+', a: rnd(1000, 9999), b: rnd(1000, 9999) }),
    () => ({ k: '×', a: rnd(11, 99), b: rnd(11, 99) }), () => ({ k: '×', a: rnd(100, 999), b: rnd(11, 99) }),
    () => ({ k: '×', a: rnd(100, 999), b: rnd(100, 999) }), () => ({ k: '×', a: rnd(1000, 9999), b: rnd(11, 99) }),
    () => ({ k: '×', a: rnd(1000, 9999), b: rnd(100, 999) }),
  ];
  function genNines(L) {
    const c = lv(L, NINES_L)();
    if (c.k === 'n') return { q: fmt(c.n), cap: 'ciferný součet až na jednu číslici', answer: dr(c.n), steps: [drText(c.n)] };
    const ra = dr(c.a), rb = dr(c.b);
    const v = c.k === '+' ? ra + rb : ra * rb;
    const full = c.k === '+' ? c.a + c.b : c.a * c.b;
    return {
      q: fmt(c.a) + ' ' + c.k + ' ' + fmt(c.b), cap: 'ciferný součet výsledku (nepočítej výsledek)', answer: dr(full),
      steps: [drText(c.a), drText(c.b), ra + ' ' + c.k + ' ' + rb + ' = ' + v + (v >= 10 ? ' → ' + drText(v).split(': ')[1] : ''), 'Kontrola: ' + fmt(full) + ' → ciferný součet ' + dr(full)],
    };
  }

  // ======================================================================= ODHADY

  const EST_L = [
    { a: [100, 999], b: [11, 99], tol: 0.1 }, { a: [100, 999], b: [11, 99], tol: 0.07 }, { a: [100, 999], b: [11, 99], tol: 0.05 },
    { a: [100, 999], b: [100, 999], tol: 0.07 }, { a: [100, 999], b: [100, 999], tol: 0.05 }, { a: [1000, 9999], b: [11, 99], tol: 0.05 },
    { a: [1000, 9999], b: [100, 999], tol: 0.05 }, { a: [1000, 9999], b: [100, 999], tol: 0.03 }, { a: [1000, 9999], b: [1000, 9999], tol: 0.03 },
    { a: [10000, 99999], b: [100, 999], tol: 0.03 },
  ];
  function genEstMul(L) {
    const c = lv(L, EST_L);
    const tolTxt = '≈ odhadni (±' + fmt(c.tol * 100) + ' %)';
    if (L >= 3 && Math.random() < 0.3) {
      const b = rnd(12, 99), a = rnd(1000, L >= 6 ? 99999 : 9999);
      const q = a / b, qi = Math.floor(q);
      const steps = ['Kolikrát se ' + b + ' vejde do ' + fmt(a) + '? Ukusuj po kusech:'];
      let rem = a;
      for (const p of parts(qi)) {
        const take = b * p;
        rem -= take;
        steps.push(b + ' × ' + fmt(p) + ' = ' + fmt(take) + ', zbývá ' + fmt(rem));
      }
      steps.push('≈ ' + fmt(qi) + (rem ? ' a kousek (přesně ' + fmt(q, 2) + ')' : ''));
      return { q: fmt(a) + ' ÷ ' + b, cap: tolTxt, answer: q, approx: true, tol: c.tol, dec: true, steps };
    }
    let a = rnd(c.a[0], c.a[1]), b = rnd(c.b[0], c.b[1]);
    if (Math.random() < 0.5) [a, b] = [b, a];
    const x = Math.max(a, b), y = Math.min(a, b);
    let X = roundSig(x, 1);
    if (Math.abs(X - x) / x > 0.12) X = roundSig(x, 2);
    const base = X * y, delta = X - x, corr = roundSig(Math.abs(delta * y), 2), est = delta > 0 ? base - corr : base + corr;
    const steps = [
      'Řád: zhruba ' + fmt(roundSig(x, 1)) + ' × ' + fmt(roundSig(y, 1)) + ' = ' + fmt(roundSig(x, 1) * roundSig(y, 1)),
      'Zaokrouhli ' + fmt(x) + ' ≈ ' + fmt(X) + ': ' + fmt(X) + ' × ' + fmt(y) + ' = ' + fmt(base),
    ];
    if (delta !== 0) steps.push('Zaokrouhleno ' + (delta > 0 ? 'nahoru' : 'dolů') + ' o ' + fmt(Math.abs(delta)) + ' → ' + (delta > 0 ? 'uber ' : 'přidej ') + fmt(Math.abs(delta)) + ' × ' + fmt(y) + ' ≈ ' + fmt(corr) + ' → ≈ ' + fmt(est));
    steps.push('Přesně: ' + fmt(a * b));
    return { q: fmt(a) + ' × ' + fmt(b), cap: tolTxt, answer: a * b, approx: true, tol: c.tol, steps };
  }

  const SQRT_L = [
    { r: [5, 30], tol: 0.03 }, { r: [10, 99], tol: 0.02 }, { r: [10, 99], tol: 0.015 }, { r: [100, 400], tol: 0.01 },
    { r: [100, 999], tol: 0.007 }, { r: [1000, 4000], tol: 0.005 }, { r: [1000, 9999], tol: 0.004 }, { r: [100, 999], tol: 0.003 },
    { r: [1000, 9999], tol: 0.002 }, { r: [1000, 9999], tol: 0.001 },
  ];
  function genSqrt(L) {
    const c = lv(L, SQRT_L);
    let n;
    do { n = rnd(c.r[0], c.r[1]); } while (Number.isInteger(Math.sqrt(n)));
    const a = Math.round(Math.sqrt(n)), diff = n - a * a, corr = diff / (2 * a), ex = Math.sqrt(n);
    return {
      q: '√' + fmt(n), cap: '≈ na dvě desetinná místa (±' + fmt(c.tol * 100, 1) + ' %)', answer: ex, approx: true, tol: c.tol, dec: true,
      steps: ['Nejbližší čtverec: ' + a + '² = ' + fmt(a * a), 'Rozdíl: ' + fmt(n) + ' − ' + fmt(a * a) + ' = ' + fmt(diff),
        'Oprava: ' + fmt(diff) + ' ÷ (2 × ' + a + ') = ' + fmt(diff) + ' ÷ ' + 2 * a + ' ≈ ' + fmt(corr, 3),
        '√' + fmt(n) + ' ≈ ' + fmt(a + corr, 3) + ' (přesně ' + fmt(ex, 3) + ')'],
    };
  }

  const FRAC_BASE = { 2: '0,5', 3: '0,333…', 4: '0,25', 5: '0,2', 6: '0,1667…', 7: '0,142857…', 8: '0,125', 9: '0,111…', 10: '0,1', 11: '0,0909…', 12: '0,0833…', 16: '0,0625', 20: '0,05', 25: '0,04' };
  const SEVENTHS = { 1: '142857', 2: '285714', 3: '428571', 4: '571428', 5: '714285', 6: '857142' };
  const FRAC_L = [
    { qs: [2, 4, 5, 10] }, { qs: [2, 4, 5, 8, 10, 20, 25] }, { qs: [3, 6, 8, 9] }, { qs: [7, 11, 12, 16] }, { qs: [3, 6, 7, 8, 9, 11, 12, 16] },
    { qs: [4, 5, 8, 20, 25], pct: 1 }, { qs: [3, 6, 7, 8, 9, 12, 16], pct: 0.5 }, { qs: [3, 4, 5, 6, 8], imp: 1 },
    { qs: [7, 9, 11, 12, 16], pct: 0.5, imp: 0.3 }, { qs: [3, 6, 7, 8, 9, 11, 12, 16], pct: 0.5, imp: 0.5 },
  ];
  function fracPart(p, q) {
    const v = p / q;
    if (q === 9) return 'Devítiny: ' + p + '/9 = 0,' + String(p).repeat(3) + '…';
    if (q === 11) return 'Jedenáctiny: 9 × ' + p + ' = ' + pad2(9 * p) + ' → ' + p + '/11 = 0,' + pad2(9 * p) + pad2(9 * p) + '…';
    if (q === 7) return 'Sedminy se točí v kruhu číslic 142857: ' + p + '/7 = 0,' + SEVENTHS[p] + '…';
    if (p === 1) return '1/' + q + ' = ' + FRAC_BASE[q];
    return '1/' + q + ' = ' + FRAC_BASE[q] + ' → ' + p + '/' + q + ' = ' + p + ' × ' + FRAC_BASE[q].replace('…', '') + ' ≈ ' + fmt(v, 4);
  }
  function genFrac(L) {
    const c = lv(L, FRAC_L);
    const q = pick(c.qs);
    let p;
    const imp = c.imp && Math.random() < c.imp;
    do { p = imp ? rnd(q + 1, 3 * q - 1) : rnd(1, q - 1); } while (gcd(p, q) !== 1);
    const pct = c.pct && Math.random() < c.pct;
    const v = p / q;
    const steps = [];
    if (imp) {
      const w = Math.floor(p / q), r = p - w * q;
      steps.push(p + '/' + q + ' = ' + w + ' + ' + r + '/' + q);
      steps.push(fracPart(r, q / gcd(r, q) === q ? q : q));
      steps.push(w + ' + ' + fmt(r / q, 4) + ' = ' + fmt(v, 4));
    } else {
      steps.push(fracPart(p, q));
    }
    if (pct) steps.push('× 100 → ' + fmt(v * 100, 2) + ' %');
    return {
      q: p + '/' + q, cap: pct ? 'kolik je to procent?' : 'jako desetinné číslo', unit: pct ? '%' : '',
      answer: pct ? v * 100 : v, approx: true, tol: 0.01, dec: true, steps,
    };
  }

  const POW_L = [[1, 6], [1, 8], [1, 10], [5, 12], [8, 16], [10, 16], 'k', 'M', 'G', 'mix'];
  const POW_UNITS = { k: [13, 19, 1, 'tisíc', 0.05], M: [20, 29, 2, 'milionů', 0.08], G: [30, 39, 3, 'miliard', 0.1] };
  function genPow2(L) {
    let c = lv(L, POW_L);
    if (c === 'mix') c = pick(['k', 'M', 'G', [10, 16]]);
    if (Array.isArray(c)) {
      const n = rnd(c[0], c[1]), v = Math.pow(2, n);
      const steps = n <= 10
        ? ['Zdvojuj: ' + Array.from({ length: n }, (_, i) => fmt(Math.pow(2, i + 1))).join(', '), '2' + sup(n) + ' = ' + fmt(v)]
        : ['2' + sup(n) + ' = 2¹⁰ × 2' + sup(n - 10) + ' = 1024 × ' + fmt(Math.pow(2, n - 10)) + ' = ' + fmt(v)];
      return { q: '2' + sup(n), answer: v, steps };
    }
    const [n1, n2, k, word, tol] = POW_UNITS[c];
    const n = rnd(n1, n2), rem = n - 10 * k, ex = Math.pow(2, n) / Math.pow(1000, k);
    return {
      q: '2' + sup(n), cap: '≈ kolik ' + word + '? (±' + tol * 100 + ' %)', unit: word, answer: ex, approx: true, tol, dec: true,
      steps: ['2' + sup(n) + ' = 2' + sup(rem) + ' × (2¹⁰)' + sup(k), '2¹⁰ ≈ 1000 → ≈ ' + fmt(Math.pow(2, rem)) + ' ' + word,
        'Každé 2¹⁰ je o 2,4 % víc než tisíc → přesně ' + fmt(ex, 1) + ' ' + word],
    };
  }

  const MI = 1.609344;
  const FIB = [2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 233, 377, 610, 987];
  const MILES_L = [
    () => ({ d: 'mk', v: pick([5, 8, 13, 21, 34, 55]), tol: 0.06 }),
    () => ({ d: 'mk', v: 10 * rnd(1, 10), tol: 0.05 }),
    () => ({ d: 'mk', v: rnd(11, 99), tol: 0.05 }),
    () => ({ d: 'km', v: pick([8, 13, 21, 34, 55, 89]), tol: 0.06 }),
    () => ({ d: 'km', v: rnd(10, 200), tol: 0.05 }),
    () => pick([{ d: 'mph', v: 10 * rnd(2, 8), tol: 0.05 }, { d: 'kmh', v: 10 * rnd(3, 13), tol: 0.05 }]),
    () => ({ d: pick(['mk', 'km']), v: rnd(20, 300), tol: 0.03 }),
    () => pick([{ d: 'mph', v: rnd(15, 90), tol: 0.03 }, { d: 'kmh', v: rnd(20, 140), tol: 0.03 }]),
    () => ({ d: pick(['mk', 'km']), v: rnd(20, 500), tol: 0.02 }),
    () => ({ d: pick(['mk', 'km', 'mph', 'kmh']), v: rnd(20, 200), tol: 0.02 }),
  ];
  function zeck(v) {
    const out = [];
    let rest = v;
    for (let i = FIB.length - 2; i >= 0 && rest >= 2; i--) if (FIB[i] <= rest) { out.push(FIB[i]); rest -= FIB[i]; }
    return { out, rest };
  }
  function genMiles(L) {
    const c = lv(L, MILES_L)();
    const toKm = c.d === 'mk' || c.d === 'mph';
    const ex = toKm ? c.v * MI : c.v / MI;
    const u1 = { mk: 'mil', km: 'km', mph: 'mph', kmh: 'km/h' }[c.d];
    const u2 = { mk: 'km', km: 'mil', mph: 'km/h', kmh: 'mph' }[c.d];
    const steps = [];
    const i = FIB.indexOf(c.v);
    if (toKm && i !== -1 && i < FIB.length - 1) steps.push('Fibonacci …, ' + c.v + ', ' + FIB[i + 1] + ', … → soused vpravo: ≈ ' + FIB[i + 1] + ' ' + u2);
    else if (!toKm && i > 0) steps.push('Fibonacci …, ' + FIB[i - 1] + ', ' + c.v + ', … → soused vlevo: ≈ ' + FIB[i - 1] + ' ' + u2);
    else if (toKm && c.v < 400) {
      const z = zeck(c.v);
      if (z.out.length <= 3 && z.rest === 0) {
        const nx = z.out.map((f) => FIB[FIB.indexOf(f) + 1]);
        steps.push(c.v + ' = ' + z.out.join(' + ') + ' → každé o krok doprava: ' + nx.join(' + ') + ' = ' + nx.reduce((s, x) => s + x, 0) + ' ' + u2);
      }
    }
    steps.push(toKm ? '× 1,6: ' + c.v + ' × 1,6 = ' + fmt(c.v * 1.6, 1) + ' ' + u2 : '× 0,6 (přesněji 0,62): ' + c.v + ' × 0,62 ≈ ' + fmt(c.v * 0.62, 1) + ' ' + u2);
    steps.push('Přesně: ' + fmt(ex, 1) + ' ' + u2);
    return { q: fmt(c.v) + ' ' + u1, cap: '≈ kolik ' + u2 + '? (±' + c.tol * 100 + ' %)', unit: u2, answer: ex, approx: true, tol: c.tol, dec: true, steps };
  }

  const FAHR_L = [
    () => ({ d: 'fc', v: pick([50, 59, 68, 77, 86, 95, 104]), tolAbs: 3 }),
    () => ({ d: 'fc', v: rnd(45, 100), tolAbs: 3 }),
    () => ({ d: 'cf', v: 5 * rnd(1, 6), tolAbs: 4 }),
    () => pick([{ d: 'fc', v: rnd(41, 104), tolAbs: 3 }, { d: 'cf', v: rnd(5, 30), tolAbs: 4 }]),
    () => ({ d: 'fc', v: 32 + 9 * rnd(1, 20), tolAbs: 1 }),
    () => ({ d: 'cf', v: 5 * rnd(1, 20), tolAbs: 1 }),
    () => ({ d: 'fc', v: pick([212, 300, 350, 375, 400, 425, 450]), tolAbs: 2 }),
    () => pick([{ d: 'fc', v: rnd(50, 212), tolAbs: 1 }, { d: 'cf', v: rnd(10, 100), tolAbs: 1 }]),
    () => pick([{ d: 'fc', v: rnd(50, 450), tolAbs: 1 }, { d: 'cf', v: rnd(10, 250), tolAbs: 1 }]),
    () => pick([{ d: 'fc', v: rnd(50, 450), tolAbs: 0.5 }, { d: 'cf', v: rnd(10, 250), tolAbs: 0.5 }]),
  ];
  function genFahr(L) {
    const c = lv(L, FAHR_L)();
    const exact = L >= 5;
    if (c.d === 'fc') {
      const ex = (c.v - 32) / 1.8, quick = (c.v - 30) / 2;
      const s1 = 'Rychle: (' + c.v + ' − 30) ÷ 2 = ' + fmt(quick, 1) + ' °C';
      const s2 = 'Přesně: (' + c.v + ' − 32) ÷ 1,8 = ' + (c.v - 32) + ' × 5 ÷ 9 = ' + fmt(ex, 1) + ' °C';
      return { q: c.v + ' °F', cap: '≈ kolik °C? (±' + fmt(c.tolAbs) + ' °C)', unit: '°C', answer: ex, approx: true, tolAbs: c.tolAbs, dec: true, steps: exact ? [s2, s1] : [s1, s2] };
    }
    const ex = c.v * 1.8 + 32, quick = c.v * 2 + 30;
    const s1 = 'Rychle: ' + c.v + ' × 2 + 30 = ' + fmt(quick) + ' °F';
    const s2 = 'Přesně: ' + c.v + ' × 1,8 + 32 = ' + fmt(c.v * 1.8, 1) + ' + 32 = ' + fmt(ex, 1) + ' °F';
    return { q: c.v + ' °C', cap: '≈ kolik °F? (±' + fmt(c.tolAbs) + ' °F)', unit: '°F', answer: ex, approx: true, tolAbs: c.tolAbs, dec: true, steps: exact ? [s2, s1] : [s1, s2] };
  }

  // ======================================================================= PAMĚŤ

  const FLASH_P = [[3, 1, 9, 1100], [4, 1, 9, 1000], [5, 1, 9, 900], [4, 2, 19, 1000], [5, 2, 19, 900], [3, 10, 99, 1100], [4, 10, 99, 1000], [5, 10, 99, 900], [6, 10, 99, 800], [7, 10, 99, 700]];
  function genFlash(L) {
    const [n, a, b, ms] = lv(L, FLASH_P);
    const nums = [];
    while (nums.length < n) {
      const x = rnd(a, b);
      if (x !== nums[nums.length - 1]) nums.push(x);
    }
    const sum = nums.reduce((s, x) => s + x, 0);
    let run = 0;
    const steps = nums.map((x, i) => { const prev = run; run += x; return i === 0 ? 'Začni: ' + x : fmt(prev) + ' + ' + x + ' = ' + fmt(run); });
    return { seq: true, tokens: nums.map(String), ms, q: nums.join(' · '), cap: 'sečti všechna čísla', answer: sum, steps };
  }

  const CHAIN_P = [
    [2, 1700, 'a', [1, 9]], [3, 1600, 'a', [1, 9]], [3, 1500, 'am', [1, 9]], [4, 1400, 'amd', [2, 20]], [4, 1300, 'amd', [2, 20]],
    [5, 1200, 'amd', [2, 20]], [5, 1100, 'AMd', [10, 50]], [6, 1000, 'AMd', [10, 50]], [7, 900, 'AMd', [10, 50]], [8, 800, 'AMd', [10, 50]],
  ];
  function genChain(L) {
    const [n, ms, kind, [s1, s2]] = lv(L, CHAIN_P);
    let v = rnd(s1, s2);
    const tokens = [String(v)];
    const steps = ['Začni: ' + v];
    const big = kind[0] === 'A';
    for (let i = 0; i < n; i++) {
      const opts = [];
      const addMax = big ? 50 : 9;
      if (v + 1 <= 999) opts.push('+');
      if (v > 2) opts.push('−');
      if (/m/i.test(kind) && v * 2 <= (big ? 500 : 100)) opts.push('×');
      if (/d/.test(kind) || /D/.test(kind)) { for (let d = 2; d <= 9; d++) if (v % d === 0 && v / d >= 2) { opts.push('÷'); break; } }
      const op = pick(opts.length ? opts : ['+']);
      let k, nv;
      if (op === '+') { k = rnd(big ? 5 : 1, addMax); nv = v + k; }
      else if (op === '−') { k = rnd(1, Math.min(v - 1, big ? 40 : 9)); nv = v - k; }
      else if (op === '×') { const maxF = Math.max(2, Math.min(big ? 5 : 3, Math.floor((big ? 500 : 100) / v))); k = rnd(2, maxF); nv = v * k; }
      else { const ds = []; for (let d = 2; d <= 9; d++) if (v % d === 0 && v / d >= 2) ds.push(d); k = pick(ds); nv = v / k; }
      tokens.push(op + ' ' + k);
      steps.push(fmt(v) + ' ' + op + ' ' + k + ' = ' + fmt(nv));
      v = nv;
    }
    return { seq: true, tokens, ms, q: tokens.join(' → '), cap: 'kde skončíš?', answer: v, steps };
  }

  // ======================================================================= DALŠÍ TRIKY

  // Stejné desítky: 13 × 17 = (13 + 7) × 10 + 3 × 7.
  const TEENS_L = [[11, 15], [11, 19], [11, 19], [21, 29], [11, 29], [31, 59], [21, 99], [21, 99], [101, 109], [101, 119]];
  function genTeens(L) {
    const [lo, hi] = lv(L, TEENS_L);
    const big = hi > 100;
    let a, b, B;
    for (;;) {
      a = rnd(lo, hi);
      B = big ? 100 : Math.floor(a / 10) * 10;
      b = B + rnd(1, big ? hi - 100 : 9);
      if (b < lo || b > hi || a === B) continue;
      if (!big && (a % 10 === 0 || b % 10 === 0)) continue;
      break;
    }
    const ua = a - B, ub = b - B;
    const head = (a + ub) * B, tail = ua * ub, ans = head + tail;
    return {
      q: a + ' × ' + b, answer: ans,
      steps: [
        'Základ ' + B + ': ' + a + ' = ' + B + ' + ' + ua + ', ' + b + ' = ' + B + ' + ' + ub,
        '(' + a + ' + ' + ub + ') × ' + B + ' = ' + fmt(head),
        ua + ' × ' + ub + ' = ' + tail,
        fmt(head) + ' + ' + tail + ' = ' + fmt(ans),
      ],
    };
  }

  // Dělení 5, 25, 50, 125 přes násobení.
  const DIV5_M = { 5: [2, 10], 25: [4, 100], 50: [2, 100], 125: [8, 1000] };
  const DIV5_L = [[[5], 2, 20], [[5], 10, 99], [[5], 20, 400], [[25], 2, 40], [[5, 25], 10, 200], [[25, 50], 4, 200],
    [[5, 25, 50], 20, 1000], [[125, 25], 2, 80], [[5, 25, 50, 125], 20, 2000], [[5, 25, 50, 125], 100, 8000]];
  function genDiv5(L) {
    const [ds, k1, k2] = lv(L, DIV5_L);
    const d = pick(ds), [m, z] = DIV5_M[d];
    let k;
    do { k = rnd(k1, k2); } while (k % 10 === 0 && Math.random() < 0.7);
    const n = d * k;
    return {
      q: fmt(n) + ' ÷ ' + d, answer: k,
      steps: ['÷ ' + d + ' je totéž jako × ' + m + ' a pak ÷ ' + fmt(z), fmt(n) + ' × ' + m + ' = ' + fmt(n * m), fmt(n * m) + ' ÷ ' + fmt(z) + ' = ' + fmt(k)],
    };
  }

  // Čtverce kolem 50, 100, 500 a 1000.
  const SQ50_L = [[[51, 55, 50]], [[41, 59, 50]], [[101, 109, 100]], [[91, 99, 100]], [[41, 59, 50], [91, 109, 100]], [[35, 65, 50], [88, 112, 100]],
    [[85, 115, 100], [30, 70, 50]], [[491, 509, 500], [85, 115, 100]], [[491, 509, 500], [985, 1015, 1000]], [[470, 530, 500], [975, 1025, 1000]]];
  function genSq50(L) {
    const [lo, hi, B] = pick(lv(L, SQ50_L));
    let x;
    do { x = rnd(lo, hi); } while (x === B);
    const n = x - B, ans = x * x, tail = n * n;
    const sg = n > 0 ? '+ ' + n : '− ' + (-n);
    let head, s2;
    if (B === 50 || B === 500) {
      const H = B / 2, M = B * 2;
      head = (H + n) * M;
      s2 = H + ' ' + sg + ' = ' + (H + n) + ', krát ' + fmt(M) + ' = ' + fmt(head);
    } else {
      head = (B + 2 * n) * B;
      s2 = fmt(B) + (n > 0 ? ' + ' : ' − ') + Math.abs(2 * n) + ' (dvojnásobek odchylky) = ' + fmt(B + 2 * n) + ', krát ' + fmt(B) + ' = ' + fmt(head);
    }
    return { q: x + '²', answer: ans, steps: [x + ' = ' + fmt(B) + ' ' + sg, s2, Math.abs(n) + '² = ' + fmt(tail), fmt(head) + ' + ' + fmt(tail) + ' = ' + fmt(ans)] };
  }

  // Sleva na slevu, zdražení na zdražení.
  const PCH_L = [
    { k: 'd', v: [10, 20, 50] }, { k: 'd', v: [10, 20, 30, 40, 50] }, { k: 'u', v: [10, 20, 50] }, { k: 'du', v: [10, 20, 30, 40, 50] },
    { k: 'du', v: [5, 10, 15, 20, 25, 30, 40, 50] }, { k: 'dum', v: [10, 20, 25, 30, 40, 50] }, { k: 'dum', v: [5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 60] },
    { k: 'dum', v: [5, 10, 12, 15, 20, 25, 30, 35, 40, 45, 50, 60, 75] }, { k: 'dmm', v: [5, 10, 12, 15, 20, 25, 30, 35, 40, 45, 50, 60, 75, 80] },
    { k: 'dmm', v: [4, 5, 8, 10, 12, 15, 20, 25, 30, 35, 40, 45, 50, 60, 75, 80] },
  ];
  function genPctChain(L) {
    const c = lv(L, PCH_L);
    for (;;) {
      const kind = pick(c.k.split(''));
      const a = pick(c.v), b = pick(c.v);
      if ((a * b) % 100 !== 0) continue;
      if (kind === 'd') {
        const rem = ((100 - a) * (100 - b)) / 100, ans = 100 - rem;
        return {
          q: 'sleva ' + a + ' %, pak ' + b + ' %', cap: 'celková sleva v %?', unit: '%', answer: ans,
          steps: [
            'Po slevě ' + a + ' % platíš ' + (100 - a) + ' % ceny.',
            'Další sleva se počítá ze snížené ceny: ' + (100 - a) + ' % × ' + fmt((100 - b) / 100, 2) + ' = ' + fmt(rem) + ' %',
            'Platíš ' + fmt(rem) + ' %, sleva celkem ' + ans + ' % (ne ' + (a + b) + ' %)',
            'Zkratka: ' + a + ' + ' + b + ' − ' + a + ' × ' + b + ' ÷ 100 = ' + ans,
          ],
        };
      }
      if (kind === 'u') {
        const tot = ((100 + a) * (100 + b)) / 100, ans = tot - 100;
        return {
          q: 'zdražení ' + a + ' %, pak ' + b + ' %', cap: 'zdraženo celkem o kolik %?', unit: '%', answer: ans,
          steps: [
            'Po zdražení o ' + a + ' % stojí zboží ' + (100 + a) + ' % původní ceny.',
            (100 + a) + ' % × ' + fmt((100 + b) / 100, 2) + ' = ' + fmt(tot) + ' %',
            'Zdraženo celkem o ' + ans + ' %',
            'Zkratka: ' + a + ' + ' + b + ' + ' + a + ' × ' + b + ' ÷ 100 = ' + ans,
          ],
        };
      }
      if (b >= 100) continue;
      const f = ((100 + a) * (100 - b)) / 100, net = f - 100;
      if (net === 0) continue;
      return {
        q: '+' + a + ' %, pak −' + b + ' %', cap: net > 0 ? 'zdraženo celkem o kolik %?' : 'zlevněno celkem o kolik %?', unit: '%', answer: Math.abs(net),
        steps: [
          'Po zdražení stojí zboží ' + (100 + a) + ' % původní ceny.',
          'Sleva ' + b + ' % se počítá z nové ceny: ' + (100 + a) + ' % × ' + fmt((100 - b) / 100, 2) + ' = ' + fmt(f) + ' %',
          net > 0 ? 'Oproti původní ceně o ' + net + ' % víc, zdraženo o ' + net + ' %' : 'Oproti původní ceně o ' + (-net) + ' % méně, zlevněno o ' + (-net) + ' %',
        ],
      };
    }
  }

  // ======================================================================= KOUSKY MISTRŮ

  // Násobení do kříže (vertikálně a křížem).
  const CROSS_L = [[11, 23], [11, 33], [11, 49], [11, 69], [11, 99], [21, 99], [41, 99], [101, 199], [101, 499], [101, 999]];
  function genCross(L) {
    const [lo, hi] = lv(L, CROSS_L);
    let a, b;
    do { a = rnd(lo, hi); } while (a % 10 === 0);
    do { b = lo > 100 ? rnd(11, 99) : rnd(lo, hi); } while (b % 10 === 0 || b === a);
    const ans = a * b, r = Math.floor(b / 10), s = b % 10;
    let steps;
    if (a < 100) {
      const p = Math.floor(a / 10), q = a % 10;
      const u = q * s, c = p * s + q * r, t = p * r;
      steps = [
        'Jednotky × jednotky: ' + q + ' × ' + s + ' = ' + u,
        'Do kříže: ' + p + ' × ' + s + ' + ' + q + ' × ' + r + ' = ' + c,
        'Desítky × desítky: ' + p + ' × ' + r + ' = ' + t,
        'Slož: ' + t + ' × 100 + ' + c + ' × 10 + ' + u + ' = ' + fmt(ans),
      ];
    } else {
      const x = Math.floor(a / 100), p = Math.floor(a / 10) % 10, q = a % 10;
      const u = q * s, c1 = p * s + q * r, c2 = x * s + p * r, t = x * r;
      steps = [
        'Jednotky: ' + q + ' × ' + s + ' = ' + u,
        'Desítky do kříže: ' + p + ' × ' + s + ' + ' + q + ' × ' + r + ' = ' + c1,
        'Stovky do kříže: ' + x + ' × ' + s + ' + ' + p + ' × ' + r + ' = ' + c2,
        'Tisíce: ' + x + ' × ' + r + ' = ' + t,
        'Slož: ' + t + ' × 1000 + ' + c2 + ' × 100 + ' + c1 + ' × 10 + ' + u + ' = ' + fmt(ans),
      ];
    }
    return { q: a + ' × ' + b, answer: ans, steps };
  }

  // Třetí odmocnina z krychle dvojciferného čísla.
  const CUBE_END = [0, 1, 8, 7, 4, 5, 6, 3, 2, 9];
  const CUBE_L = [[2, 9], [2, 9], [10, 30], [10, 50], [10, 99], [10, 99], [20, 99], [40, 99], [50, 99], [60, 99]];
  function genCube(L) {
    const [lo, hi] = lv(L, CUBE_L);
    const r = rnd(lo, hi), n = r * r * r;
    const last = n % 10, u = CUBE_END[last];
    const swap = last !== u ? ' (2 ↔ 8 a 3 ↔ 7 se prohazují)' : '';
    if (r < 10) {
      return { q: '∛' + fmt(n), cap: 'třetí odmocnina', answer: r, steps: [r + '³ = ' + r + ' × ' + r + ' × ' + r + ' = ' + fmt(n), 'Poslední číslice ' + last + ' → odmocnina končí na ' + u + swap] };
    }
    const front = Math.floor(n / 1000), t = Math.floor(r / 10);
    return {
      q: '∛' + fmt(n), cap: 'třetí odmocnina', answer: r,
      steps: [
        'Poslední číslice ' + last + ' → jednotky odmocniny: ' + u + swap,
        'Škrtni poslední tři číslice, zbude ' + fmt(front),
        t + '³ = ' + fmt(t ** 3) + ' ≤ ' + fmt(front) + ' < ' + (t + 1) + '³ = ' + fmt((t + 1) ** 3) + ' → desítky: ' + t,
        'Výsledek: ' + r + ' (' + r + '³ = ' + fmt(n) + ')',
      ],
    };
  }

  // Den v týdnu z data (Conwayova metoda Doomsday).
  const DAY = ['neděle', 'pondělí', 'úterý', 'středa', 'čtvrtek', 'pátek', 'sobota'];
  const MONTH_IN = ['lednu', 'únoru', 'březnu', 'dubnu', 'květnu', 'červnu', 'červenci', 'srpnu', 'září', 'říjnu', 'listopadu', 'prosinci'];
  const ANCHOR = { 16: 2, 17: 0, 18: 5, 19: 3, 20: 2, 21: 0, 22: 5, 23: 3 };
  const HIST_DATES = [
    [17, 11, 1989, 'Sametová revoluce'], [28, 10, 1918, 'vznik Československa'], [21, 8, 1968, 'invaze vojsk Varšavské smlouvy'],
    [1, 1, 1993, 'vznik České republiky'], [20, 7, 1969, 'přistání na Měsíci'], [9, 11, 1989, 'pád Berlínské zdi'],
    [14, 3, 1879, 'narození Alberta Einsteina'], [12, 4, 1961, 'let Jurije Gagarina'], [5, 5, 1945, 'Pražské povstání'],
    [1, 5, 2004, 'vstup Česka do EU'], [1, 9, 1939, 'začátek 2. světové války'], [4, 7, 1776, 'vyhlášení nezávislosti USA'],
    [14, 7, 1789, 'dobytí Bastily'], [7, 5, 1824, 'premiéra Beethovenovy 9. symfonie'], [6, 4, 1896, 'zahájení 1. novodobé olympiády'],
  ];
  const isLeap = (y) => y % 4 === 0 && (y % 100 !== 0 || y % 400 === 0);
  const daysIn = (m, y) => [31, isLeap(y) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][m - 1];
  const dayNum = (d) => (d === 0 ? 7 : d);
  const DOOM_L = [[0, 0], [0, 0], [2000, 2099], [2000, 2099], [1900, 2099], [1900, 2099], [1800, 2199], [1800, 2199], [1700, 2299], [1600, 2399]];
  function genDoom(L) {
    const [y1, y2] = lv(L, DOOM_L);
    let d = 0, m = 0, y, label = '';
    if (y1 === 0) y = new Date().getFullYear();
    else if (L >= 5 && Math.random() < 0.3) {
      const h = pick(HIST_DATES.filter((x) => x[2] >= y1 && x[2] <= y2));
      [d, m, y, label] = h;
    } else y = rnd(y1, y2);
    if (!d) { m = rnd(1, 12); d = rnd(1, daysIn(m, y)); }
    const leap = isLeap(y);
    const c = Math.floor(y / 100), yy = y % 100, anc = ANCHOR[c];
    const q12 = Math.floor(yy / 12), r12 = yy % 12, r4 = Math.floor(r12 / 4), s = q12 + r12 + r4;
    const dd = (anc + s) % 7;
    const ref = [leap ? 4 : 3, leap ? 29 : 28, 14, 4, 9, 6, 11, 8, 5, 10, 7, 12][m - 1];
    const refNote = m === 1 ? (leap ? ' (přestupný rok)' : '') : m === 2 ? ' (poslední den února)' : m === 3 ? ' (den π)' : '';
    const diff = d - ref, shift = ((diff % 7) + 7) % 7;
    const res = (dd + shift) % 7;
    const steps = [];
    if (y1 === 0) steps.push('Doomsday roku ' + y + ' je ' + DAY[dd] + '. To si na celý rok stačí zapamatovat.');
    else {
      steps.push('Kotva pro roky ' + c + '00–' + c + '99: ' + DAY[anc]);
      steps.push(yy === 0 ? 'Rok ' + y + ' je přímo na kotvě, posun 0' : yy + ' = ' + q12 + ' × 12 + ' + r12 + '; ' + r12 + ' ÷ 4 = ' + r4 + ' → posun ' + q12 + ' + ' + r12 + ' + ' + r4 + ' = ' + s);
      steps.push('Doomsday roku ' + y + ': ' + DAY[anc] + ' + ' + s + ' = ' + DAY[dd] + (s >= 7 ? ' (celé týdny vynech)' : ''));
    }
    steps.push('Záchytný den v ' + MONTH_IN[m - 1] + ': ' + ref + '. ' + m + '.' + refNote + ' je ' + DAY[dd]);
    steps.push(diff === 0 ? d + '. ' + m + '. je přímo záchytný den → ' + DAY[res]
      : d + ' − ' + ref + ' = ' + fmt(diff) + ' → posun o ' + shift + (diff < 0 || diff >= 7 ? ' (bez celých týdnů)' : '') + ' → ' + DAY[res]);
    steps.push(DAY[res] + ' = ' + dayNum(res));
    return {
      q: d + '. ' + m + '. ' + y, cap: (label ? label + ' · ' : '') + '1 = po … 7 = ne', answer: dayNum(res), note: DAY[res], steps,
      _check: new Date(Date.UTC(y, m - 1, d)).getUTCDay() === res,
    };
  }

  // ======================================================================= DOPLNĚNÉ TRIKY

  // Zámek 10: stejné desítky a jednotky dávají 10 (63 × 67), nebo zrcadlově (37 × 77).
  const LOCK_L = [[1, 4, 0], [1, 9, 0], [1, 9, 0], [10, 19, 0], [1, 19, 0], [1, 9, 1], [1, 9, 0.5], [10, 30, 0], [10, 30, 0.4], [10, 99, 0.3]];
  function genLock(L) {
    const [t1, t2, pAlt] = lv(L, LOCK_L);
    if (Math.random() < pAlt) {
      const p = rnd(1, 9), u = rnd(1, 9), q = 10 - p;
      const a = 10 * p + u, b = 10 * q + u, head = p * q + u, ans = a * b;
      return {
        q: a + ' × ' + b, answer: ans,
        steps: ['Desítky ' + p + ' + ' + q + ' = 10, jednotky stejné (' + u + ')', p + ' × ' + q + ' + ' + u + ' = ' + head, u + ' × ' + u + ' = ' + pad2(u * u), 'Slep za sebe: ' + fmt(ans)],
      };
    }
    const t = rnd(t1, t2), u = pick([1, 2, 3, 4, 6, 7, 8, 9]), v = 10 - u;
    const a = 10 * t + u, b = 10 * t + v, ans = a * b;
    return {
      q: fmt(a) + ' × ' + fmt(b), answer: ans,
      steps: ['Stejné desítky (' + t + '), jednotky ' + u + ' + ' + v + ' = 10', t + ' × ' + (t + 1) + ' = ' + fmt(t * (t + 1)), u + ' × ' + v + ' = ' + pad2(u * v), 'Slep za sebe: ' + fmt(ans)],
    };
  }

  // Dělení v poměru, poměr na procenta, dopočet celku.
  const dilu = (n) => (n === 1 ? 'díl' : n >= 2 && n <= 4 ? 'díly' : 'dílů');
  const ORD = ['první', 'druhý', 'třetí'];
  const TRIPLES = [[1, 2, 3], [2, 3, 5], [1, 3, 4], [1, 2, 5], [2, 3, 4], [3, 4, 5], [1, 4, 5], [2, 5, 7], [3, 5, 7], [1, 2, 7]];
  const RATIO_L = [
    { k: ['part'], s: [2, 4, 5, 10], m: [1, 10] }, { k: ['part'], s: [4, 5, 10], m: [2, 60] }, { k: ['pct'], s: [4, 5, 10, 20] },
    { k: ['part'], s: [3, 6, 7, 8, 9], m: [2, 50] }, { k: ['part', 'pct'], s: [5, 10, 20, 25], m: [2, 90] }, { k: ['part3'], m: [2, 40] },
    { k: ['whole', 'part'], s: [3, 5, 7, 8, 9, 10], m: [3, 60] }, { k: ['part3', 'whole', 'pct'], s: [8, 9, 11, 12, 20, 25], m: [5, 90] },
    { k: ['part', 'part3', 'whole', 'pct'], s: [7, 11, 12, 13, 15, 25, 50], m: [10, 150] },
    { k: ['part', 'part3', 'whole', 'pct'], s: [7, 11, 12, 13, 15, 16, 25, 50], m: [20, 400] },
  ];
  function pair(s) {
    let a;
    do { a = rnd(1, s - 1); } while (gcd(a, s - a) !== 1 && s > 2);
    return [a, s - a];
  }
  function genRatio(L) {
    const c = lv(L, RATIO_L);
    const kind = pick(c.k);
    if (kind === 'pct') {
      const s = pick(c.s.filter((x) => 100 % x === 0).concat(c.s.every((x) => 100 % x) ? [10] : []));
      const [a, b] = pair(s), one = 100 / s, ans = a * one;
      return {
        q: a + ' : ' + b, cap: 'kolik % je první díl?', unit: '%', answer: ans,
        steps: [a + ' + ' + b + ' = ' + s + ' ' + dilu(s), '1 díl = 100 % ÷ ' + s + ' = ' + fmt(one) + ' %', a + ' × ' + fmt(one) + ' % = ' + ans + ' % (a druhý ' + (100 - ans) + ' %)'],
      };
    }
    const u = rnd(c.m[0], c.m[1]);
    if (kind === 'part3') {
      const t = pick(TRIPLES), s = t[0] + t[1] + t[2], total = s * u, i = rnd(0, 2), ans = t[i] * u;
      return {
        q: fmt(total) + ' v poměru ' + t.join(' : '), cap: 'kolik je ' + ORD[i] + ' díl?', answer: ans,
        steps: [t.join(' + ') + ' = ' + s + ' ' + dilu(s), '1 díl = ' + fmt(total) + ' ÷ ' + s + ' = ' + fmt(u), ORD[i] + ': ' + t[i] + ' × ' + fmt(u) + ' = ' + fmt(ans)],
      };
    }
    const s = pick(c.s), [a, b] = pair(s), total = s * u;
    if (kind === 'whole') {
      const i = rnd(0, 1), part = [a, b][i] * u;
      return {
        q: a + ' : ' + b + ', ' + ORD[i] + ' díl ' + fmt(part), cap: 'kolik je celek?', answer: total,
        steps: [fmt(part) + ' odpovídá ' + [a, b][i] + ' ' + ([a, b][i] === 1 ? 'dílu' : 'dílům'), '1 díl = ' + fmt(part) + ' ÷ ' + [a, b][i] + ' = ' + fmt(u), 'Celek má ' + s + ' ' + dilu(s) + ': ' + s + ' × ' + fmt(u) + ' = ' + fmt(total)],
      };
    }
    const i = rnd(0, 1), ans = [a, b][i] * u;
    return {
      q: fmt(total) + ' v poměru ' + a + ' : ' + b, cap: 'kolik je ' + ORD[i] + ' díl?', answer: ans,
      steps: [a + ' + ' + b + ' = ' + s + ' ' + dilu(s), '1 díl = ' + fmt(total) + ' ÷ ' + s + ' = ' + fmt(u), ORD[i] + ': ' + [a, b][i] + ' × ' + fmt(u) + ' = ' + fmt(ans) + ' (druhý ' + fmt(total - ans) + ')'],
    };
  }

  // Porovnání zlomků: rozdíl od 1, polovina jako kotva, stejný čitatel, do kříže.
  const CMP_L = [['one'], ['one', 'num'], ['half', 'one'], ['half', 'num', 'one'], ['one2', 'half'], ['one2', 'cross'], ['cross', 'one2', 'half'], ['cross'], ['cross', 'one2'], ['cross']];
  function genCmpFrac(L) {
    const kind = pick(lv(L, CMP_L));
    const big = L >= 5;
    let f1, f2, steps;
    const F = (p, q) => p + '/' + q;
    if (kind === 'one' || kind === 'one2') {
      const k = kind === 'one' ? 1 : pick([2, 3]);
      if (kind === 'one' && Math.random() < 0.2) {
        const e = rnd(1, 3), n1 = 10 ** e, n2 = 10 ** (e + 1);
        f1 = [n1 - 1, n1]; f2 = [n2 - 1, n2];
      } else {
        let q1, q2;
        do { q1 = rnd(k + 2, big ? 40 : 15); q2 = rnd(k + 2, big ? 40 : 15); } while (q1 === q2 || gcd(k, q1) !== 1 || gcd(k, q2) !== 1);
        f1 = [q1 - k, q1]; f2 = [q2 - k, q2];
      }
      const [s1, s2] = [f1[1], f2[1]];
      steps = ['Do jedné chybí: ' + F(f1[0], s1) + ' → ' + F(k, s1) + ', ' + F(f2[0], s2) + ' → ' + F(k, s2),
        'Menší chybějící kousek = blíž k jedničce: ' + F(k, Math.max(s1, s2)) + ' < ' + F(k, Math.min(s1, s2))];
    } else if (kind === 'half') {
      const q = 2 * rnd(3, big ? 15 : 8) + 1, s = 2 * rnd(3, big ? 15 : 8) + 1;
      f1 = [(q - 1) / 2, q]; f2 = [(s + 1) / 2, s];
      steps = [F(f1[0], q) + ' je méně než polovina (' + f1[0] + ' < ' + fmt(q / 2) + ')', F(f2[0], s) + ' je víc než polovina (' + f2[0] + ' > ' + fmt(s / 2) + ')'];
    } else if (kind === 'num') {
      let a, q1, q2;
      do { a = rnd(2, 9); q1 = rnd(a + 1, 20); q2 = rnd(a + 1, 20); } while (q1 === q2 || gcd(a, q1) !== 1 || gcd(a, q2) !== 1);
      f1 = [a, q1]; f2 = [a, q2];
      steps = ['Stejný čitatel ' + a + ': čím menší jmenovatel, tím větší díly', F(a, Math.min(q1, q2)) + ' > ' + F(a, Math.max(q1, q2))];
    } else {
      let tries = 0;
      do {
        const q1 = rnd(5, 30), q2 = rnd(5, 30);
        f1 = [rnd(1, q1 - 1), q1]; f2 = [rnd(1, q2 - 1), q2];
        tries++;
      } while (gcd(f1[0], f1[1]) !== 1 || gcd(f2[0], f2[1]) !== 1 || f1[0] * f2[1] === f2[0] * f1[1] || f1[1] === f2[1] ||
        (Math.abs(f1[0] / f1[1] - f2[0] / f2[1]) > (L >= 9 ? 0.02 : 0.05) && tries < 500));
      if (Math.random() < 0.5) [f1, f2] = [f2, f1];
      const x = f1[0] * f2[1], y = f2[0] * f1[1];
      steps = ['Do kříže: ' + f1[0] + ' × ' + f2[1] + ' = ' + x + ' (první), ' + f2[0] + ' × ' + f1[1] + ' = ' + y + ' (druhý)', (x > y ? 'První' : 'Druhý') + ' součin je větší'];
    }
    if (kind !== 'cross' && Math.random() < 0.5) [f1, f2] = [f2, f1];
    const first = f1[0] * f2[1] > f2[0] * f1[1], ans = first ? 1 : 2;
    steps.push('Větší je ' + F(...(first ? f1 : f2)) + ' → odpověď ' + ans);
    return { q: F(...f1) + ' nebo ' + F(...f2), cap: 'který je větší? 1 = první, 2 = druhý', answer: ans, steps };
  }

  // Poslední číslice: součin, součet, mocniny a vyřazování v kvízu.
  const CYCLES = { 2: [2, 4, 8, 6], 3: [3, 9, 7, 1], 4: [4, 6], 7: [7, 9, 3, 1], 8: [8, 4, 2, 6], 9: [9, 1] };
  const LAST_L = [['mul'], ['mul', 'add'], ['mul', 'add', 'sq'], ['mul3', 'add', 'quiz'], ['mul3', 'sq', 'quiz'], ['pow'], ['pow', 'quiz', 'mul3'],
    ['pow', 'quiz'], ['pow', 'quiz', 'mul3'], ['pow', 'quiz']];
  function genLastDig(L) {
    const kind = pick(lv(L, LAST_L));
    const d = (n) => n % 10;
    if (kind === 'pow') {
      const base = pick([2, 3, 4, 7, 8, 9]), cyc = CYCLES[base], e = rnd(5, L >= 9 ? 99 : 40);
      const r = e % cyc.length, ans = cyc[(r + cyc.length - 1) % cyc.length];
      return {
        q: base + sup(e), cap: 'poslední číslice?', answer: ans,
        steps: ['Poslední číslice mocnin ' + base + ' se opakují: ' + cyc.join(', ') + ' …',
          e + ' ÷ ' + cyc.length + ' = ' + Math.floor(e / cyc.length) + ', zbytek ' + r + (r === 0 ? ' → poslední v cyklu' : ' → ' + r + '. v cyklu'), 'Končí na ' + ans],
      };
    }
    if (kind === 'add') {
      const n = rnd(3, 4), xs = [];
      while (xs.length < n) xs.push(rnd(L >= 3 ? 100 : 10, L >= 3 ? 999 : 99));
      const ld = xs.map(d), s = ld.reduce((a, b) => a + b, 0), ans = d(s);
      return { q: xs.map((x) => fmt(x)).join(' + '), cap: 'poslední číslice součtu?', answer: ans, steps: ['Sečti jen poslední číslice: ' + ld.join(' + ') + ' = ' + s, 'Končí na ' + ans + ' (celkem ' + fmt(xs.reduce((a, b) => a + b, 0)) + ')'] };
    }
    if (kind === 'sq') {
      const n = rnd(13, 999), ans = d(d(n) * d(n));
      return { q: fmt(n) + '²', cap: 'poslední číslice?', answer: ans, steps: ['Rozhoduje jen ' + d(n) + ' × ' + d(n) + ' = ' + d(n) * d(n), 'Končí na ' + ans + ' (' + fmt(n) + '² = ' + fmt(n * n) + ')'] };
    }
    if (kind === 'mul3') {
      const xs = [rnd(12, 99), rnd(12, 99), rnd(3, 19)];
      const p1 = d(xs[0]) * d(xs[1]), ans = d(d(p1) * d(xs[2]));
      return {
        q: xs.join(' × '), cap: 'poslední číslice?', answer: ans,
        steps: [d(xs[0]) + ' × ' + d(xs[1]) + ' = ' + p1 + ' → ' + d(p1), d(p1) + ' × ' + d(xs[2]) + ' = ' + d(p1) * d(xs[2]) + ' → ' + ans, 'Končí na ' + ans],
      };
    }
    const a = rnd(L >= 5 ? 23 : 12, 99), b = rnd(L >= 5 ? 23 : 12, 99), full = a * b, ld = d(d(a) * d(b));
    if (kind === 'quiz') {
      let fake;
      do { fake = full + pick([-9, -7, -3, -2, -1, 1, 2, 3, 7, 9]); } while (d(fake) === ld);
      const swap = Math.random() < 0.5, o1 = swap ? fake : full, o2 = swap ? full : fake, ans = swap ? 2 : 1;
      return {
        q: a + ' × ' + b, cap: fmt(o1) + ' (1), nebo ' + fmt(o2) + ' (2)?', capBig: true, answer: ans,
        steps: ['Poslední číslice: ' + d(a) + ' × ' + d(b) + ' = ' + d(a) * d(b) + ' → výsledek končí na ' + ld, fmt(fake) + ' končí na ' + d(fake) + ', to nemůže být', 'Správně je ' + fmt(full) + ' → odpověď ' + ans],
      };
    }
    return { q: a + ' × ' + b, cap: 'poslední číslice výsledku?', answer: ld, steps: ['Stačí poslední číslice: ' + d(a) + ' × ' + d(b) + ' = ' + d(a) * d(b), 'Končí na ' + ld + ' (' + a + ' × ' + b + ' = ' + fmt(full) + ')'] };
  }

  // ======================================================================= ZE ŽIVOTA

  const kc = (n) => fmt(n) + ' Kč';
  const mil = (n) => fmt(n / 1e6) + ' mil. Kč';
  const isInt = (x) => Math.abs(x - Math.round(x)) < 1e-9;
  // Generuj, dokud podmínka neplatí (s pojistkou proti nekonečné smyčce).
  function until(make, ok) {
    let v, i = 0;
    do { v = make(); } while (!ok(v) && ++i < 1000);
    return v;
  }
  const mkm = (m) => (m >= 1000 ? fmt(m / 1000) + ' km' : fmt(m) + ' m');
  const lidi = (n) => (n <= 4 ? 'lidi' : 'lidí');

  // Sklon a spád: procenta, poměr 1 : n, rampy, stupně.
  const SLOPE_L = [['drain', 'h'], ['h', 'pct', 'drain'], ['ratio', 'ramp', 'h'], ['pct', 'ramp', 'ratio', 'drain'], ['h', 'pct', 'ramp', 'ratio'],
    ['deg', 'pct', 'ramp', 'h'], ['deg', 'pct', 'ratio', 'ramp'], ['deg', 'h', 'pct', 'ramp'], ['deg', 'pct', 'h', 'ratio'], ['deg', 'pct', 'h', 'ramp']];
  function genSlope(L) {
    const kind = pick(lv(L, SLOPE_L));
    const big = L >= 5;
    if (kind === 'drain') {
      const v = until(() => ({ p: pick(big ? [1, 1.5, 2, 2.5, 3] : [1, 2, 3]), m: big ? rnd(3, 24) / 2 : rnd(2, 12) }), (o) => isInt(o.p * o.m));
      const ans = Math.round(v.p * v.m);
      return {
        q: 'spád ' + fmt(v.p) + ' % na ' + fmt(v.m) + ' m', cap: 'o kolik cm klesne odpad?', unit: 'cm', answer: ans,
        steps: [fmt(v.p) + ' % = ' + fmt(v.p) + ' cm na každý metr délky', fmt(v.p) + ' cm × ' + fmt(v.m) + ' = ' + ans + ' cm'],
      };
    }
    if (kind === 'h') {
      const p = rnd(big ? 3 : 4, big ? 18 : 12);
      const len = until(() => (big ? rnd(3, 60) * 50 : rnd(2, 30) * 100), (x) => isInt((p * x) / 100));
      const ans = Math.round((p * len) / 100), hund = len / 100;
      return {
        q: 'stoupání ' + p + ' % na ' + mkm(len), cap: 'o kolik metrů vystoupáš?', unit: 'm', answer: ans,
        steps: [p + ' % = ' + p + ' m výšky na každých 100 m', mkm(len) + (len >= 1000 ? ' = ' + fmt(len) + ' m' : '') + ' = ' + fmt(hund) + ' × 100 m',
          fmt(hund) + ' × ' + p + ' = ' + ans + ' m'],
      };
    }
    if (kind === 'pct') {
      const p = rnd(2, big ? 25 : 12);
      const len = until(() => (big ? rnd(2, 40) * 50 : rnd(2, 10) * 100), (x) => isInt((p * x) / 100));
      const rise = Math.round((p * len) / 100);
      return {
        q: '+' + rise + ' m na ' + mkm(len), cap: 'jaký je sklon v %?', unit: '%', answer: p,
        steps: ['Sklon = kolik metrů výšky připadá na 100 m délky', mkm(len) + ' = ' + fmt(len / 100) + ' × 100 m', rise + ' ÷ ' + fmt(len / 100) + ' = ' + p + ' → ' + p + ' %'],
      };
    }
    if (kind === 'ratio') {
      const n = pick([2, 4, 5, 10, 20, 25, 50]), p = 100 / n;
      if (Math.random() < 0.5) {
        return {
          q: 'sklon 1 : ' + n, cap: 'kolik je to procent?', unit: '%', answer: p,
          steps: ['1 : ' + n + ' = 1 m výšky na ' + n + ' m délky', 'Na 100 m: 100 ÷ ' + n + ' = ' + p + ' m → ' + p + ' %'],
        };
      }
      return {
        q: 'sklon ' + p + ' %', cap: 'jako poměr 1 : ?', answer: n,
        steps: [p + ' % = ' + p + ' m výšky na 100 m délky', '1 m výšky tedy na 100 ÷ ' + p + ' = ' + n + ' m → 1 : ' + n],
      };
    }
    if (kind === 'ramp') {
      const n = pick(big ? [8, 10, 12, 15, 16, 20] : [10, 12, 20]);
      const h = pick(big ? [12, 15, 18, 20, 25, 30, 35, 40, 45, 60, 75] : [10, 15, 20, 25, 30, 40, 50]);
      const ans = h * n;
      return {
        q: 'rampa 1 : ' + n + ', výška ' + h + ' cm', cap: 'jak dlouhá musí být? (cm)', unit: 'cm', answer: ans,
        steps: ['1 : ' + n + ' = na každý centimetr výšky ' + n + ' cm délky', h + ' × ' + n + ' = ' + fmt(ans) + ' cm' + (ans >= 100 ? ' = ' + fmt(ans / 100) + ' m' : '')],
      };
    }
    if (Math.random() < 0.6) {
      const p = rnd(3, L >= 8 ? 30 : 20), ex = (Math.atan(p / 100) * 180) / Math.PI;
      return {
        q: 'sklon ' + p + ' %', cap: '≈ kolik stupňů? (±6 %)', unit: '°', answer: ex, approx: true, tol: 0.06, dec: true,
        steps: ['U mírných sklonů platí: stupně ≈ procenta × 0,57 (něco přes polovinu)', p + ' × 0,57 ≈ ' + fmt(p * 0.57, 1) + '°', 'Přesně ' + fmt(ex, 2) + '°'],
      };
    }
    const d = rnd(2, 14), ex = Math.tan((d * Math.PI) / 180) * 100;
    return {
      q: 'sklon ' + d + '°', cap: '≈ kolik procent? (±6 %)', unit: '%', answer: ex, approx: true, tol: 0.06, dec: true,
      steps: ['Procenta ≈ stupně × 1,75 (o tři čtvrtiny víc)', d + ' × 1,75 ≈ ' + fmt(d * 1.75, 1) + ' %', 'Přesně ' + fmt(ex, 2) + ' %. Pozor: 45° je 100 %, ne 50 %'],
    };
  }

  // Hypotéka: úrok za měsíc, kolik jde na dluh, celkem zaplaceno, přeplatek, odhad splátky.
  const annuity = (P, r, Y) => { const i = r / 1200, n = Y * 12; return (P * i) / (1 - Math.pow(1 + i, -n)); };
  const MORT_L = [['int1'], ['int1', 'total'], ['total', 'int1', 'share'], ['pay', 'int1', 'share'], ['pay', 'over', 'share'], ['pay', 'over', 'total', 'share'],
    ['pay', 'over', 'share', 'int1'], ['pay', 'over', 'total'], ['pay', 'over', 'share'], ['pay', 'over']];
  const RATES = [3, 3.6, 3.9, 4.2, 4.5, 4.8, 5.1, 5.4, 6, 6.6, 7.2];
  const pctTxt = (r) => fmt(r) + ' %';
  const MORT_PER = { 30: 0, 25: 500, 20: 1200 };
  function genMortgage(L) {
    const kind = pick(lv(L, MORT_L));
    if (kind === 'int1' || kind === 'share') {
      const v = until(() => ({ P: L <= 2 ? rnd(1, 8) * 1e6 : rnd(10, 90) * 1e5, r: pick(L <= 1 ? [3, 3.6, 4.8, 6] : RATES) }), (o) => isInt((o.P * o.r) / 1200));
      const yr = (v.P * v.r) / 100, mo = Math.round(yr / 12);
      const steps = ['Roční úrok: ' + pctTxt(v.r) + ' z ' + fmt(v.P) + ' = ' + fmt(yr) + ' Kč', 'Za měsíc: ' + fmt(yr) + ' ÷ 12 = ' + fmt(mo) + ' Kč'];
      if (kind === 'int1') return { q: mil(v.P) + ' · úrok ' + pctTxt(v.r), cap: 'kolik Kč je úrok za první měsíc?', unit: 'Kč', answer: mo, steps };
      const S = Math.ceil(annuity(v.P, v.r, pick([20, 25, 30])) / 100) * 100;
      return {
        q: mil(v.P) + ' · ' + pctTxt(v.r) + ' · splátka ' + kc(S), cap: 'kolik z první splátky sníží dluh?', unit: 'Kč', answer: S - mo,
        steps: steps.concat(['Na dluh jde jen zbytek: ' + fmt(S) + ' − ' + fmt(mo) + ' = ' + fmt(S - mo) + ' Kč']),
      };
    }
    if (kind === 'total') {
      const S = L <= 2 ? rnd(16, 60) * 500 : rnd(80, 400) * 100, Y = pick([15, 20, 25, 30]), y1 = S * 12, ans = y1 * Y;
      return {
        q: 'splátka ' + kc(S) + ' · ' + Y + ' let', cap: 'kolik zaplatíš celkem?', unit: 'Kč', answer: ans,
        steps: ['Za rok: ' + fmt(S) + ' × 12 = ' + fmt(S * 10) + ' + ' + fmt(S * 2) + ' = ' + fmt(y1) + ' Kč', 'Za ' + Y + ' let: ' + fmt(y1) + ' × ' + Y + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    const Y = kind === 'over' ? pick([20, 25, 30]) : L <= 4 ? 30 : pick([20, 25, 30]);
    const r = pick(L <= 4 ? [4, 5, 6] : L <= 6 ? [3, 4, 5, 6, 7] : [3, 3.5, 4, 4.5, 5, 5.5, 6, 6.5, 7]);
    const P = (L <= 4 ? rnd(2, 8) : rnd(2, 16) / 2) * 1e6;
    if (kind === 'over') {
      const S = Math.round(annuity(P, r, Y) / 100) * 100, tot = S * 12 * Y, ans = tot - P;
      return {
        q: mil(P) + ' · ' + Y + ' let · splátka ' + kc(S), cap: 'kolik přeplatíš?', unit: 'Kč', answer: ans,
        steps: ['Celkem: ' + fmt(S) + ' × 12 × ' + Y + ' = ' + fmt(S * 12) + ' × ' + Y + ' = ' + fmt(tot) + ' Kč', 'Přeplatek: ' + fmt(tot) + ' − ' + fmt(P) + ' = ' + fmt(ans) + ' Kč',
          'Bance vrátíš ' + fmt(tot / P, 2) + '× víc, než kolik je půjčka'],
      };
    }
    const d = (r - 5) * 600, per = 5400 + d + MORT_PER[Y], est = (per * P) / 1e6, ex = annuity(P, r, Y);
    const chain = fmt(5400) + (d ? (d > 0 ? ' + ' : ' − ') + fmt(Math.abs(d)) : '') + (MORT_PER[Y] ? ' + ' + fmt(MORT_PER[Y]) : '');
    return {
      q: mil(P) + ' · ' + Y + ' let · ' + pctTxt(r), cap: '≈ měsíční splátka? (±5 %)', unit: 'Kč', answer: ex, approx: true, tol: 0.05,
      steps: ['Pomůcka: 1 milion na 30 let při 5 % ≈ ' + fmt(5400) + ' Kč měsíčně', 'Každé procento úroku ± 600 Kč' + (MORT_PER[Y] ? ', na ' + Y + ' let přidej ' + fmt(MORT_PER[Y]) + ' Kč' : ''),
        'Na milion: ' + (chain === fmt(per) ? fmt(per) + ' Kč, přímo podle pomůcky' : chain + ' = ' + fmt(per) + ' Kč'), '× ' + fmt(P / 1e6) + ' ≈ ' + fmt(est) + ' Kč', 'Přesně (vzorec anuity): ' + fmt(Math.round(ex)) + ' Kč'],
    };
  }

  // Půjčky: přeplatek v Kč a v %, úrok z kreditky, měsíční sazba na roční, rychlé půjčky.
  const LOAN_L = [['over'], ['over', 'card'], ['over', 'overpct', 'card'], ['overpct', 'short', 'card'], ['overpct', 'short', 'cardyear', 'over'],
    ['cardyear', 'overpct', 'short', 'over'], ['cardyear', 'overpct', 'short', 'card'], ['cardyear', 'overpct', 'over'], ['cardyear', 'overpct', 'short'], ['cardyear', 'overpct', 'card']];
  function genLoan(L) {
    const kind = pick(lv(L, LOAN_L));
    if (kind === 'over') {
      const step = L <= 2 ? 100 : 10;
      const v = until(() => {
        const n = pick(L <= 2 ? [10, 12, 20] : [12, 18, 24, 36, 48]);
        const P = pick(L <= 2 ? [10000, 20000, 30000, 50000] : [15000, 25000, 40000, 60000, 80000, 120000, 150000]);
        const S = Math.round((P * (1 + rnd(8, 35) / 100)) / n / step) * step;
        return { n, P, S };
      }, (o) => o.S * o.n - o.P >= o.P * 0.03);
      const tot = v.S * v.n, ans = tot - v.P;
      return {
        q: 'půjčka ' + kc(v.P) + ' · ' + v.n + ' × ' + kc(v.S), cap: 'kolik přeplatíš?', unit: 'Kč', answer: ans,
        steps: ['Zaplatíš: ' + v.n + ' × ' + fmt(v.S) + ' = ' + fmt(tot) + ' Kč', 'Přeplatek: ' + fmt(tot) + ' − ' + fmt(v.P) + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    if (kind === 'overpct') {
      const v = until(() => {
        const P = pick([10000, 12000, 20000, 24000, 30000, 40000, 50000, 60000, 100000]), n = pick([6, 10, 12, 18, 20, 24, 36]), k = rnd(L >= 6 ? 3 : 5, 40);
        return { P, n, k, S: (P * (100 + k)) / 100 / n };
      }, (o) => isInt(o.S));
      const tot = v.S * v.n, over = tot - v.P, zero = Math.random() < 0.35;
      return {
        q: (zero ? 'zboží ' : 'půjčka ') + kc(v.P) + ' · ' + v.n + ' × ' + kc(v.S), cap: (zero ? 'splátky „bez úroku“ · ' : '') + 'kolik % přeplatíš?', unit: '%', answer: v.k,
        steps: ['Zaplatíš: ' + v.n + ' × ' + fmt(v.S) + ' = ' + fmt(tot) + ' Kč', 'Přeplatek: ' + fmt(tot) + ' − ' + fmt(v.P) + ' = ' + fmt(over) + ' Kč',
          '1 % z ' + fmt(v.P) + ' = ' + fmt(v.P / 100) + ' Kč → ' + fmt(over) + ' ÷ ' + fmt(v.P / 100) + ' = ' + v.k + ' %',
          zero ? 'Úrok je nula, ale poplatky a pojištění dělají ' + v.k + ' %' : 'Pozor: dluh během splácení klesá, skutečná roční sazba (RPSN) je vyšší'],
      };
    }
    if (kind === 'card') {
      const v = until(() => ({ D: rnd(L <= 2 ? 2 : 5, L <= 2 ? 20 : 80) * 1000 + (L >= 4 ? pick([0, 500]) : 0), m: pick(L <= 2 ? [1, 2, 3] : [1.5, 1.9, 2, 2.2, 2.5, 2.9]) }),
        (o) => isInt((o.D * o.m) / 100));
      const ans = Math.round((v.D * v.m) / 100);
      return {
        q: 'dluh ' + kc(v.D) + ' · ' + fmt(v.m) + ' % měsíčně', cap: 'kolik Kč úroku za měsíc?', unit: 'Kč', answer: ans,
        steps: ['1 % z ' + fmt(v.D) + ' = ' + fmt(v.D / 100) + ' Kč', fmt(v.m) + ' × ' + fmt(v.D / 100) + ' = ' + fmt(ans) + ' Kč', 'Za rok by to bylo přes ' + fmt(ans * 12) + ' Kč'],
      };
    }
    if (kind === 'cardyear') {
      const m = pick([1, 1.2, 1.5, 1.8, 2, 2.5, 3]), ex = (Math.pow(1 + m / 100, 12) - 1) * 100, add = 0.66 * m * m;
      return {
        q: fmt(m) + ' % měsíčně', cap: '≈ kolik % ročně i s úrokem z úroku? (±3 %)', unit: '%', answer: ex, approx: true, tol: 0.03, dec: true,
        steps: ['Bez úroku z úroku: 12 × ' + fmt(m) + ' = ' + fmt(12 * m) + ' %', 'Úrok z úroku přidá zhruba 2/3 × ' + fmt(m) + '² ≈ ' + fmt(add, 1) + ' %',
          '≈ ' + fmt(12 * m + add, 1) + ' %, přesně ' + fmt(ex, 2) + ' %'],
      };
    }
    const P = pick([2000, 3000, 4000, 5000, 6000, 8000, 10000]), m = pick([5, 10, 15, 20, 25]), R = (P * (100 + m)) / 100;
    const yr = (Math.pow(1 + m / 100, 12) - 1) * 100;
    return {
      q: kc(P) + ' → ' + kc(R) + ' za měsíc', cap: 'rychlá půjčka · kolik % za měsíc?', unit: '%', answer: m,
      steps: ['Navíc: ' + fmt(R) + ' − ' + fmt(P) + ' = ' + fmt(R - P) + ' Kč', fmt(R - P) + ' z ' + fmt(P) + ' = ' + m + ' %',
        'Kdyby to tak šlo celý rok, s úrokem z úroku je to ' + fmt(Math.round(yr)) + ' % ročně'],
    };
  }

  // Auto: litry na cestu, dojezd, cena cesty, spotřeba z tankování, cena za km, elektroauto.
  const FUEL_L = [['liters'], ['liters', 'range'], ['range', 'cost', 'liters'], ['cost', 'range', 'ev'], ['cons', 'cost', 'ev', 'range'],
    ['cons', 'perkm', 'cost', 'range'], ['cons', 'perkm', 'cost', 'ev'], ['cons', 'perkm', 'cost', 'range'], ['cons', 'perkm', 'cost', 'ev'], ['cons', 'perkm', 'cost']];
  function genFuel(L) {
    const kind = pick(lv(L, FUEL_L));
    const C = L <= 3 ? [5, 6, 7, 8] : [4.5, 5, 5.5, 6, 6.5, 7, 7.5, 8];
    if (kind === 'liters') {
      const v = until(() => ({ c: pick(C), d: L <= 2 ? rnd(1, 9) * 100 : rnd(4, 30) * 50 }), (o) => isInt((o.c * o.d) / 100));
      const ans = Math.round((v.c * v.d) / 100);
      return {
        q: fmt(v.d) + ' km · ' + fmt(v.c) + ' l/100 km', cap: 'kolik litrů spotřebuješ?', unit: 'l', answer: ans,
        steps: [fmt(v.d) + ' km = ' + fmt(v.d / 100) + ' × 100 km', fmt(v.d / 100) + ' × ' + fmt(v.c) + ' l = ' + ans + ' l'],
      };
    }
    if (kind === 'range') {
      const v = until(() => ({ c: pick(C), t: pick([35, 40, 42, 45, 48, 50, 55, 60, 65, 70]) }), (o) => isInt((o.t / o.c) * 10));
      const k = v.t / v.c, ans = Math.round(k * 100);
      return {
        q: 'nádrž ' + v.t + ' l · ' + fmt(v.c) + ' l/100 km', cap: 'kolik km ujedeš?', unit: 'km', answer: ans,
        steps: ['Na každých 100 km padne ' + fmt(v.c) + ' l', v.t + ' ÷ ' + fmt(v.c) + ' = ' + fmt(k) + ' → ' + fmt(k) + ' × 100 km', 'Dojezd ' + fmt(ans) + ' km'],
      };
    }
    if (kind === 'cost') {
      const v = until(() => ({ c: pick(C), d: rnd(2, 12) * 50, p: rnd(L <= 4 ? 34 : 30, 42) }), (o) => isInt((o.c * o.d) / 100));
      const l = Math.round((v.c * v.d) / 100), ans = l * v.p;
      return {
        q: fmt(v.d) + ' km · ' + fmt(v.c) + ' l/100 km', cap: 'palivo ' + v.p + ' Kč/l · kolik Kč za cestu?', unit: 'Kč', answer: ans,
        steps: ['Litry: ' + fmt(v.d / 100) + ' × ' + fmt(v.c) + ' = ' + l + ' l', l + ' × ' + v.p + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    if (kind === 'cons') {
      const v = until(() => ({ l: rnd(25, 55), d: rnd(30, 90) * 10 }), (o) => o.l / o.d >= 0.04 && o.l / o.d <= 0.095);
      const ex = (v.l / v.d) * 100, tolAbs = L >= 8 ? 0.1 : 0.2;
      return {
        q: 'natankováno ' + v.l + ' l po ' + fmt(v.d) + ' km', cap: '≈ spotřeba na 100 km? (±' + fmt(tolAbs) + ' l)', unit: 'l', answer: ex, approx: true, tolAbs, dec: true,
        steps: ['Spotřeba = litry ÷ počet stovek km', fmt(v.d) + ' km = ' + fmt(v.d / 100) + ' × 100 km', v.l + ' ÷ ' + fmt(v.d / 100) + ' ≈ ' + fmt(ex, 2) + ' l/100 km'],
      };
    }
    if (kind === 'perkm') {
      const c = pick(C), p = rnd(30, 42), ex = (c * p) / 100;
      return {
        q: fmt(c) + ' l/100 km · ' + p + ' Kč/l', cap: '≈ kolik Kč stojí 1 km? (±0,05)', unit: 'Kč', answer: ex, approx: true, tolAbs: 0.05, dec: true,
        steps: ['Na 100 km: ' + fmt(c) + ' × ' + p + ' = ' + fmt(c * p) + ' Kč', 'Na 1 km: ÷ 100 = ' + fmt(ex, 2) + ' Kč'],
      };
    }
    const v = until(() => ({ e: pick([14, 15, 16, 17, 18, 20]), d: rnd(1, 8) * 50, p: pick([5, 6, 7, 8, 9, 10, 12]) }), (o) => isInt((o.e * o.d) / 100));
    const kwh = Math.round((v.e * v.d) / 100);
    if (Math.random() < 0.5) {
      return {
        q: 'elektroauto ' + v.e + ' kWh/100 km · ' + v.d + ' km', cap: 'kolik kWh spotřebuje?', unit: 'kWh', answer: kwh,
        steps: [v.d + ' km = ' + fmt(v.d / 100) + ' × 100 km', fmt(v.d / 100) + ' × ' + v.e + ' = ' + kwh + ' kWh'],
      };
    }
    return {
      q: v.e + ' kWh/100 km · ' + v.d + ' km', cap: 'elektřina ' + v.p + ' Kč/kWh · kolik Kč?', unit: 'Kč', answer: kwh * v.p,
      steps: ['Energie: ' + fmt(v.d / 100) + ' × ' + v.e + ' = ' + kwh + ' kWh', kwh + ' × ' + v.p + ' = ' + fmt(kwh * v.p) + ' Kč'],
    };
  }

  // Cesta: čas, průměrná rychlost, vzdálenost, tempo běhu, km/h ↔ m/s, měřítko mapy.
  const TRAVEL_L = [['time', 'dist'], ['time', 'avg', 'dist'], ['scale', 'time', 'avg'], ['speed', 'scale', 'dist', 'time'], ['pace', 'speed', 'avg', 'time'],
    ['pace', 'speed', 'scale', 'avg', 'dist'], ['pace', 'speed', 'scale', 'time', 'avg'], ['pace', 'speed', 'scale', 'avg'], ['pace', 'speed', 'time', 'avg'], ['pace', 'speed', 'scale', 'avg']];
  const SPEEDS = [30, 40, 45, 50, 60, 70, 75, 80, 90, 100, 110, 120, 130];
  const PACES = [[150, 24], [180, 20], [200, 18], [225, 16], [240, 15], [300, 12], [360, 10], [400, 9], [450, 8]];
  const mmss = (s) => Math.floor(s / 60) + ':' + pad2(s % 60);
  function genTravel(L) {
    const kind = pick(lv(L, TRAVEL_L));
    if (kind === 'time') {
      const v = until(() => ({ s: pick(L <= 2 ? [30, 60, 90, 120] : SPEEDS), d: L <= 2 ? rnd(1, 20) * 10 : rnd(2, 80) * 5 }),
        (o) => isInt((o.d * 60) / o.s) && (o.d * 60) / o.s >= 10 && (o.d * 60) / o.s <= 240);
      const ans = Math.round((v.d * 60) / v.s);
      const nice = 60 % v.s === 0 || v.s % 30 === 0;
      return {
        q: v.d + ' km rychlostí ' + v.s + ' km/h', cap: 'kolik minut to trvá?', unit: 'min', answer: ans,
        steps: nice ? [v.s + ' km/h = ' + fmt(v.s / 60) + ' km za minutu', v.d + ' ÷ ' + fmt(v.s / 60) + ' = ' + ans + ' min']
          : ['Minuty = km × 60 ÷ rychlost', v.d + ' × 60 = ' + fmt(v.d * 60) + ', ÷ ' + v.s + ' = ' + ans + ' min'],
      };
    }
    if (kind === 'avg') {
      const v = until(() => ({ s: pick(SPEEDS), t: pick(L <= 2 ? [15, 20, 30, 60] : [10, 12, 15, 20, 24, 30, 40, 45, 50, 75, 90]) }), (o) => isInt((o.s * o.t) / 60));
      const d = Math.round((v.s * v.t) / 60);
      return {
        q: d + ' km za ' + v.t + ' min', cap: 'průměrná rychlost v km/h?', unit: 'km/h', answer: v.s,
        steps: 60 % v.t === 0 ? ['Hodina je ' + 60 / v.t + ' × ' + v.t + ' min', d + ' × ' + 60 / v.t + ' = ' + v.s + ' km/h']
          : ['km/h = km × 60 ÷ minuty', d + ' × 60 = ' + fmt(d * 60) + ', ÷ ' + v.t + ' = ' + v.s + ' km/h'],
      };
    }
    if (kind === 'dist') {
      const v = until(() => ({ s: pick(L <= 2 ? [30, 60, 90, 120] : SPEEDS), t: pick([10, 15, 20, 30, 40, 45, 50, 90]) }), (o) => isInt((o.s * o.t) / 60));
      const d = Math.round((v.s * v.t) / 60);
      return {
        q: v.s + ' km/h po dobu ' + v.t + ' min', cap: 'kolik km ujedeš?', unit: 'km', answer: d,
        steps: v.s % 30 === 0 ? [v.s + ' km/h = ' + fmt(v.s / 60) + ' km za minutu', fmt(v.s / 60) + ' × ' + v.t + ' = ' + d + ' km']
          : 60 % v.t === 0 ? [v.t + ' min = 1/' + 60 / v.t + ' hodiny', v.s + ' ÷ ' + 60 / v.t + ' = ' + d + ' km']
            : ['km = rychlost × minuty ÷ 60', v.s + ' × ' + v.t + ' = ' + fmt(v.s * v.t) + ', ÷ 60 = ' + d + ' km'],
      };
    }
    if (kind === 'pace') {
      if (L >= 7 && Math.random() < 0.5) {
        const s = rnd(25, 42) * 10, ex = 3600 / s;
        return {
          q: 'tempo ' + mmss(s) + ' min/km', cap: '≈ kolik km/h? (±0,2)', unit: 'km/h', answer: ex, approx: true, tolAbs: 0.2, dec: true,
          steps: ['km/h = 60 ÷ minuty na km', mmss(s) + ' = ' + fmt(s / 60, 2) + ' min', '60 ÷ ' + fmt(s / 60, 2) + ' ≈ ' + fmt(ex, 1) + ' km/h'],
        };
      }
      const [s, kmh] = pick(PACES);
      if (Math.random() < 0.5) {
        return {
          q: 'tempo ' + mmss(s) + ' min/km', cap: 'kolik je to km/h?', unit: 'km/h', answer: kmh,
          steps: ['km/h = 60 ÷ minuty na km', mmss(s) + ' = ' + fmt(s / 60) + ' min', '60 ÷ ' + fmt(s / 60) + ' = ' + kmh + ' km/h'],
        };
      }
      return {
        q: kmh + ' km/h', cap: 'kolik sekund trvá 1 km?', unit: 's', answer: s,
        steps: ['Hodina má 3 600 s', '3 600 ÷ ' + kmh + ' = ' + s + ' s = ' + mmss(s) + ' min na km'],
      };
    }
    if (kind === 'speed') {
      if (Math.random() < 0.55) {
        const ms = pick([5, 10, 15, 20, 25, 30, 35, 40]), kmh = Math.round(ms * 3.6);
        return {
          q: kmh + ' km/h', cap: 'kolik metrů za sekundu?', unit: 'm/s', answer: ms,
          steps: ['1 m/s = 3,6 km/h (3 600 s v hodině, 1 000 m v km)', kmh + ' ÷ 3,6 = ' + fmt(kmh * 10) + ' ÷ 36 = ' + ms + ' m/s'],
        };
      }
      const ms = pick([5, 10, 15, 20, 25, 30, 40, 50]), kmh = Math.round(ms * 3.6);
      return {
        q: ms + ' m/s', cap: 'kolik km/h?', unit: 'km/h', answer: kmh,
        steps: ['× 3,6 = × 4 − 10 %: ' + ms + ' × 4 = ' + ms * 4 + ', minus ' + fmt(ms * 0.4) + ' = ' + kmh + ' km/h'],
      };
    }
    const S = pick(L <= 4 ? [10000, 50000, 100000] : [10000, 25000, 50000, 100000]);
    const cm = L <= 4 ? rnd(1, 12) : rnd(1, 30) / 2, perCm = S / 100, ans = Math.round(cm * perCm);
    return {
      q: fmt(cm) + ' cm na mapě 1 : ' + fmt(S), cap: 'kolik metrů ve skutečnosti?', unit: 'm', answer: ans,
      steps: ['1 : ' + fmt(S) + ' → 1 cm = ' + fmt(S) + ' cm = ' + fmt(perCm) + ' m (škrtni dvě nuly)',
        fmt(cm) + ' × ' + fmt(perCm) + ' = ' + fmt(ans) + ' m' + (ans >= 1000 ? ' = ' + fmt(ans / 1000) + ' km' : '')],
    };
  }

  // Byt a materiál: plocha stěn, podlaha s prořezem, barva, beton, cena za m².
  const HOME_L = [['walls', 'price'], ['walls', 'floor', 'price'], ['floor', 'paint', 'walls'], ['paint', 'volume', 'price', 'floor'], ['floor', 'paint', 'volume', 'price', 'walls'],
    ['floor', 'paint', 'volume', 'price', 'walls'], ['floor', 'paint', 'volume', 'price'], ['floor', 'paint', 'volume', 'price', 'walls'], ['floor', 'paint', 'volume', 'price'], ['floor', 'paint', 'volume', 'price']];
  function genHome(L) {
    const kind = pick(lv(L, HOME_L));
    const half = L >= 4;
    const side = () => (half ? rnd(5, 14) / 2 : rnd(2, 6));
    if (kind === 'walls') {
      const v = until(() => ({ a: side(), b: side(), h: pick(L <= 2 ? [2.5, 3] : [2.5, 2.6, 2.7, 3]) }), (o) => o.a !== o.b && isInt(2 * (o.a + o.b) * o.h));
      const per = 2 * (v.a + v.b), ans = Math.round(per * v.h);
      return {
        q: 'pokoj ' + fmt(v.a) + ' × ' + fmt(v.b) + ' m, výška ' + fmt(v.h) + ' m', cap: 'kolik m² mají stěny?', unit: 'm²', answer: ans,
        steps: ['Obvod: 2 × (' + fmt(v.a) + ' + ' + fmt(v.b) + ') = ' + fmt(per) + ' m', 'Stěny = obvod × výška: ' + fmt(per) + ' × ' + fmt(v.h) + ' = ' + ans + ' m²',
          'Okna a dveře se často neodečítají, zůstane rezerva'],
      };
    }
    if (kind === 'floor') {
      const v = until(() => ({ a: side() + 1, b: side() + 1, pack: pick([1.8, 2, 2.2, 2.4, 2.5]) }), (o) => o.a !== o.b);
      const ar = Math.round(v.a * v.b * 100) / 100, need = Math.round(ar * 1100) / 1000, ans = Math.ceil(need / v.pack - 1e-9);
      return {
        q: 'podlaha ' + fmt(v.a) + ' × ' + fmt(v.b) + ' m · balení ' + fmt(v.pack) + ' m²', cap: 'kolik balení (s 10 % na prořez)?', unit: 'bal.', answer: ans,
        steps: ['Plocha: ' + fmt(v.a) + ' × ' + fmt(v.b) + ' = ' + fmt(ar) + ' m²', '+ 10 %: ' + fmt(ar) + ' + ' + fmt(ar / 10) + ' = ' + fmt(need) + ' m²',
          fmt(need) + ' ÷ ' + fmt(v.pack) + ' = ' + fmt(need / v.pack, 2) + ' → zaokrouhli nahoru: ' + ans + ' balení'],
      };
    }
    if (kind === 'paint') {
      const v = until(() => ({ A: rnd(L <= 3 ? 2 : 4, 16) * 5, k: pick([1, 2, 2]), c: pick([5, 6, 7, 8, 10, 12]) }), (o) => isInt((o.A * o.k) / o.c));
      const tot = v.A * v.k, ans = Math.round(tot / v.c);
      return {
        q: v.A + ' m² · ' + (v.k === 1 ? '1 vrstva' : '2 vrstvy') + ' · 1 l na ' + v.c + ' m²', cap: 'kolik litrů barvy?', unit: 'l', answer: ans,
        steps: (v.k > 1 ? ['Natírá se ' + v.A + ' × 2 = ' + tot + ' m²'] : []).concat([tot + ' ÷ ' + v.c + ' = ' + ans + ' l']),
      };
    }
    if (kind === 'volume') {
      const v = until(() => ({ a: side() + 1, b: side() + 1, t: pick([10, 12, 15, 20, 25, 30]) }), (o) => isInt((o.a * o.b * o.t) / 100));
      const ar = v.a * v.b, ans = Math.round((ar * v.t) / 100);
      return {
        q: 'deska ' + fmt(v.a) + ' × ' + fmt(v.b) + ' m, tloušťka ' + v.t + ' cm', cap: 'kolik m³ betonu?', unit: 'm³', answer: ans,
        steps: ['Tloušťka v metrech: ' + v.t + ' cm = ' + fmt(v.t / 100) + ' m', 'Plocha: ' + fmt(v.a) + ' × ' + fmt(v.b) + ' = ' + fmt(ar) + ' m²', fmt(ar) + ' × ' + fmt(v.t / 100) + ' = ' + ans + ' m³'],
      };
    }
    const m = rnd(L <= 3 ? 3 : 25, L <= 3 ? 10 : 120) * (L <= 3 ? 10 : 1), ppm = rnd(L <= 3 ? 6 : 12, L <= 3 ? 15 : 30) * (L <= 3 ? 10000 : 5000), price = m * ppm;
    if (Math.random() < 0.5) {
      return {
        q: 'byt ' + m + ' m² za ' + kc(price), cap: 'kolik Kč stojí 1 m²?', unit: 'Kč', answer: ppm,
        steps: ['Cena za m² = cena ÷ plocha', fmt(price / 1000) + ' tisíc ÷ ' + m + ' = ' + fmt(ppm / 1000) + ' tisíc', '= ' + fmt(ppm) + ' Kč/m²'],
      };
    }
    return {
      q: m + ' m² po ' + fmt(ppm) + ' Kč/m²', cap: 'kolik stojí celý byt?', unit: 'Kč', answer: price,
      steps: ['Počítej v tisících: ' + m + ' × ' + fmt(ppm / 1000) + ' = ' + fmt(price / 1000) + ' tisíc', '= ' + fmt(price) + ' Kč'],
    };
  }

  // Účet: vracení, spropitné, dělení útraty, vyrovnání mezi kamarády.
  const BILL_L = [['change'], ['change', 'tip'], ['tip', 'split', 'change'], ['split', 'settle', 'tip'], ['settle', 'split', 'tip', 'change'],
    ['settle', 'split', 'tip', 'change'], ['settle3', 'split', 'tip'], ['settle3', 'split', 'tip', 'change'], ['settle3', 'split', 'tip'], ['settle3', 'split', 'settle']];
  function genBill(L) {
    const kind = pick(lv(L, BILL_L));
    if (kind === 'change') {
      const B = pick(L <= 2 ? [100, 200, 500] : [200, 500, 1000, 2000, 5000]);
      const c = until(() => rnd(Math.round(B * 0.15), B - 1), (x) => x % 10 !== 0 || L <= 1);
      const ans = B - c, hops = [];
      let cur = c;
      for (const s of [10, 100, 1000]) {
        const nx = Math.ceil(cur / s) * s;
        if (nx > cur && nx <= B) { hops.push([cur, nx]); cur = nx; }
      }
      if (cur < B) hops.push([cur, B]);
      return {
        q: 'útrata ' + kc(c) + ' · platíš ' + fmt(B), cap: 'kolik ti vrátí?', unit: 'Kč', answer: ans,
        steps: ['Dopočítej od útraty nahoru: ' + [c].concat(hops.map((h) => h[1])).map((x) => fmt(x)).join(' → '), 'Vrátí ' + hops.map(([x, y]) => fmt(y - x)).join(' + ') + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    if (kind === 'tip') {
      const t = L >= 5 && Math.random() < 0.5 ? 15 : 10;
      const b = t === 15 ? rnd(8, 120) * 20 : L <= 2 ? rnd(15, 99) * 10 : rnd(15, 250) * 10;
      const tip = (b * t) / 100, tot = b + tip;
      return {
        q: 'účet ' + kc(b) + ' + ' + t + ' %', cap: 'kolik zaplatíš i se spropitným?', unit: 'Kč', answer: tot,
        steps: ['10 % = posuň čárku: ' + fmt(b / 10) + ' Kč'].concat(t === 15 ? ['5 % je polovina z toho: ' + fmt(b / 20) + ', celkem 15 % = ' + fmt(tip) + ' Kč'] : [])
          .concat(['Celkem ' + fmt(b) + ' + ' + fmt(tip) + ' = ' + fmt(tot) + ' Kč']),
      };
    }
    if (kind === 'split') {
      const v = until(() => ({ b: rnd(L <= 3 ? 20 : 30, L <= 3 ? 150 : 400) * 10, n: rnd(2, L <= 3 ? 4 : 6) }), (o) => isInt((o.b * 1.1) / o.n));
      const T = Math.round(v.b * 1.1), per = T / v.n;
      return {
        q: 'účet ' + kc(v.b) + ' + 10 % · ' + v.n + ' ' + lidi(v.n), cap: 'kolik platí každý?', unit: 'Kč', answer: per,
        steps: ['Se spropitným: ' + fmt(v.b) + ' + ' + fmt(v.b / 10) + ' = ' + fmt(T) + ' Kč', fmt(T) + ' ÷ ' + v.n + ' = ' + fmt(per) + ' Kč na osobu'],
      };
    }
    if (kind === 'settle') {
      const v = until(() => ({ a: rnd(L <= 4 ? 10 : 30, L <= 4 ? 120 : 300) * 10, b: rnd(0, L <= 4 ? 60 : 150) * 10 }), (o) => o.a > o.b && (o.a - o.b) % 20 === 0);
      const half = (v.a + v.b) / 2, ans = (v.a - v.b) / 2;
      return {
        q: 'ty ' + kc(v.a) + ' · Ema ' + kc(v.b), cap: 'útrata napůl · kolik ti Ema pošle?', unit: 'Kč', answer: ans,
        steps: ['Celkem ' + fmt(v.a + v.b) + ' Kč, na každého ' + fmt(half) + ' Kč', 'Ema: ' + fmt(v.b) + ' z ' + fmt(half) + ' → doplatí ' + fmt(ans) + ' Kč',
          'Zkratka: polovina rozdílu, (' + fmt(v.a) + ' − ' + fmt(v.b) + ') ÷ 2 = ' + fmt(ans)],
      };
    }
    const v = until(() => ({ a: rnd(60, 300) * 10, b: rnd(0, 80) * 10, c: rnd(0, 80) * 10 }), (o) => {
      const s = (o.a + o.b + o.c) / 3;
      return isInt(s) && o.a > s && o.b < s && o.c < s && o.b !== o.c;
    });
    const s = (v.a + v.b + v.c) / 3, who = Math.random() < 0.5 ? ['Ema', v.b] : ['Jan', v.c], ans = s - who[1];
    return {
      q: 'ty ' + kc(v.a) + ' · Ema ' + kc(v.b) + ' · Jan ' + kc(v.c), cap: 'útrata na tři · kolik ti pošle ' + who[0] + '?', unit: 'Kč', answer: ans,
      steps: ['Celkem ' + fmt(v.a + v.b + v.c) + ' Kč, na každého ' + fmt(s) + ' Kč', who[0] + ': ' + fmt(who[1]) + ' z ' + fmt(s) + ' → doplatí ' + fmt(ans) + ' Kč'],
    };
  }

  // Mzda: hodinovka na měsíc a zpět, přesčasy, roční mzda, přidání.
  const WAGE_L = [['month', 'year'], ['month', 'hourly', 'year'], ['hourly', 'overtime', 'month'], ['overtime', 'raise', 'hourly', 'year'], ['overtime', 'raise', 'hourly', 'month'],
    ['overtime', 'raise', 'hourly', 'month', 'year'], ['overtime', 'raise', 'hourly', 'month'], ['overtime', 'raise', 'hourly', 'year'], ['overtime', 'raise', 'hourly', 'month'], ['overtime', 'raise', 'hourly']];
  function genWage(L) {
    const kind = pick(lv(L, WAGE_L));
    if (kind === 'month') {
      const h = L <= 2 ? pick([150, 200, 250, 300]) : rnd(16, 60) * 10, d = pick([20, 21, 22]), day = h * 8, ans = day * d;
      return {
        q: kc(h) + '/h · ' + d + ' dní po 8 h', cap: 'kolik je to za měsíc (hrubého)?', unit: 'Kč', answer: ans,
        steps: ['Za den: ' + fmt(h) + ' × 8 = ' + fmt(day) + ' Kč', 'Za měsíc: ' + fmt(day) + ' × ' + d + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    if (kind === 'hourly') {
      const v = until(() => ({ H: pick([160, 168, 176]), hr: rnd(L <= 3 ? 6 : 30, L <= 3 ? 20 : 100) * (L <= 3 ? 25 : 5) }), (o) => (o.H * o.hr) % (L <= 3 ? 1000 : 100) === 0);
      const M = v.H * v.hr;
      return {
        q: kc(M) + ' za ' + v.H + ' hodin', cap: 'kolik je to na hodinu?', unit: 'Kč', answer: v.hr,
        steps: [v.H + ' h = ' + v.H / 8 + ' dní po 8 h', 'Za den: ' + fmt(M) + ' ÷ ' + v.H / 8 + ' = ' + fmt(M / (v.H / 8)) + ' Kč', 'Za hodinu: ' + fmt(M / (v.H / 8)) + ' ÷ 8 = ' + fmt(v.hr) + ' Kč'],
      };
    }
    if (kind === 'overtime') {
      const hr = L <= 3 ? rnd(8, 20) * 20 : rnd(40, 150) * 4, n = rnd(2, L <= 3 ? 10 : 24), r = hr * 1.25, ans = n * r;
      return {
        q: n + ' h přesčasu · ' + kc(hr) + '/h', cap: 'kolik i s příplatkem 25 %?', unit: 'Kč', answer: ans,
        steps: ['+25 % = + čtvrtina: ' + fmt(hr) + ' + ' + fmt(hr / 4) + ' = ' + fmt(r) + ' Kč/h', n + ' × ' + fmt(r) + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    if (kind === 'raise') {
      const M = rnd(40, 160) * 500, k = pick([2, 3, 4, 5, 6, 7, 8, 10, 12, 15]), add = (M * k) / 100, ans = M + add;
      return {
        q: kc(M) + ' + ' + k + ' %', cap: 'jaká bude nová mzda?', unit: 'Kč', answer: ans,
        steps: ['1 % = ' + fmt(M / 100) + ' Kč', k + ' % = ' + k + ' × ' + fmt(M / 100) + ' = ' + fmt(add) + ' Kč', fmt(M) + ' + ' + fmt(add) + ' = ' + fmt(ans) + ' Kč'],
      };
    }
    const M = L <= 2 ? rnd(20, 60) * 1000 : rnd(40, 160) * 500;
    if (L >= 4 && Math.random() < 0.5) {
      const Y = M * 12;
      return {
        q: kc(Y) + ' ročně', cap: 'kolik je to měsíčně?', unit: 'Kč', answer: M,
        steps: ['÷ 12 = ÷ 2 ÷ 6 (nebo ÷ 3 ÷ 4)', fmt(Y) + ' ÷ 2 = ' + fmt(Y / 2) + ', ÷ 6 = ' + fmt(M) + ' Kč'],
      };
    }
    return {
      q: kc(M) + ' měsíčně', cap: 'kolik je to za rok?', unit: 'Kč', answer: M * 12,
      steps: ['× 12 = × 10 + × 2', fmt(M * 10) + ' + ' + fmt(M * 2) + ' = ' + fmt(M * 12) + ' Kč'],
    };
  }

  // Cena za kilo a litr: přepočet, porovnání balení, multipacky, akce.
  const UNIT_L = [['per'], ['per', 'pack'], ['per', 'compare', 'multi'], ['compare', 'pack', 'per', 'multi'], ['compare', 'pack', 'multi', 'per'],
    ['compare', 'bulk', 'pack', 'multi'], ['compare', 'bulk', 'pack', 'per'], ['compare', 'bulk', 'multi'], ['compare', 'bulk', 'pack'], ['compare', 'bulk']];
  const GRAMS = [100, 125, 200, 250, 400, 500, 750];
  function perKgSteps(g, price, k, unit) {
    const big = unit === 'l' ? 'litr' : 'kilo', small = unit === 'l' ? 'ml' : 'g';
    if (g === 1000) return [big + ' stojí ' + fmt(price) + ' Kč'];
    if (g === 750) return ['750 ' + small + ' jsou tři čtvrtiny: čtvrtka = ' + fmt(price) + ' ÷ 3 = ' + fmt(price / 3, 2), big + ': × 4 = ' + fmt(k, 1) + ' Kč'];
    if (g > 1000) return [fmt(g) + ' ' + small + ' = ' + fmt(g / 1000) + ' ' + (unit === 'l' ? 'l' : 'kg'), fmt(price) + ' ÷ ' + fmt(g / 1000) + ' = ' + fmt(k, 1) + ' Kč'];
    return [big + ' je ' + fmt(1000 / g) + ' × ' + g + ' ' + small, fmt(1000 / g) + ' × ' + fmt(price) + ' = ' + fmt(k, 1) + ' Kč'];
  }
  function genUnit(L) {
    const kind = pick(lv(L, UNIT_L));
    if (kind === 'per') {
      const liq = Math.random() < 0.35, u = liq ? 'l' : 'kg';
      const v = until(() => {
        const g = pick(liq ? [250, 500, 750, 2000] : L <= 2 ? [100, 200, 250, 500] : GRAMS), k = rnd(L <= 2 ? 5 : 3, 60) * (liq ? 5 : 10);
        return { g, k, price: (k * g) / 1000 };
      }, (o) => isInt(o.price) && (o.g !== 750 || isInt(o.price / 3)));
      return {
        q: fmt(v.g) + (liq ? ' ml' : ' g') + ' za ' + kc(v.price), cap: 'kolik Kč za ' + (liq ? 'litr' : 'kilo') + '?', unit: 'Kč/' + u, answer: v.k,
        steps: perKgSteps(v.g, v.price, v.k, u),
      };
    }
    if (kind === 'pack') {
      const v = until(() => {
        const [n, size] = pick([[6, 1.5], [6, 0.5], [4, 0.5], [2, 2], [12, 0.5], [4, 1.5], [8, 0.5], [3, 1]]), ppl = rnd(5, 30);
        return { n, size, ppl, price: n * size * ppl };
      }, (o) => isInt(o.price));
      const lit = v.n * v.size;
      return {
        q: v.n + ' × ' + fmt(v.size) + ' l za ' + kc(v.price), cap: 'kolik Kč za litr?', unit: 'Kč/l', answer: v.ppl,
        steps: ['Celkem ' + v.n + ' × ' + fmt(v.size) + ' = ' + fmt(lit) + ' l', fmt(v.price) + ' ÷ ' + fmt(lit) + ' = ' + v.ppl + ' Kč/l'],
      };
    }
    if (kind === 'multi') {
      const c = rnd(L <= 4 ? 5 : 12, 60) * (L <= 4 ? 5 : 2);
      if (Math.random() < 0.5) {
        const n = pick([3, 6, 9]), paid = (n / 3) * 2, ans = paid * c;
        return {
          q: 'akce 3 za 2 · kus ' + kc(c), cap: 'kolik zaplatíš za ' + n + (n === 3 ? ' kusy?' : ' kusů?'), unit: 'Kč', answer: ans,
          steps: [n + (n === 3 ? ' kusy = 1 trojice' : ' kusů = ' + n / 3 + ' trojice') + ', z každé platíš jen 2 kusy', 'Platíš ' + paid + ' × ' + fmt(c) + ' = ' + fmt(ans) + ' Kč (sleva 33 %)'],
        };
      }
      const cc = c % 2 ? c + 1 : c, ans = cc * 1.5;
      return {
        q: 'kus ' + kc(cc) + ' · druhý za polovic', cap: 'kolik zaplatíš za 2 kusy?', unit: 'Kč', answer: ans,
        steps: [fmt(cc) + ' + ' + fmt(cc / 2) + ' = ' + fmt(ans) + ' Kč', 'Na kus ' + fmt(ans / 2) + ' Kč, tedy sleva jen 25 %, ne 50 %'],
      };
    }
    if (kind === 'compare') {
      const v = until(() => {
        const g1 = pick(GRAMS.concat([1000])), g2 = pick(GRAMS.concat([1000])), k1 = rnd(8, 40) * 10;
        const p1 = (k1 * g1) / 1000, p2 = Math.round((k1 * (1 + (Math.random() < 0.5 ? -1 : 1) * rnd(5, 25) / 100) * g2) / 1000);
        return { g1, g2, p1, p2, k1, k2: (p2 / g2) * 1000 };
      }, (o) => o.g1 !== o.g2 && isInt(o.p1) && Math.abs(o.k1 - o.k2) / Math.min(o.k1, o.k2) >= 0.04 && (o.g1 !== 750 || isInt(o.p1 / 3)));
      const ans = v.k1 < v.k2 ? 1 : 2;
      const gs = (g) => (g === 1000 ? '1 kg' : g + ' g');
      return {
        q: gs(v.g1) + ' za ' + kc(v.p1) + ', nebo ' + gs(v.g2) + ' za ' + kc(v.p2), cap: 'co je levnější na kilo? 1 = první, 2 = druhé', answer: ans,
        steps: ['První: ' + perKgSteps(v.g1, v.p1, v.k1, 'kg').join(', '), 'Druhé: ' + perKgSteps(v.g2, v.p2, v.k2, 'kg').join(', '),
          'Levnější je ' + (ans === 1 ? 'první' : 'druhé') + ' (' + fmt(Math.min(v.k1, v.k2), 1) + ' Kč/kg) → odpověď ' + ans],
      };
    }
    const g = rnd(15, 95) * 10, price = rnd(19, 149) + pick([0, 0.9, 0.5]), ex = (price / g) * 1000;
    const priceTxt = price % 1 ? price.toFixed(2).replace('.', ',') : fmt(price);
    return {
      q: g + ' g za ' + priceTxt + ' Kč', cap: '≈ kolik Kč za kilo? (±4 %)', unit: 'Kč/kg', answer: ex, approx: true, tol: 0.04, dec: true,
      steps: ['Kč/kg = cena ÷ kila: ' + g + ' g = ' + fmt(g / 1000) + ' kg'].concat(price % 1 ? ['Zaokrouhli cenu: ' + priceTxt + ' ≈ ' + Math.round(price) + ' Kč'] : [],
        [Math.round(price) + ' ÷ ' + fmt(g / 1000) + ' ≈ ' + fmt(Math.round(price) / (g / 1000), 0) + ', přesně ' + fmt(ex, 1) + ' Kč/kg']),
    };
  }

  // ======================================================================= MOZKOVÉ HRY

  const chunk3 = (s) => s.match(/.{1,3}/g).join(' · ');
  const SPAN_L = [[4, 1000], [5, 950], [5, 850], [6, 900], [6, 800], [7, 850], [7, 750], [8, 800], [9, 750], [10, 700]];
  function genSpan(L) {
    const [n, ms] = lv(L, SPAN_L);
    const ds = [rnd(1, 9)];
    while (ds.length < n) { const x = rnd(0, 9); if (x !== ds[ds.length - 1]) ds.push(x); }
    const s = ds.join('');
    return {
      seq: true, tokens: ds.map(String), ms, q: ds.join(' '), cap: 'napiš číslice ve stejném pořadí', prompt: 'v pořadí', answer: Number(s),
      steps: ['Řada: ' + ds.join(' '), 'Ve skupinách po třech: ' + chunk3(s), 'Odpověď: ' + s],
    };
  }

  const RSPAN_L = [[3, 1000], [4, 1000], [4, 900], [5, 950], [5, 850], [6, 900], [6, 800], [7, 850], [7, 750], [8, 750]];
  function genSpanRev(L) {
    const [n, ms] = lv(L, RSPAN_L);
    const ds = [];
    while (ds.length < n) {
      const x = rnd(ds.length === n - 1 ? 1 : 0, 9);
      if (x !== ds[ds.length - 1]) ds.push(x);
    }
    const rev = ds.slice().reverse().join('');
    return {
      seq: true, tokens: ds.map(String), ms, q: ds.join(' '), cap: 'napiš je pozpátku', prompt: 'pozpátku', answer: Number(rev),
      steps: ['Řada: ' + ds.join(' '), 'Odzadu: ' + rev.split('').join(' '), 'Odpověď: ' + rev],
    };
  }

  const PASAT_MS = [3000, 2700, 2400, 2200, 2000, 1800, 1600, 1500, 1400, 1250];
  function genPasat(L) {
    const ms = lv(L, PASAT_MS);
    const ds = [];
    while (ds.length < 6) { const x = rnd(1, 9); if (x !== ds[ds.length - 1]) ds.push(x); }
    const sums = ds.slice(1).map((x, i) => ds[i] + x);
    return {
      seq: true, tokens: ds.map(String), ms, q: ds.join(' · '), cap: 'sečti každé číslo s tím předchozím', answer: sums[sums.length - 1],
      result: sums.join(', '),
      steps: ['Čísla: ' + ds.join(', ')].concat(ds.slice(1).map((x, i) => ds[i] + ' + ' + x + ' = ' + sums[i])),
    };
  }

  const DOTS_L = [[6, 15, 1500, 0.25], [8, 20, 1400, 0.25], [10, 30, 1300, 0.2], [15, 40, 1200, 0.2], [20, 50, 1100, 0.18],
    [25, 60, 1000, 0.15], [30, 80, 900, 0.15], [40, 100, 800, 0.12], [50, 120, 700, 0.12], [60, 150, 600, 0.1]];
  function genDots(L) {
    const [a, b, ms, tol] = lv(L, DOTS_L);
    const n = rnd(a, b);
    const W = 300, H = 160, r = n > 80 ? 3.2 : n > 40 ? 4 : 5, gap = 2 * r + 3;
    const pts = [];
    let guard = 0;
    while (pts.length < n && guard++ < 30000) {
      const x = r + Math.random() * (W - 2 * r), y = r + Math.random() * (H - 2 * r);
      if (pts.every(([px, py]) => (px - x) ** 2 + (py - y) ** 2 >= gap * gap)) pts.push([Math.round(x * 10) / 10, Math.round(y * 10) / 10]);
    }
    const cnt = pts.length;
    return {
      seq: true, tokens: [{ dots: pts, r }], ms, q: 'Kolik bylo teček?', cap: 'odhadni počet (±' + Math.round(tol * 100) + ' %)', flashCap: 'dívej se',
      prompt: 'kolik?', answer: cnt, approx: true, tol,
      steps: ['Teček bylo ' + cnt + '.', 'Tip: nepočítej po jedné. Odhadni jednu čtvrtinu plochy a vynásob čtyřmi.'],
    };
  }

  // ======================================================================= KATALOG

  const CATS = {
    base: { name: 'Základy', color: '#38e1e8' },
    pct: { name: 'Procenta a peníze', color: '#f472b6' },
    life: { name: 'Ze života', color: '#a3e635' },
    fast: { name: 'Rychlé triky', color: '#a78bfa' },
    feat: { name: 'Kousky mistrů', color: '#fb923c' },
    est: { name: 'Odhady a převody', color: '#fbbf24' },
    mem: { name: 'Mozkové hry', color: '#60a5fa' },
  };
  const CAT_ORDER = ['base', 'pct', 'life', 'fast', 'feat', 'est', 'mem'];

  const SKILLS = [
    {
      id: 'add', cat: 'base', core: true, t0: 2.5, gen: genAdd,
      title: 'Sčítání zleva', short: 'Sčítej od největších řádů, jako na počítadle.',
      how: [
        'Ve škole se sčítá zprava, v hlavě je ale rychlejší začít zleva: od stovek přes desítky k jednotkám.',
        'První číslo si nech celé, druhé rozděl na řády: 475 = 400 + 70 + 5.',
        'Přičítej postupně: 386 + 400 = 786, + 70 = 856, + 5 = 861.',
        'U malých čísel doplň do desítky: 8 + 5 = 8 + 2 + 3 = 13.',
      ],
      history: [
        'Na počítadle s kuličkami se počítá zleva doprava. Japonské počítadlo soroban se na školách používá dodnes a zkušení počtáři ho nakonec vůbec nepotřebují: kuličky si jen představují. Tomu se říká anzan, počítání v představách.',
        'Sčítání zleva má v hlavě velkou výhodu: nejdůležitější část výsledku (tisíce, stovky) znáš hned, i když tě někdo přeruší.',
      ],
    },
    {
      id: 'sub', cat: 'base', core: true, t0: 3, gen: genSub,
      title: 'Odčítání po částech', short: 'Odečti nejdřív stovky, pak desítky a jednotky.',
      how: [
        'Druhé číslo rozděl na řády a odečítej postupně zleva: 523 − 247 → 523 − 200 = 323, − 40 = 283, − 7 = 276.',
        'Nebo dopočítej: od 247 do 250 jsou 3, do 300 dalších 50, do 523 ještě 223 → 3 + 50 + 223 = 276.',
        'Čísla končící na 8 nebo 9 zaokrouhli (viz trik Kompenzace).',
      ],
      history: [
        'Dopočítávání je stará kupecká metoda: prodavač nevracel peníze odečítáním, ale přikládal mince od ceny nahoru, dokud nedošel k zaplacené částce.',
        'S římskými číslicemi se na papíře počítalo špatně, a tak se ve středověké Evropě počítalo na počtářské desce s kamínky. Latinsky se kamínek řekne calculus, odtud slovo kalkulace.',
      ],
    },
    {
      id: 'mul', cat: 'base', core: true, t0: 3, gen: genMul,
      title: 'Násobení rozkladem', short: 'Rozlož jedno číslo na řády a vynásob po částech.',
      how: [
        'Malou násobilku (do 10 × 10) je potřeba umět zpaměti. Je to základ všech dalších triků.',
        'Větší čísla rozlož: 47 × 6 = 40 × 6 + 7 × 6 = 240 + 42 = 282.',
        'U dvou dvojciferných rozlož to menší: 34 × 27 = 34 × 20 + 34 × 7 = 680 + 238 = 918.',
        'Mezivýsledky si říkej v duchu nahlas, pomáhá to pracovní paměti.',
      ],
      history: [
        'Nejstarší známá desítková násobilka je čínská: je zapsaná na bambusových destičkách z doby kolem roku 305 př. n. l., které dnes patří univerzitě Tsinghua v Pekingu.',
        'Obchodníci, výběrčí daní i stavitelé potřebovali násobit rychle a bez psaní, protože psací materiál byl dlouho drahý. Proto se násobilka odříkávala zpaměti.',
      ],
    },
    {
      id: 'div', cat: 'base', core: true, t0: 3.5, gen: genDiv,
      title: 'Dělení přes násobení', short: 'Hledej, kolikrát se dělitel vejde, po velkých kusech.',
      how: [
        'Dělení je násobení pozpátku: 294 ÷ 7 znamená, kolikrát se 7 vejde do 294.',
        'Ukousni velký kus: 7 × 40 = 280, zbývá 14.',
        'Zbytek: 14 ÷ 7 = 2. Výsledek je 40 + 2 = 42.',
        'Kontrola: vynásob zpátky, 42 × 7 = 294.',
      ],
      history: [
        'Dnešní písemné dělení se v Evropě rozšířilo až koncem 15. století. Předtím se používalo tzv. galejní dělení: škrtaný zápis, který tvarem připomínal loď s plachtami.',
        'Dělit se muselo hlavně zisky mezi společníky a při přepočtech měn a vah, protože skoro každé město mělo jiné míry.',
      ],
    },
    {
      id: 'sq', cat: 'base', t0: 4, gen: genSq,
      title: 'Druhé mocniny', short: '47² = (50 − 3)² = 2500 − 300 + 9.',
      how: [
        'Rozděl číslo na kulatou část a zbytek: 43 = 40 + 3.',
        'Použij (a + b)² = a² + 2·a·b + b²: 1600 + 240 + 9 = 1849.',
        'Když je číslo blízko vyšší desítky, počítej od ní: 47² = (50 − 3)² = 2500 − 300 + 9 = 2209.',
        'Čtverce do 25 se vyplatí znát zpaměti, zrychlí i další triky.',
      ],
      history: [
        'Číslo na druhou je plocha čtverce, proto „kvadrát“. Perský matematik al-Chorezmí kolem roku 820 řešil rovnice doslova doplňováním čtverců na obrázku. Z názvu jeho knihy (al-džabr) vzniklo slovo algebra a z jeho jména slovo algoritmus.',
        '(a + b)² si představ jako čtverec rozřezaný na velký čtverec a², malý čtverec b² a dva obdélníky a·b.',
      ],
    },
    {
      id: 'pct', cat: 'pct', core: true, t0: 4, gen: genPct,
      title: 'Procenta stavebnicí', short: '10 % je posun čárky, z toho poskládáš skoro všechno.',
      how: [
        '10 % = posuň desetinnou čárku o místo doleva: 10 % z 340 = 34.',
        '5 % je polovina z 10 %. 1 % je posun o dvě místa: 1 % z 340 = 3,4.',
        'Zbytek poskládej: 15 % = 10 % + 5 %, 30 % = 3 × 10 %, 35 % = 3 × 10 % + 5 %.',
        '50 % je polovina, 25 % čtvrtina, 75 % tři čtvrtiny.',
      ],
      history: [
        'Římský císař Augustus vybíral daň centesima rerum venalium, jednu setinu z ceny zboží prodaného v dražbách. Počítat „ze sta“ bylo pro obchodníky přirozené, protože sto se dobře dělí.',
        'Znak % vznikl ze zkratky italského per cento („ze sta“). Písaři v kupeckých knihách ji v 15. století zjednodušovali, až z ní zbyla dvě kolečka a čárka.',
      ],
    },
    {
      id: 'pctswap', cat: 'pct', t0: 4, gen: genSwap,
      title: 'Prohoď procenta', short: '8 % z 50 = 50 % z 8 = 4.',
      how: [
        'x % z y je totéž co y % z x. Oboje je x × y ÷ 100.',
        'Když je jedno z čísel „hezké“ procento, prohoď je: 8 % z 50 = 50 % z 8 = 4.',
        '16 % z 25 = 25 % z 16 = 4. 18 % z 50 = polovina z 18 = 9.',
      ],
      history: [
        'Žádné tajemství, jen to, že u násobení nezáleží na pořadí. Přesto ho skoro nikdo nepoužívá, protože procenta bereme jako něco jiného než násobení.',
        'Je to pěkná ukázka toho, že rychlé počítání není talent, ale znalost pár vlastností čísel.',
      ],
    },
    {
      id: 'pctchange', cat: 'pct', t0: 6, gen: genChange,
      title: 'Slevy, zdražení a DPH', short: '240 Kč − 25 % = 180 Kč. DPH 21 % = 20 % + 1 %.',
      how: [
        'Sleva 25 %: spočítej 25 % (60) a odečti → 180. Nebo rovnou: zaplatíš 75 % = 3/4 z 240 = 180.',
        'Zdražení o 20 %: 100 % + 20 % = 120 %, tedy × 1,2.',
        'DPH 21 %: cena + pětina ceny + setina ceny. 300 → 300 + 60 + 3 = 363.',
        'Pozor: +10 % a pak −10 % nevrátí původní cenu: 1000 → 1100 → 990.',
      ],
      history: [
        'Daň z přidané hodnoty poprvé zavedla Francie v roce 1954. V Česku platí od roku 1993 a základní sazba je 21 %.',
        'Obchodníci dobře vědí, že lidé špatně odhadují dvě změny po sobě. Sleva 20 % a k tomu dalších 20 % není 40 %, ale jen 36 %.',
      ],
    },
    {
      id: 'rule72', cat: 'pct', t0: 6, gen: genRule72,
      title: 'Pravidlo 72', short: 'Za kolik let se peníze zdvojnásobí? 72 ÷ úrok.',
      how: [
        'Při úroku r % ročně se vklad zdvojnásobí přibližně za 72 ÷ r let. Při 6 % za 12 let.',
        'Obráceně: chceš zdvojnásobit peníze za 9 let? Potřebuješ zhruba 72 ÷ 9 = 8 % ročně.',
        'Funguje i pro inflaci: při 4 % ztratí peníze polovinu hodnoty asi za 18 let.',
        'Zčtyřnásobení jsou dvě zdvojnásobení: 2 × 72 ÷ r.',
      ],
      history: [
        'Pravidlo je zapsané už v knize Summa de arithmetica (1494) italského mnicha Luky Pacioliho, toho, který popsal i podvojné účetnictví. Uvádí ho bez vysvětlení, jako známou kupeckou pomůcku.',
        'Přesně by vycházelo spíš 69,3 (100 × ln 2). Jenže 72 se dá dělit 2, 3, 4, 6, 8, 9 i 12, a pro běžné úroky kolem 8 % je dokonce přesnější.',
      ],
    },
    {
      id: 'pctchain', cat: 'pct', t0: 7, gen: genPctChain,
      title: 'Sleva na slevu', short: 'Sleva 20 % a pak 10 % je celkem 28 %, ne 30 %.',
      how: [
        'Každá další sleva se počítá z už snížené ceny. Procenta se proto nesčítají, ale násobí.',
        'Převeď je na to, co zaplatíš: sleva 20 % znamená, že platíš 80 %, sleva 10 % znamená 90 %. 80 % × 0,9 = 72 %, celková sleva je tedy 28 %.',
        'Zkratka: a + b − a × b ÷ 100. Pro 20 a 10: 30 − 2 = 28.',
        'U zdražení se součin přičítá: +10 % a pak +10 % je +21 %. A +50 % a pak −50 % není nula, ale −25 %.',
      ],
      history: [
        'Na tenhle omyl spoléhají letáky typu „sleva 50 % + dalších 20 % na pokladně“. Celkem to není 70 %, ale 60 %.',
        'Stejný princip stojí za úrokem z úroku i za inflací: dvě zdražení po 10 % zvednou ceny o 21 %. Kdo to umí spočítat z hlavy, v obchodě i v bance hned pozná, jestli nabídka opravdu stojí za to.',
      ],
    },
    {
      id: 'ratio', cat: 'pct', t0: 6, gen: genRatio,
      title: 'Dělení v poměru', short: '3 : 7 je 30 % a 70 %. 450 v poměru 3 : 7 je 135 a 315.',
      how: [
        'Sečti čísla poměru: 3 : 7 má 10 dílů.',
        'Jeden díl = celek ÷ počet dílů: 450 ÷ 10 = 45.',
        'Každý podíl je násobek dílu: 3 × 45 = 135 a 7 × 45 = 315.',
        'Na procenta: 100 % ÷ počet dílů. 3 : 7 → 30 % a 70 %, 1 : 4 → 20 % a 80 %.',
        'Opačně: když víš, že 3 díly poměru 3 : 5 jsou 120, je jeden díl 40 a celek (8 dílů) 320.',
      ],
      history: [
        'Dělení v poměru patří k nejstarším obchodním úlohám. Středověké početnice včetně Fibonacciho Liber Abaci (1202) jsou plné příkladů, jak rozdělit zisk mezi společníky podle toho, kolik kdo vložil.',
        'Dnes se hodí u receptů, míchání malty nebo barev (1 : 3), při dělení účtu i rozpočtu.',
      ],
    },
    {
      id: 'bill', cat: 'life', t0: 6, gen: genBill,
      title: 'Účet a dělení', short: 'Vracení, spropitné a kdo komu kolik pošle.',
      how: [
        'Vracení: dopočítávej od útraty nahoru jako pokladní. 347 → 350 → 400 → 1 000, vrátí se 3 + 50 + 600 = 653 Kč.',
        'Spropitné 10 % je posun čárky: účet 680 Kč → 68 Kč → celkem 748 Kč. 15 % = 10 % a k tomu jeho polovina.',
        'Dělení účtu: přidej spropitné a pak vyděl počtem lidí. 1 840 + 184 = 2 024, na čtyři 506 Kč.',
        'Vyrovnání: sečti, kolik kdo zaplatil, a vyděl počtem lidí. Kdo dal méně, doplácí rozdíl do svého dílu. Ve dvou stačí polovina rozdílu.',
      ],
      history: [
        'Zvyky se po světě liší. V Česku se nechává kolem 10 %, v USA 15–20 %, protože obsluha tam má velmi nízkou základní mzdu. V Japonsku se spropitné nedává, může působit spíš nezdvořile.',
        'Aplikace na dělení útraty dělají jen tohle: sečtou, vydělí a spočítají, kdo komu dluží. Kdo to zvládne z hlavy, má vyrovnáno dřív, než se aplikace načte.',
      ],
    },
    {
      id: 'unit', cat: 'life', t0: 7, gen: genUnit,
      title: 'Cena za kilo', short: '250 g za 45 Kč = 180 Kč/kg. Které balení je levnější?',
      how: [
        'Cena za kilo: zjisti, kolikrát se balení vejde do kila. 250 g × 4 = 1 kg, takže 4 × 45 = 180 Kč/kg.',
        'Užitečné násobky: 100 g × 10, 125 g × 8, 200 g × 5, 400 g × 2,5, 500 g × 2. 750 g jsou tři čtvrtiny: vyděl třemi a vynásob čtyřmi.',
        'Dvě balení porovnáš, až když je přepočteš na stejné množství, na kilo nebo třeba na 100 g.',
        'Akce 3 za 2 je sleva 33 %, ale jen pokud spotřebuješ všechny tři kusy. Druhý kus za polovic je sleva jen 25 %.',
        'U lichých čísel zaokrouhli: 370 g za 64,90 Kč ≈ 65 ÷ 0,37 ≈ 176 Kč/kg.',
      ],
      history: [
        'Evropská směrnice 98/6/ES ukládá obchodům uvádět u zboží i jednotkovou cenu, tedy cenu za kilogram nebo litr. Na cenovce bývá malým písmem v rohu, a právě ta prozradí, co je výhodnější.',
        'Výrobci někdy místo zdražení zmenší balení: ve stejném obalu je místo 100 g jen 90 g za stejnou cenu. Tomu se říká shrinkflace a bez ceny za kilo ji skoro nepoznáš.',
      ],
    },
    {
      id: 'wage', cat: 'life', t0: 7, gen: genWage,
      title: 'Mzda a hodinovka', short: '250 Kč/h × 8 h × 21 dní = 42 000 Kč měsíčně.',
      how: [
        'Měsíční mzda z hodinovky: sazba × 8 hodin × počet pracovních dní. 250 × 8 = 2 000 za den, × 21 = 42 000 Kč.',
        'Hodinovka z měsíční: vyděl počtem hodin. 168 h je 21 dní po 8 h: 42 000 ÷ 21 = 2 000, ÷ 8 = 250 Kč/h. Průměrný měsíc má kolem 174 pracovních hodin.',
        'Přesčas s příplatkem 25 %: k sazbě přičti čtvrtinu. 240 Kč/h → 300 Kč/h.',
        'Roční mzda je × 12 = × 10 + × 2. Zpátky ÷ 12 = ÷ 2 a pak ÷ 6.',
        'Přidání v procentech: 1 % z 38 000 je 380 Kč, takže 5 % je 1 900 Kč.',
      ],
      history: [
        'Osmihodinový pracovní den prosazovalo dělnické hnutí v 19. století heslem „8 hodin práce, 8 hodin odpočinku, 8 hodin pro sebe“. V Československu ho zákon zavedl už v prosinci 1918.',
        'Za práci přesčas patří zaměstnanci podle českého zákoníku práce příplatek nejméně 25 % průměrného výdělku, pokud se se zaměstnavatelem nedohodne na náhradním volnu.',
      ],
    },
    {
      id: 'travel', cat: 'life', t0: 6, gen: genTravel,
      title: 'Cesta a čas', short: '120 km při 80 km/h = 90 minut. Mapa 1 : 50 000: 1 cm = 500 m.',
      how: [
        'Čas = vzdálenost ÷ rychlost. 60 km/h je kilometr za minutu, 90 km/h jeden a půl, 120 km/h dva.',
        'Obecně: minuty = km × 60 ÷ rychlost. 120 × 60 = 7 200, ÷ 80 = 90 min.',
        'Průměrná rychlost: 45 km za 30 minut → hodina je 2 × 30 min → 90 km/h.',
        'km/h na m/s: vyděl 3,6 (72 km/h = 20 m/s). Zpátky × 3,6, tedy × 4 a odečti desetinu.',
        'Tempo běhu: km/h = 60 ÷ minuty na kilometr. 5:00 min/km = 12 km/h, 4:00 = 15 km/h.',
        'Měřítko mapy: škrtni dvě nuly a máš metry na centimetr. 1 : 50 000 → 1 cm = 500 m, 1 : 25 000 → 250 m.',
      ],
      history: [
        'Turistické mapy Klubu českých turistů mají měřítko 1 : 50 000, takže 2 cm na mapě je kilometr v terénu. KČT vyznačil první turistickou trasu v roce 1889 a dnes se stará o desítky tisíc kilometrů značených cest.',
        'Námořníci měřili rychlost logem: prkénkem na laně s uzly v pravidelných vzdálenostech. Kolik uzlů za odměřený čas odběhlo, tolika „uzly“ loď plula. Uzel je dodnes jedna námořní míle za hodinu, 1,852 km/h.',
      ],
    },
    {
      id: 'slope', cat: 'life', t0: 6, gen: genSlope,
      title: 'Sklon a spád', short: 'Stoupání 8 % na 2,5 km = 200 m. Spád 2 % = 2 cm na metr.',
      how: [
        'Sklon v procentech říká, kolik metrů stoupneš na 100 m. Značka 8 % = 8 m na každých 100 m.',
        'Výška = délka × procenta ÷ 100. Na 2,5 km je 25 stovek, 25 × 8 = 200 m.',
        'Sklon = výška ÷ počet stovek metrů. 36 m na 450 m: 36 ÷ 4,5 = 8 %.',
        'Spád odpadu nebo dlažby: 2 % jsou 2 cm na metr. Odpad dlouhý 4 m klesne o 8 cm.',
        'Poměr 1 : n převedeš jako 100 ÷ n. 1 : 20 = 5 %, 1 : 12 ≈ 8,3 %. Rampa 1 : 12 potřebuje na každý centimetr výšky 12 cm délky.',
        'Stupně: u mírných sklonů procenta × 0,57 (8 % ≈ 4,6°), naopak stupně × 1,75. Pozor, 45° je 100 %, ne 50 %.',
      ],
      history: [
        'Římské akvadukty vedly vodu jen samospádem. Akvadukt do Nîmes s mostem Pont du Gard klesá na zhruba 50 km jen asi o 12 metrů, v průměru kolem 25 cm na kilometr. Stavitelé to vyměřovali dlouhou vodováhou chorobates, kterou popsal Vitruvius.',
        'Na dopravních značkách se sklon v Česku i jinde v Evropě uvádí v procentech, protože řidiče zajímá, kolik výšky nabere na vzdálenosti. Bezbariérové rampy mají mít sklon nejvýš 1 : 12, tedy 8,33 %, delší ještě mírnější.',
      ],
    },
    {
      id: 'fuel', cat: 'life', t0: 7, gen: genFuel,
      title: 'Auto a palivo', short: '450 km při 6 l/100 km = 27 l. Nádrž 45 l vystačí na 750 km.',
      how: [
        'Litry na cestu = počet stovek km × spotřeba. 450 km = 4,5 stovky, × 6 l = 27 l.',
        'Dojezd = nádrž ÷ spotřeba, krát 100 km. 45 ÷ 6 = 7,5 → 750 km.',
        'Spotřeba z tankování: litry ÷ počet stovek km. 38 l po 520 km: 38 ÷ 5,2 ≈ 7,3 l/100 km.',
        'Cena za kilometr: spotřeba × cena litru ÷ 100. 6 l × 38 Kč = 228 Kč na 100 km, tedy 2,28 Kč/km.',
        'U elektroauta totéž s kWh: 16 kWh/100 km × 300 km = 48 kWh.',
      ],
      history: [
        'V Evropě se spotřeba udává v litrech na 100 km, v USA naopak v mílích na galon (mpg). Čím vyšší mpg, tím úspornější auto. Převod: 235 ÷ mpg ≈ l/100 km.',
        'Náhrady za služební cestu vlastním autem se v Česku počítají ze spotřeby v technickém průkazu a z ceny paliva, kterou každý rok vyhlašuje ministerstvo práce. Přesně tenhle výpočet dělají účetní pořád dokola.',
      ],
    },
    {
      id: 'home', cat: 'life', t0: 8, gen: genHome,
      title: 'Byt a materiál', short: 'Stěny = obvod × výška. Podlaha +10 % na prořez.',
      how: [
        'Plocha stěn = obvod × výška. Pokoj 4 × 3 m, výška 2,5 m: obvod 14 m × 2,5 = 35 m².',
        'Podlaha: plocha + 10 % na prořez, vyděl plochou balení a zaokrouhli nahoru. 20 m² → 22 m², po 2,2 m² = 10 balení.',
        'Barva: plocha × počet vrstev ÷ vydatnost. 35 m², 2 vrstvy, 1 l na 7 m² → 70 ÷ 7 = 10 l.',
        'Beton: délka × šířka × tloušťka v metrech. 4 × 5 m a 15 cm = 20 × 0,15 = 3 m³.',
        'Cena za m² = cena ÷ plocha. Počítej v tisících: 5 400 tisíc ÷ 60 = 90 tisíc Kč/m².',
      ],
      history: [
        'Slovo geometrie znamená „měření země“. Podle Hérodota vznikla v Egyptě: Nil každý rok zaplavil pole a smyl hranice, a úředníci pak museli plochy znovu vyměřit, aby se správně spočítala daň.',
        'Řemeslníci počítají s prořezem: u plovoucí podlahy kolem 5–10 %, u dlažby kladené úhlopříčně i 15 %. Kdo nakoupí přesně na metr, často pak shání stejnou šarži znovu.',
      ],
    },
    {
      id: 'loan', cat: 'life', t0: 7, gen: genLoan,
      title: 'Půjčky a splátky', short: '12 × 1 950 Kč za půjčku 20 000 = přeplatek 3 400 Kč (17 %).',
      how: [
        'Přeplatek = počet splátek × splátka − půjčka. 12 × 1 950 = 23 400, minus 20 000 = 3 400 Kč.',
        'V procentech: přeplatek ÷ setina půjčky. 3 400 ÷ 200 = 17 %. Pozor, to není roční úrok: dluh během roku klesá, takže skutečná roční sazba je skoro dvojnásobná (asi 30 %).',
        'Úrok z kreditky za měsíc = dluh × měsíční sazba. 2 % z 15 000 = 300 Kč.',
        'Měsíční sazba na roční: × 12 a přidej úrok z úroku, zhruba 2/3 × m². 2 % měsíčně ≈ 24 + 2,7 ≈ 26,7 % ročně (přesně 26,8 %).',
        'Rychlá půjčka 5 000 Kč, za měsíc vrátíš 5 500 Kč: to je 10 % měsíčně a s úrokem z úroku přes 200 % ročně.',
      ],
      history: [
        'Chammurapiho zákoník z Babylonu (asi 1750 př. n. l.) stanovil nejvyšší úrok: 20 % ročně u půjček stříbra a 33⅓ % u obilí. Věřitel, který si řekl o víc, měl přijít o to, co půjčil.',
        'Aby šly nabídky porovnat, musí věřitelé v EU uvádět RPSN, roční procentní sazbu nákladů. Zahrnuje úroky i všechny poplatky. Nabídka „0 %“ s poplatkem za vyřízení má RPSN vyšší než nula.',
      ],
    },
    {
      id: 'mortgage', cat: 'life', t0: 9, gen: genMortgage,
      title: 'Hypotéka', short: '1 milion na 30 let při 5 % ≈ 5 400 Kč měsíčně.',
      how: [
        'Úrok za měsíc = dluh × roční sazba ÷ 12. 3 miliony při 4,8 %: 144 000 ÷ 12 = 12 000 Kč.',
        'Na začátku jde velká část splátky na úrok. Dluh snižuje jen zbytek: splátka − úrok.',
        'Odhad splátky: 1 milion na 30 let při 5 % ≈ 5 400 Kč. Každé procento úroku ± 600 Kč, na 25 let přidej 500 Kč, na 20 let 1 200 Kč. Pak vynásob počtem milionů. Přesnost je zhruba 3 %.',
        'Celkem zaplatíš splátka × 12 × roky. Přeplatek = celkem − půjčka. Při 5 % na 30 let vrátíš bance skoro dvojnásobek.',
        'Rozdíl jednoho procenta v úroku dělá na 30 let asi 600 Kč měsíčně na každý milion, za celou dobu přes 200 000 Kč.',
      ],
      history: [
        'Ve starých Athénách stál na zastaveném pozemku kámen horos s nápisem, komu a za kolik je pozemek zastaven. Řecké hypothéké znamená zástava, doslova něco „položené pod“ dluh.',
        'Anglické mortgage pochází ze starofrancouzského „mrtvá zástava“. Smlouva „zemře“ dvěma způsoby: buď dluh splatíš, nebo ho nesplatíš a o zástavu přijdeš.',
      ],
    },
    {
      id: 'x5', cat: 'fast', t0: 3, gen: genX5,
      title: 'Násobení pěti', short: '× 5 = × 10 a půlka.',
      how: [
        'Pětka je polovina desítky. Vynásob deseti (připiš nulu) a vyděl dvěma: 47 × 5 → 470 ÷ 2 = 235.',
        'U sudého čísla napřed půl: 48 ÷ 2 = 24 → připiš nulu → 240.',
        'Dělení pěti obráceně: × 2 a ÷ 10. 340 ÷ 5 → 680 → 68.',
        'Stejně funguje 50 (× 100 a půlka) a 500.',
      ],
      history: [
        'Desítkovou soustavu máme nejspíš proto, že máme deset prstů. Násobení desítkou je v ní zadarmo, stačí připsat nulu, a proto se vyplatí převádět jiná čísla na desítky.',
        'Do Evropy přinesl indicko-arabské číslice s nulou hlavně Leonardo Pisánský, zvaný Fibonacci, v knize Liber Abaci (1202). S římskými číslicemi by takové triky nešly.',
      ],
    },
    {
      id: 'x9', cat: 'fast', t0: 3.5, gen: genX9,
      title: 'Násobení devíti a 99', short: '× 9 = × 10 a jednou míň.',
      how: [
        'Devítka je o jedna menší než deset: 47 × 9 = 470 − 47 = 423.',
        'Stejně 99: 36 × 99 = 3600 − 36 = 3564.',
        'A 19, 29, 49…: 23 × 19 = 23 × 20 − 23 = 437.',
        'Kontrola: ciferný součet násobku devíti je vždy 9 (4 + 2 + 3 = 9).',
      ],
      history: [
        'Na devítkovou násobilku je známý trik na prstech: natáhni deset prstů a pro 9 × 4 ohni čtvrtý zleva. Vlevo zůstanou 3 prsty, vpravo 6, takže 36.',
        'Počítání na prstech má dlouhou tradici. Už v 8. století ho podrobně popsal anglický mnich Beda Ctihodný, protože se jím počítalo datum Velikonoc.',
      ],
    },
    {
      id: 'x11', cat: 'fast', t0: 3, gen: genX11,
      title: 'Násobení jedenácti', short: '43 × 11 = 4 | 4+3 | 3 = 473.',
      how: [
        'Dvojciferné číslo × 11: krajní číslice nech na krajích a doprostřed napiš jejich součet. 43 × 11 → 4 | 7 | 3 = 473.',
        'Když součet přeleze 9, napiš doprostřed jednotky a desítku přičti k první číslici: 87 × 11 → 8 | 15 | 7 → 957.',
        'Delší čísla: opiš poslední číslici, pak zprava sčítej vždy dvě sousední, nakonec opiš první. 324 × 11 = 3 | 3+2 | 2+4 | 4 = 3564.',
        '× 22 je × 11 a pak × 2.',
      ],
      history: [
        'Pravidlo „sečti souseda“ pochází ze systému rychlého počítání inženýra Jakowa Trachtenberga (1888–1953). Za druhé světové války byl vězněm nacistických koncentračních táborů. Aby nepřišel o rozum, vymýšlel v hlavě postupy, jak počítat bez tabulek a bez papíru.',
        'Po válce založil v Curychu matematický institut a jeho systém vyšel knižně v roce 1960. Funguje proto, že 11 = 10 + 1: číslo se sečte se sebou samým posunutým o jedno místo.',
      ],
    },
    {
      id: 'x25', cat: 'fast', t0: 3.5, gen: genX25,
      title: 'Násobení 25 a 125', short: '× 25 = × 100 a čtvrtina.',
      how: [
        '25 je čtvrtina ze sta. Vynásob stem a vyděl čtyřmi: 36 × 25 = 3600 ÷ 4 = 900.',
        'Čtyřmi dělíš jako dvakrát půlku: 3600 → 1800 → 900.',
        'Dělení 25 obráceně: × 4 a ÷ 100. 1300 ÷ 25 = 5200 ÷ 100 = 52.',
        'Podobně 125 = 1000 ÷ 8 a 250 = 1000 ÷ 4.',
      ],
      history: [
        'Čtvrtiny jsou v obchodě všude: čtvrtka másla, čtvrt kila, americký čtvrťák za 25 centů. Pokladní, který znal tenhle trik, spočítal 36 čtvrťáků okamžitě: 9 dolarů.',
        'Před kalkulačkami se takovým zkratkám cíleně učili účetní a pokladní. Vyplácely se každý den.',
      ],
    },
    {
      id: 'split', cat: 'fast', t0: 4.5, gen: genSplit,
      title: 'Zaokrouhli a oprav', short: '7 × 48 = 7 × 50 − 7 × 2 = 336.',
      how: [
        'Číslo blízko kulatému zaokrouhli: 48 = 50 − 2.',
        'Vynásob kulaté číslo: 7 × 50 = 350.',
        'Oprav o rozdíl: 7 × 2 = 14 → 350 − 14 = 336.',
        'Funguje i nahoru: 6 × 203 = 6 × 200 + 6 × 3 = 1218.',
      ],
      history: [
        'Matematici tomu říkají distributivní zákon: a × (b − c) = a × b − a × c. Už Eukleidés ve Základech (kolem roku 300 př. n. l.) ho dokazoval geometricky: obdélník se dá rozřezat na menší obdélníky.',
        'Trhovci ho používali odjakživa: 7 věcí po 48 je skoro 7 po 50, jen bez sedmi dvojek.',
      ],
    },
    {
      id: 'double', cat: 'fast', t0: 4.5, gen: genDouble,
      title: 'Zdvojuj a půl', short: '16 × 35 = 8 × 70 = 560.',
      how: [
        'Když jedno číslo vydělíš dvěma a druhé vynásobíš dvěma, výsledek se nezmění.',
        'Využij to, aby z pětky vznikla nula: 16 × 35 → 8 × 70 = 560.',
        'Opakuj, dokud to nejde snadno: 24 × 125 → 12 × 250 → 6 × 500 = 3000.',
      ],
      history: [
        'Staří Egypťané násobili jen zdvojováním a sčítáním. Postup je v Rhindově papyru, který kolem roku 1550 př. n. l. opsal písař Ahmes. Třeba 13 × 24: zdvojuj 24, 48, 96, 192 a sečti řádky pro 1 + 4 + 8 = 13, tedy 24 + 96 + 192 = 312.',
        'V Evropě se podobné metodě říká ruské nebo rolnické násobení. Na stejném principu, posouvání ve dvojkové soustavě, násobí i počítače.',
      ],
    },
    {
      id: 'comp', cat: 'fast', t0: 4, gen: genComp,
      title: 'Kompenzace', short: '398 + 247 = 400 + 247 − 2 = 645.',
      how: [
        'Číslo kousek pod kulatým zaokrouhli: 398 ≈ 400.',
        'Počítej s kulatým: 400 + 247 = 647.',
        'Vrať rozdíl: přičetlo se o 2 víc, tak 2 uber → 645.',
        'U odčítání naopak: 523 − 198 = 523 − 200 + 2 = 325.',
      ],
      history: [
        'Ceny končící devítkou u nás proslavil Tomáš Baťa. Boty za 39 korun působily levněji než za 40, a tak se jim dodnes říká baťovské ceny.',
        'Kdo umí kompenzovat, sečte nákup 199 + 349 + 99 bleskově: 200 + 350 + 100 = 650, minus 3 → 647.',
      ],
    },
    {
      id: 'compl', cat: 'fast', t0: 3.5, gen: genCompl,
      title: 'Doplněk do 100 a 1000', short: '1000 − 367: všechny od 9, poslední od 10.',
      how: [
        'Od 1000 neodečítej, doplňuj: každou číslici odečti od 9, poslední od 10.',
        '1000 − 367 → 9−3 | 9−6 | 10−7 → 633.',
        'Pro jiné částky dopočítávej: 500 − 367 → do 370 jsou 3, do 400 dalších 30, do 500 ještě 100 → 133.',
        'Rychle tak spočítáš, kolik ti mají vrátit.',
      ],
      history: [
        'Tak počítali pokladní, než pokladny samy ukazovaly, kolik vrátit. Zákazník platí tisícovkou za 367 Kč: prodavač přidá 3 Kč (370), 30 Kč (400) a 600 Kč (1000) a vrací 633 Kč.',
        'Pravidlo „všechno od devíti, poslední od deseti“ se objevuje i v knize Védská matematika (1965). Doplňky do deseti jsou základem počítání na sorobanu.',
      ],
    },
    {
      id: 'sq5', cat: 'fast', t0: 3.5, gen: genSq5,
      title: 'Čtverec čísla s pětkou', short: '35² = 3 × 4 | 25 = 1225.',
      how: [
        'Číslo končí pětkou? Vezmi to, co je před pětkou, a vynásob to číslem o jedna větším. U 35: 3 × 4 = 12.',
        'Za to připiš 25: 35² = 1225.',
        'Funguje i pro delší čísla: 115² → 11 × 12 = 132 → 13 225.',
        'Bonus: stejné desítky a jednotky dávající dohromady 10. 43 × 47 → 4 × 5 = 20 a 3 × 7 = 21 → 2021.',
      ],
      history: [
        'Tenhle trik proslavila kniha Védská matematika (1965) indického duchovního Bháratího Krišny Tírthadžího. Pravidlo nazval „o jedna víc než předchozí“.',
        'Přes název ve starověkých Védách tyto postupy nejsou, autor je sestavil ve 20. století. Fungují ale spolehlivě: (10a + 5)² = 100 · a · (a + 1) + 25.',
      ],
    },
    {
      id: 'lock10', cat: 'fast', t0: 4, gen: genLock,
      title: 'Zámek 10', short: '63 × 67: 6 × 7 | 3 × 7 → 4 221.',
      how: [
        'Funguje, když mají čísla stejné desítky a jednotky dávají dohromady 10: 63 × 67, 41 × 49, 122 × 128.',
        'Desítky vynásob číslem o jedna větším: 6 × 7 = 42.',
        'Vynásob jednotky: 3 × 7 = 21. Vždy jako dvojčíslí, 1 × 9 = 09.',
        'Slep za sebe: 42 | 21 → 4 221.',
        'Zrcadlová varianta: desítky dají 10 a jednotky jsou stejné. 37 × 77: 3 × 7 + 7 = 28 a 7 × 7 = 49 → 2 849.',
      ],
      history: [
        'Je to zobecnění triku s pětkou na konci (85² = 7 225): i tam mají obě čísla stejné desítky a jednotky dávají 5 + 5 = 10. Kniha Védská matematika (1965) ho řadí mezi nejrychlejší postupy vůbec.',
        'Proč to funguje: (10t + u) × (10t + 10 − u) = 100 × t × (t + 1) + u × (10 − u). Desítky a jednotky se nepotkají, a tak stačí výsledky slepit za sebe.',
      ],
    },
    {
      id: 'near100', cat: 'fast', t0: 5, gen: genNear,
      title: 'Násobení kolem stovky', short: '97 × 96 → 93 | 12 = 9312.',
      how: [
        'Zjisti, kolik oběma číslům chybí do 100: 97 → 3, 96 → 4.',
        'Od jednoho čísla odečti chybějící kus druhého: 97 − 4 = 93 (nebo 96 − 3). To jsou stovky: 9300.',
        'Vynásob chybějící kusy: 3 × 4 = 12. Dohromady 9312.',
        'Nad stovkou se přičítá: 103 × 107 → 110 | 21 = 11 021. Funguje i kolem 1000 nebo 50.',
      ],
      history: [
        'Pochází ze stejné knihy Védská matematika (1965). Autor ho nazval „všechno od devíti a poslední od deseti“, protože tak se rychle zjistí, kolik chybí do stovky či tisícovky.',
        'Proč to funguje: (100 − a)(100 − b) = 100 · (100 − a − b) + a · b. Kousek algebry místo dlouhého násobení.',
      ],
    },
    {
      id: 'diffsq', cat: 'fast', t0: 5, gen: genDiffSq,
      title: 'Rozdíl čtverců', short: '43 × 37 = 40² − 3² = 1591.',
      how: [
        'Když jsou dvě čísla stejně daleko od kulatého čísla, najdi jejich střed: 43 a 37 → střed 40, vzdálenost 3.',
        'Výsledek = střed² − vzdálenost²: 1600 − 9 = 1591.',
        'Střed nemusí být desítka: 28 × 22 → 25² − 3² = 625 − 9 = 616.',
        'Platí (a + b)(a − b) = a² − b².',
      ],
      history: [
        'Babylonští písaři před téměř 4000 lety psali na hliněné tabulky seznamy čtverců. Podle historiků je mohli používat k násobení, protože součin dvou čísel jde vyjádřit jen pomocí čtverců.',
        'Stejnou myšlenku využívaly ještě v 19. století tištěné tabulky „čtvrtinových čtverců“: úředníci a inženýři s nimi násobili velká čísla jen sčítáním a odčítáním.',
      ],
    },
    {
      id: 'nines', cat: 'fast', t0: 5, gen: genNines,
      title: 'Zkouška devítkou', short: 'Ověř výsledek ciferným součtem.',
      how: [
        'Ciferný součet: sečti číslice, dokud nezůstane jedna. 347 → 3 + 4 + 7 = 14 → 1 + 4 = 5.',
        'Při sčítání a násobení se ciferné součty chovají jako čísla. Ciferný součet 347 × 28 = 5 × 1 = 5.',
        'Když ciferný součet tvého výsledku nesedí, máš chybu. Prohozené číslice ale zkouška neodhalí.',
        'Devítky a dvojice dávající 9 můžeš rovnou škrtnout.',
      ],
      history: [
        'Zkoušku devítkou znali indičtí matematici, od nich ji převzali arabští učenci a do Evropy ji přinesl Fibonacci v knize Liber Abaci (1202).',
        'Účetní ji používali po staletí: trvá pár vteřin a odhalí většinu překlepů. Podobné kontrolní číslice dodnes chrání čísla bankovních účtů a čárové kódy.',
      ],
    },
    {
      id: 'lastdig', cat: 'fast', t0: 3, gen: genLastDig,
      title: 'Poslední číslice', short: '23 × 47 končí na 1, protože 3 × 7 = 21.',
      how: [
        'Poslední číslice součinu závisí jen na posledních číslicích činitelů: 23 × 47 → 3 × 7 = 21 → končí na 1.',
        'U součtu stačí sečíst poslední číslice: 128 + 345 + 67 → 8 + 5 + 7 = 20 → končí na 0.',
        'Mocniny se opakují v cyklu: 7, 9, 3, 1, 7, 9… Pro 7²³: 23 ÷ 4 = 5, zbytek 3 → třetí v cyklu → končí na 3.',
        'V kvízu tak hned vyřadíš odpověď, která končí špatně. Spolu se zkouškou devítkou odhalíš většinu chyb.',
      ],
      history: [
        'Kontrola poslední číslice je nejrychlejší test výsledku. Učitelé s ní opravují písemky a soutěžní počtáři si s ní za zlomek sekundy ověřují, jestli se nespletli.',
        'Cykly posledních číslic mocnin jsou ukázkou modulární aritmetiky, kterou soustavně popsal Carl Friedrich Gauss v knize Disquisitiones Arithmeticae (1801). Na stejném principu dnes stojí šifrování na internetu.',
      ],
    },
    {
      id: 'teens', cat: 'fast', t0: 4, gen: genTeens,
      title: 'Násobení čísel 11–19', short: '13 × 17 = (13 + 7) × 10 + 3 × 7 = 221.',
      how: [
        'K prvnímu číslu přičti jednotky druhého: 13 + 7 = 20. Vynásob deseti: 200.',
        'Vynásob jednotky: 3 × 7 = 21.',
        'Sečti: 200 + 21 = 221.',
        'Funguje to pro každá dvě čísla se stejnými desítkami, jen místo deseti násobíš jejich základem: 23 × 27 = (23 + 7) × 20 + 3 × 7 = 621. A stejně nad stovkou: 104 × 108 = 112 × 100 + 4 × 8 = 11 232.',
      ],
      history: [
        'Rozepsat si čísla jako „základ + kousek“ je prastará obchodnická finta. Ve 20. století ji proslavila kniha Védská matematika (1965), která podobné zkratky sbírala.',
        'Proč to funguje: (10 + a) × (10 + b) = 10 × (10 + a + b) + a × b. Stačí roznásobit závorky. Kdo to jednou uvidí, už nikdy nemusí násobilku do 20 memorovat.',
      ],
    },
    {
      id: 'div5', cat: 'fast', t0: 3.5, gen: genDiv5,
      title: 'Dělení 5, 25 a 50', short: '÷ 5 = × 2 ÷ 10. Dělení se změní na zdvojení.',
      how: [
        'Dělit pěti je totéž jako násobit dvěma a dělit deseti: 365 ÷ 5 = 730 ÷ 10 = 73.',
        'Dělit 25: vynásob čtyřmi a vyděl stem. 1 300 ÷ 25 = 5 200 ÷ 100 = 52.',
        'Dělit 50: vynásob dvěma a vyděl stem. 850 ÷ 50 = 1 700 ÷ 100 = 17.',
        'Dělit 125: vynásob osmi a vyděl tisícem. 3 000 ÷ 125 = 24 000 ÷ 1 000 = 24.',
      ],
      history: [
        'Trik stojí na tom, že 5 je polovina desítky, 25 čtvrtina stovky a 125 osmina tisícovky. Dělit 10, 100 nebo 1 000 znamená jen posunout desetinnou čárku.',
        'Pokladní a číšníci to dělají instinktivně: čtyři položky po 25 Kč jsou stovka. Kdo vidí čísla jako díly 10, 100 a 1 000, dělí bez písemného postupu.',
      ],
    },
    {
      id: 'sq50', cat: 'fast', t0: 4.5, gen: genSq50,
      title: 'Čtverce kolem 50 a 100', short: '53² = 28 | 09 → 2 809. 106² = 112 | 36 → 11 236.',
      how: [
        'Kolem 50: k 25 přičti odchylku od 50 a vynásob stem. 53 = 50 + 3 → (25 + 3) × 100 = 2 800.',
        'Přičti druhou mocninu odchylky: 3² = 9. Výsledek 2 809. Pod padesátkou se odchylka odečítá: 47² = 22 × 100 + 9 = 2 209.',
        'Kolem 100: ke stovce přičti dvojnásobek odchylky a vynásob stem. 106² = 112 × 100 + 36 = 11 236; 97² = 94 × 100 + 9 = 9 409.',
        'Stejně u 500 (250 ± odchylka, krát 1 000) a 1 000: 503² = 253 009, 1 004² = 1 008 016.',
      ],
      history: [
        'Vychází z rozepsání (50 + n)² = 2 500 + 100 × n + n² a (100 + n)² = 10 000 + 200 × n + n². Tabulky čtverců používali k násobení už babylonští písaři.',
        'Proč zrovna 50 a 100: kulatá čísla se násobí příjemně, takže zbude jen malý čtverec odchylky. Stejný nápad stojí za trikem s čísly končícími na 5 i za násobením kolem stovky.',
      ],    },
    {
      id: 'cross', cat: 'feat', t0: 7, gen: genCross,
      title: 'Násobení do kříže', short: '23 × 41: 2·4 | 2·1 + 3·4 | 3·1 → 943.',
      how: [
        'Představ si čísla pod sebou: 23 a 41.',
        'Jednotky krát jednotky: 3 × 1 = 3. To je poslední číslice.',
        'Do kříže: 2 × 1 + 3 × 4 = 14. Napiš 4, jednička jde dál.',
        'Desítky krát desítky: 2 × 4 = 8, plus přenesená 1 je 9. Výsledek 943.',
        'Jinak řečeno: 8 × 100 + 14 × 10 + 3 = 943. U trojciferných čísel přibude jen další křížek.',
      ],
      history: [
        'Indická tradice zná tento postup jako „vertikálně a do kříže“. V Evropě ho popsal Fibonacci v Liber Abaci (1202) a Luca Pacioli ho roku 1494 uvedl mezi způsoby násobení pod jménem „per crocetta“, tedy do křížku.',
        'Výsledek vzniká zprava doleva v jediném řádku, bez sčítání mezivýsledků pod sebou. Proto ho dodnes používají soutěžní počtáři.',
      ],
    },
    {
      id: 'cube', cat: 'feat', t0: 5, gen: genCube,
      title: 'Třetí odmocnina', short: '∛79 507 = 43. Stačí poslední číslice a začátek.',
      how: [
        'Nauč se krychle 1 až 9: 1, 8, 27, 64, 125, 216, 343, 512, 729.',
        'Jednotky výsledku poznáš podle poslední číslice, protože každá krychle končí jinak. 0, 1, 4, 5, 6 a 9 zůstávají, 2 ↔ 8 a 3 ↔ 7 se prohodí.',
        'Desítky: škrtni poslední tři číslice a najdi největší krychli, která se do zbytku vejde. U 79 507 zbude 79; 4³ = 64 ≤ 79 < 125, desítky jsou tedy 4.',
        'Výsledek je 43. Funguje to pro krychli každého dvojciferného čísla, tedy až do 970 299.',
      ],
      history: [
        'Oblíbené číslo vystupujících počtářů: divák si na kalkulačce umocní číslo na třetí a „lidská kalkulačka“ řekne odmocninu dřív, než ji on stihne zkontrolovat.',
        'Indická počtářka Šakuntala Déví v roce 1977 vypočítala 23. odmocninu z dvousetjednociferného čísla za 50 sekund. Nizozemec Wim Klein pracoval jako „lidský počítač“ v CERNu. Základem podobných kousků je právě znalost posledních číslic a odhad začátku.',
      ],
    },
    {
      id: 'doomsday', cat: 'feat', t0: 12, gen: genDoom,
      title: 'Den v týdnu z data', short: 'Jaký den byl 17. 11. 1989? Pátek. Metoda Doomsday.',
      how: [
        'Každý rok má svůj „doomsday“: den v týdnu, na který padnou snadno zapamatovatelná data 4. 4., 6. 6., 8. 8., 10. 10., 12. 12., 9. 5., 5. 9., 11. 7., 7. 11., 14. 3. a poslední den února.',
        'V lednu je to 3. 1. (v přestupném roce 4. 1.). Pomůcka pro liché měsíce: „od devíti do pěti a od sedmi do jedenácti“, tedy 9. 5., 5. 9., 7. 11. a 11. 7.',
        'Od záchytného dne dopočítej rozdíl. Celé týdny vynech, rozhoduje zbytek po dělení sedmi.',
        'Doomsday roku: kotva století (1900: středa, 2000: úterý) + počet dvanáctek v letopočtu + zbytek + zbytek ÷ 4. Pro 1989: 89 = 7 × 12 + 5; 5 ÷ 4 = 1; 7 + 5 + 1 = 13 → středa + 13 = úterý.',
        'Odpovídáš číslem: 1 = pondělí … 7 = neděle. Na nižších úrovních počítáš jen v letošním roce.',
      ],
      history: [
        'Metodu vymyslel britský matematik John Horton Conway kolem roku 1973. Inspiroval ho postup, který v roce 1887 otiskl v časopise Nature Lewis Carroll, autor Alenky v říši divů.',
        'Conway ji trénoval tak, že mu počítač po každém přihlášení zadal několik náhodných dat. Odpověď mu prý trvala kolem dvou sekund. Kalendářní počty jsou dodnes jednou z disciplín mistrovství světa v počítání z hlavy.',
      ],
    },
    {
      id: 'estmul', cat: 'est', t0: 10, gen: genEstMul,
      title: 'Odhad násobení a dělení', short: '487 × 23 ≈ 500 × 23 − oprava ≈ 11 200.',
      how: [
        'Nejdřív řád: kolik bude mít výsledek číslic? 487 × 23 je kolem 500 × 20 = 10 000.',
        'Zpřesni: jedno číslo zaokrouhli na hezké (487 ≈ 500) a druhé nech: 500 × 23 = 11 500.',
        'Oprav chybu: přidalo se 13 × 23 ≈ 300 → ≈ 11 200. Přesně je to 11 201.',
        'Když jedno číslo zaokrouhlíš nahoru a druhé dolů, chyby se navzájem zmenší.',
      ],
      history: [
        'Inženýři až do 70. let počítali s logaritmickým pravítkem. To ukázalo jen platné číslice, kde je desetinná čárka, si musel každý odhadnout sám. Takhle se navrhovaly mosty, letadla i program Apollo.',
        'Fyzik Enrico Fermi při prvním testu atomové bomby v roce 1945 pouštěl papírky a podle toho, jak daleko je odnesla tlaková vlna, odhadl sílu výbuchu na zhruba 10 kilotun. Skutečnost byla asi dvojnásobná, na odhad z papírků výborný výsledek.',
      ],
    },
    {
      id: 'frac', cat: 'est', t0: 6, gen: genFrac,
      title: 'Zlomky jako desetinná čísla', short: '3/8 = 0,375. 1/7 ≈ 0,143.',
      how: [
        'Zapamatuj si základní kousky: 1/8 = 0,125, 1/3 ≈ 0,333, 1/6 ≈ 0,167, 1/7 ≈ 0,143, 1/9 ≈ 0,111, 1/12 ≈ 0,083.',
        'Pak jen násob: 3/8 = 3 × 0,125 = 0,375.',
        'Devítiny: n/9 = 0,nnn… (4/9 ≈ 0,444). Jedenáctiny: n/11 = 0,(9n)(9n)… (3/11 ≈ 0,2727).',
        'Sedminy jsou kouzelné: všechny se skládají z číslic 142857 v kruhu (2/7 ≈ 0,285714).',
      ],
      history: [
        'Egypťané psali zlomky jen jako součty zlomků s jedničkou nahoře. Rhindův papyrus obsahuje tabulku, jak takto zapsat 2/n. Například 2/5 = 1/3 + 1/15.',
        'Desetinná čísla zpopularizoval v Evropě až vlámský inženýr Simon Stevin brožurkou De Thiende (Desetina) z roku 1585. Slíbil v ní, že s nimi zvládne počítat každý obchodník.',
      ],
    },
    {
      id: 'cmpfrac', cat: 'est', t0: 5, gen: genCmpFrac,
      title: 'Porovnání zlomků', short: '999/1000 je víc než 99/100: rozhoduje, kolik chybí do jedné.',
      how: [
        'Rozdíl od jedné: 99/100 chybí do celku 1/100, 999/1000 jen 1/1000. Menší chybějící kousek znamená větší zlomek.',
        'Polovina jako kotva: 5/11 je méně než polovina, 7/13 víc. Hned víš, který je větší.',
        'Stejný čitatel: 3/7 > 3/8, protože sedminy jsou větší díly než osminy.',
        'Když nic z toho nepomůže, porovnej do kříže: 13/17 a 16/21 → 13 × 21 = 273 a 16 × 17 = 272, takže 13/17 je větší.',
        'Odpovídáš 1 (větší je první) nebo 2 (větší je druhý).',
      ],
      history: [
        'Egyptští písaři zapisovali zlomky jako součty kmenných zlomků (třeba 3/4 = 1/2 + 1/4), takže je museli porovnávat úvahou. Desetinná čísla se v Evropě prosadila až po Simonu Stevinovi (1585).',
        'V obchodě se ptáš pořád: je lepší sleva třetinu, nebo 30 %? Rychlý odhad bez kalkulačky ušetří čas i peníze.',
      ],
    },
    {
      id: 'sqrt', cat: 'est', t0: 9, gen: genSqrt,
      title: 'Odmocnina odhadem', short: '√50 ≈ 7 + 1/14 ≈ 7,07.',
      how: [
        'Najdi nejbližší čtverec: k 50 je to 49 = 7².',
        'Rozdíl vyděl dvojnásobkem odmocniny: (50 − 49) ÷ (2 × 7) = 1/14 ≈ 0,07.',
        'Přičti: √50 ≈ 7,07 (přesně 7,071).',
        'Když je číslo pod čtvercem, odečítej: √62 ≈ 8 − 2/16 = 7,875.',
      ],
      history: [
        'Babylonská hliněná tabulka YBC 7289 (asi 1800–1600 př. n. l.) ukazuje √2 s přesností na šest desetinných míst. Stejný postup později popsal Hérón Alexandrijský v 1. století n. l.',
        'Odmocniny potřebovali stavitelé a zeměměřiči: úhlopříčka čtverce o straně 1 je √2 a podle Pythagorovy věty se počítaly vzdálenosti i sklony střech.',
      ],
    },
    {
      id: 'pow2', cat: 'est', t0: 4, gen: genPow2,
      title: 'Mocniny dvojky', short: '2¹⁰ = 1024 ≈ tisíc.',
      how: [
        'Zapamatuj si řadu: 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024.',
        'Pak skládej: 2¹³ = 2¹⁰ × 2³ = 1024 × 8 = 8192.',
        'Pro velké mocniny počítej, že 2¹⁰ ≈ tisíc: 2²⁰ ≈ milion, 2³⁰ ≈ miliarda.',
        'Odchylka je asi 2,4 % na každých deset mocnin, protože 2¹⁰ = 1024.',
      ],
      history: [
        'Počítače pracují ve dvojkové soustavě, proto se v nich všechno točí kolem mocnin dvojky. Kilobajt měl tradičně 1024 bajtů, protože 1024 je mocnina dvojky nejbližší tisícovce. Norma z roku 1998 pro to zavedla jednotku kibibajt.',
        'Známá legenda vypráví o vynálezci šachů, který si řekl o zrnko rýže na první pole, dvě na druhé, čtyři na třetí… Na celou šachovnici by bylo 2⁶⁴ − 1 zrnek, víc, než lidstvo kdy vypěstovalo.',
      ],
    },
    {
      id: 'miles', cat: 'est', t0: 6, gen: genMiles,
      title: 'Míle a kilometry', short: 'Fibonacci: 5 mil ≈ 8 km, 8 mil ≈ 13 km.',
      how: [
        'Míle je 1,609 km. Na převod stačí × 1,6: 50 mil ≈ 80 km.',
        'Kouzlo: sousední Fibonacciho čísla (5, 8, 13, 21, 34, 55, 89) mají poměr skoro 1,6. Takže 13 mil ≈ 21 km.',
        'Jiná čísla poskládej: 18 mil = 13 + 5 → 21 + 8 = 29 km.',
        'Kilometry na míle obráceně: × 0,6, nebo krok doleva v řadě: 34 km ≈ 21 mil.',
      ],
      history: [
        'Míle pochází z latinského mille passus, tisíc dvojkroků římského legionáře. Dnešní mezinárodní míle (1609,344 m) platí od dohody z roku 1959.',
        'Poměr sousedních Fibonacciho čísel se blíží zlatému řezu 1,618, a ten je shodou okolností jen o půl procenta větší než 1,609. Proto trik funguje. Je to šťastná náhoda, ne záměr.',
      ],
    },
    {
      id: 'fahr', cat: 'est', t0: 6, gen: genFahr,
      title: 'Stupně Fahrenheita', short: '°C ≈ (°F − 30) ÷ 2.',
      how: [
        'Rychlý odhad: odečti 30 a vyděl dvěma. 80 °F ≈ 25 °C.',
        'Opačně: °F ≈ °C × 2 + 30. 20 °C ≈ 70 °F.',
        'Přesně: °C = (°F − 32) ÷ 1,8. Rychlý odhad sedí nejlépe kolem 10 °C (50 °F), dál od toho se rozchází.',
        'Záchytné body: 50 °F = 10 °C, 68 °F = 20 °C, 86 °F = 30 °C, 104 °F = 40 °C.',
      ],
      history: [
        'Daniel Gabriel Fahrenheit navrhl svou stupnici v roce 1724. Anders Celsius tu svou o 18 let později, a to původně obráceně: 0 pro var vody a 100 pro mráz. Dnešní pořadí se ustálilo až po jeho smrti.',
        'V USA se Fahrenheit používá dodnes, takže se převod hodí na cestách i u amerických receptů: 350 °F je v troubě zhruba 175 °C.',
      ],
    },
    {
      id: 'flash', cat: 'mem', t0: 0, gen: genFlash, seq: true, ico: '⚡', tag: 'Čísla probliknou, ty je sčítáš',
      title: 'Blesková řada', short: 'Čísla probliknou jedno po druhém. Sečti je.',
      how: [
        'Na displeji se postupně objeví několik čísel. Průběžně je sčítej a na konci napiš součet.',
        'Nesnaž se čísla pamatovat. Drž v hlavě jen průběžný součet.',
        'S každou úrovní přibude čísel a zrychlí se tempo.',
      ],
      history: [
        'Cvičení vychází z japonského tréninku na počítadle soroban. Pokročilí žáci počítají na představeném počítadle a v disciplíně flash anzan sčítají čísla, která se objevují rychleji, než je člověk stihne přečíst nahlas.',
        'Trénuje pracovní paměť, krátkodobý „pracovní stůl“ mozku, na kterém držíš mezivýsledky. Pro počítání z hlavy je klíčová.',
      ],
    },
    {
      id: 'chain', cat: 'mem', t0: 0, gen: genChain, seq: true, ico: '⛓', tag: 'Drž mezivýsledek v hlavě',
      title: 'Řetězec', short: '8 → + 5 → × 2 → − 6 → ÷ 4 = ?',
      how: [
        'Objeví se startovní číslo a pak postupně operace. Každou hned proveď a pamatuj si jen výsledek.',
        'Na konci napiš, jaké číslo ti vyšlo.',
        'S tvou úrovní se řetězce prodlužují, čísla rostou a tempo zrychluje.',
      ],
      history: [
        'Řetězové počítání je klasické cvičení ze škol i z novinových kvízů. Prověří, jestli udržíš mezivýsledek v paměti, zatímco počítáš další krok. Přesně to dělají „lidské kalkulačky“ při složitých výpočtech.',
        'Psycholog George Miller v roce 1956 ukázal, že krátkodobá paměť pojme jen asi 7 ± 2 položek. Proto se vyplatí držet v hlavě jen jeden mezivýsledek a ne celý příklad.',
      ],
    },
    {
      id: 'span', cat: 'mem', t0: 0, gen: genSpan, seq: true, ico: '🔢', tag: 'Zapamatuj si řadu číslic',
      title: 'Číselná paměť', short: 'Číslice probliknou. Napiš je ve stejném pořadí.',
      how: [
        'Číslice se objeví jedna po druhé. Až zmizí, napiš je ve stejném pořadí jako jedno číslo.',
        'Neopakuj si je po jedné. Spoj je do skupin po třech a vnímej je jako čísla: 4 8 1 9 0 2 → 481 · 902.',
        'S každou úrovní je řada delší. Běžný dospělý zvládne kolem sedmi číslic.',
      ],
      history: [
        'Opakování řady číslic je jeden z nejstarších psychologických testů. Popsal ho londýnský učitel Joseph Jacobs už v roce 1887 a dodnes patří do běžných testů paměti.',
        'V roce 1980 psychologové K. Anders Ericsson a William Chase trénovali studenta, jehož rozsah se za zhruba 230 hodin tréninku zvýšil ze 7 na 79 číslic. Byl to běžec, a tak si skupiny číslic ukládal jako časy závodů. Paměť se mu nezvětšila, naučil se ji lépe využívat.',
      ],
    },
    {
      id: 'spanrev', cat: 'mem', t0: 0, gen: genSpanRev, seq: true, ico: '🔄', tag: 'Napiš řadu pozpátku',
      title: 'Pozpátku', short: 'Číslice probliknou. Napiš je v opačném pořadí.',
      how: [
        'Číslice se objeví jedna po druhé. Napiš je odzadu: 3 8 5 → 583.',
        'Tady nestačí řadu jen zopakovat. Musíš ji v hlavě obrátit, a to je práce pro pracovní paměť.',
        'Pomáhá si řadu „vidět“ napsanou a číst ji zprava.',
      ],
      history: [
        'Zpětné opakování číslic je součástí Wechslerových testů inteligence, které se používají od roku 1939. Psychologové jím odlišují prosté zapamatování od schopnosti s informací v hlavě pracovat.',
        'Přesně tohle dělá počtář, když skládá výsledek zprava doleva, třeba při násobení do kříže.',
      ],
    },
    {
      id: 'pasat', cat: 'mem', t0: 0, gen: genPasat, seq: true, stream: true, ico: '🥁', tag: 'Sečti každé číslo s předchozím',
      title: 'PASAT', short: 'Sečti každé nové číslo s tím předchozím. V tempu.',
      how: [
        'Čísla přicházejí v pravidelném tempu. Ke každému novému číslu přičti to předchozí a napiš součet.',
        'Nepřičítej k poslednímu součtu! Řada 3, 7, 2 dává odpovědi 10 a 9, ne 10 a 12.',
        'Když nestihneš, nevadí. Pusť to a chyť se dalšího čísla, tempo nepočká.',
        'S úrovní se tempo zrychluje, od tří sekund na číslo až k jedné a čtvrt.',
      ],
      history: [
        'PASAT (Paced Auditory Serial Addition Test) vyvinula v 70. letech novozélandská neuropsycholožka Dorothy Gronwallová. Lékaři jím dodnes měří rychlost zpracování informací, třeba po otřesu mozku. V originále čísla slyšíš, tady je vidíš.',
        'Patří k nejnáročnějším testům vůbec: musíš si pamatovat poslední číslo, počítat a přitom potlačit chuť přičítat k součtu. Trénuje pozornost i pracovní paměť naráz.',
      ],
    },
    {
      id: 'dots', cat: 'mem', t0: 0, gen: genDots, seq: true, rounds: 8, ico: '🔵', tag: 'Odhadni počet bez počítání',
      title: 'Odhad teček', short: 'Na okamžik se objeví tečky. Odhadni, kolik jich bylo.',
      how: [
        'Tečky probliknou tak krátce, že je nestihneš spočítat. Odhadni počet a potvrď OK.',
        'Nepočítej po jedné. Rozděl si plochu na čtvrtiny, odhadni jednu a vynásob.',
        'S úrovní teček přibývá, ukážou se na kratší dobu a tolerance se zužuje.',
      ],
      history: [
        'Lidé i zvířata mají vrozený „smysl pro počet“. Psychologové mu říkají přibližný číselný systém a díky němu odhadneš množství bez počítání.',
        'V roce 2013 publikovali Joonkoo Park a Elizabeth Brannon studii, ve které dospělí trénovali přibližné sčítání a odčítání skupin teček. Po tréninku se zlepšili i v přesném počítání. Odhad teček je tedy rozcvička číselné intuice, na které stojí všechny odhadové triky.',
      ],
    },
  ];

  // Doporučené pořadí učení triků.
  const LEARN_ORDER = ['x5', 'x11', 'teens', 'x9', 'comp', 'compl', 'bill', 'split', 'pctswap', 'double', 'x25', 'div5', 'unit', 'sq5', 'sq50', 'sq', 'estmul',
    'travel', 'lock10', 'near100', 'pctchange', 'wage', 'pctchain', 'ratio', 'slope', 'fuel', 'cross', 'diffsq', 'frac', 'cmpfrac', 'home', 'nines', 'lastdig',
    'rule72', 'loan', 'mortgage', 'sqrt', 'cube', 'pow2', 'miles', 'doomsday', 'fahr'];

  // Praktické úlohy se smí zalomit jen u „·“: čísla drží u jednotek a znamének.
  const glue = (q) => q.replace(/(\S) (?=(\S+))/g, (m, a, b) =>
    (a === '·' || b[0] === '·' ? m : /[\d×:→+−%]/.test(a) || /^[\d×:→]|^Kč/.test(b) ? a + '\u00a0' : m));
  SKILLS.filter((s) => s.cat === 'life').forEach((s) => {
    const g = s.gen;
    s.gen = (L) => { const p = g(L); p.q = glue(p.q); if (p.cap) p.cap = glue(p.cap); return p; };
  });

  const BY_ID = {};
  SKILLS.forEach((s) => { BY_ID[s.id] = s; });

  window.NP = { SKILLS, BY_ID, CATS, CAT_ORDER, LEARN_ORDER, fmt, fmtAuto, rnd, pick };
})();
