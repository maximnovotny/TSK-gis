'use strict';
(function () {
  const $ = (id) => document.getElementById(id);
  const A = window.Android || makeMock();

  // ------------------------------------------------------------------ ikony
  const svg = (d) => '<svg viewBox="0 0 24 24" fill="currentColor"><path d="' + d + '"/></svg>';
  const IC = {
    mic: svg('M12 14a3 3 0 0 0 3-3V5a3 3 0 0 0-6 0v6a3 3 0 0 0 3 3zm5.3-3a5.3 5.3 0 0 1-10.6 0H5a7 7 0 0 0 6 6.9V21h2v-3.1a7 7 0 0 0 6-6.9z'),
    stop: svg('M8 6h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z'),
    pause: svg('M7 5h3.5v14H7zm6.5 0H17v14h-3.5z'),
    play: svg('M8 5.5v13a1 1 0 0 0 1.5.9l10.4-6.5a1 1 0 0 0 0-1.8L9.5 4.6A1 1 0 0 0 8 5.5z'),
    phone: svg('M6.6 10.8a15.1 15.1 0 0 0 6.6 6.6l2.2-2.2c.3-.3.7-.4 1-.2 1.1.4 2.3.6 3.6.6.6 0 1 .4 1 1V20c0 .6-.4 1-1 1A17 17 0 0 1 3 4c0-.6.4-1 1-1h3.5c.6 0 1 .4 1 1 0 1.3.2 2.5.6 3.6.1.3 0 .7-.2 1z'),
    file: svg('M14 2H6a2 2 0 0 0-2 2v16c0 1.1.9 2 2 2h12a2 2 0 0 0 2-2V8zm-1 7V3.5L18.5 9zM10 19a2 2 0 1 1 0-4c.4 0 .7.1 1 .3V11h4v2h-2v4a2 2 0 0 1-3 2z'),
    redo: svg('M12 5V2L8 6l4 4V7a5 5 0 1 1-5 5H5a7 7 0 1 0 7-7z'),
  };

  // ------------------------------------------------------------------ pomocné
  const parse = (s) => { try { return JSON.parse(s); } catch (e) { return null; } };
  const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const norm = (s) => String(s || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
  const setText = (el, s) => { if (el.textContent !== s) el.textContent = s; };
  const show = (el, on) => el.classList.toggle('hidden', !on);

  function dur(ms) {
    const s = Math.max(0, Math.floor((ms || 0) / 1000));
    const h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, x = s % 60;
    return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(x).padStart(2, '0');
  }

  function when(ts) {
    const d = new Date(ts), now = new Date();
    const hm = d.getHours() + ':' + String(d.getMinutes()).padStart(2, '0');
    const day = (x) => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
    const diff = Math.round((day(now) - day(d)) / 864e5);
    if (diff === 0) return 'dnes ' + hm;
    if (diff === 1) return 'včera ' + hm;
    const dm = d.getDate() + '. ' + (d.getMonth() + 1) + '.';
    return (d.getFullYear() === now.getFullYear() ? dm : dm + ' ' + d.getFullYear()) + ' ' + hm;
  }

  const KIND = { dict: 'Diktát', call: 'Hovor', import: 'Import' };

  let toastTimer = 0;
  function toast(msg) {
    let t = document.querySelector('.toast');
    if (!t) { t = document.createElement('div'); t.className = 'toast'; t.setAttribute('role', 'status'); document.body.appendChild(t); }
    t.textContent = msg;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.remove(), 2600);
  }

  // ------------------------------------------------------------------ dialogy
  let dialogClose = null;
  function dialog(html, setup) {
    return new Promise((resolve) => {
      const s = document.createElement('div');
      s.className = 'scrim';
      s.innerHTML = '<div class="dialog" role="dialog" aria-modal="true">' + html + '</div>';
      document.body.appendChild(s);
      const done = (v) => { s.remove(); dialogClose = null; resolve(v); };
      dialogClose = () => done(null);
      s.addEventListener('click', (e) => { if (e.target === s) done(null); });
      setup(s, done);
    });
  }

  function confirmBox(title, text, ok, danger) {
    return dialog('<h4>' + esc(title) + '</h4><p>' + esc(text) + '</p><div class="row-btns"><button class="btn soft" data-no>Zpět</button><button class="btn ' + (danger ? 'red' : '') + '" data-ok>' + esc(ok) + '</button></div>',
      (s, done) => {
        s.querySelector('[data-no]').onclick = () => done(false);
        s.querySelector('[data-ok]').onclick = () => done(true);
      });
  }

  function promptBox(title, value) {
    return dialog('<h4>' + esc(title) + '</h4><input type="text" maxlength="120" aria-label="' + esc(title) + '"><div class="row-btns"><button class="btn soft" data-no>Zpět</button><button class="btn" data-ok>Uložit</button></div>',
      (s, done) => {
        const inp = s.querySelector('input');
        inp.value = value;
        setTimeout(() => { inp.focus(); inp.select(); }, 50);
        inp.onkeydown = (e) => { if (e.key === 'Enter') done(inp.value); };
        s.querySelector('[data-no]').onclick = () => done(null);
        s.querySelector('[data-ok]').onclick = () => done(inp.value);
      });
  }

  // ------------------------------------------------------------------ stav
  let st = {}, items = [], rev = -1, view = 'home', detailId = null, query = '';
  let settings = parse(A.settings()) || {}, perms = parse(A.perms()) || {}, ci = parse(A.callImport()) || {};
  document.body.classList.toggle('lite', perms.a11yAvail === false);
  const BARS = 28;
  const hist = new Array(BARS).fill(0);
  const levelsEl = $('levels');
  levelsEl.innerHTML = '<i></i>'.repeat(BARS);
  const bars = Array.from(levelsEl.children);

  const find = (id) => items.find((x) => x.id === id);

  let pollTimer = 0;
  function poll() {
    clearTimeout(pollTimer);
    st = parse(A.state()) || {};
    if (st.rev !== rev) {
      rev = st.rev;
      items = parse(A.list()) || [];
      renderList();
      if (view === 'detail') renderDetail(false);
    }
    renderRec();
    renderBusy();
    if (view === 'detail') renderPlayer();
    const p = st.player || {};
    const fast = st.recording && !st.paused;
    const ms = fast ? 120 : (view === 'detail' && p.playing) ? 250 : (st.busyId || st.imports) ? 500 : document.hidden ? 3000 : 1000;
    pollTimer = setTimeout(poll, ms);
  }

  // ------------------------------------------------------------------ nahrávání
  function renderRec() {
    const on = !!st.recording, paused = on && st.paused, call = on ? st.mode === 'call' : !!st.inCall;
    const card = $('recCard');
    card.classList.toggle('on', on);
    card.classList.toggle('paused', paused);

    show($('callChip'), call);
    setText($('callChipText'), on ? 'Nahrává se hovor' : 'Probíhá hovor');

    setText($('recStatus'), on ? (paused ? 'Pozastaveno' : st.muted && perms.a11yAvail === false ? 'Čekám na mikrofon' : call ? 'Nahrávám hovor' : 'Nahrávám')
      : st.imports ? 'Převádím soubor…' : 'Připraveno');
    setText($('timer'), dur(on ? st.elapsed : 0));
    $('timer').style.opacity = on ? 1 : 0.35;

    hist.shift();
    hist.push(on && !paused ? Math.min(1, st.level || 0) : 0);
    for (let i = 0; i < BARS; i++) bars[i].style.height = (4 + Math.round(Math.pow(hist[i], 0.55) * 40)) + 'px';

    const btn = $('recBtn');
    const want = on ? 'stop' : 'mic';
    if (btn.dataset.icon !== want) {
      btn.dataset.icon = want;
      btn.innerHTML = IC[want];
      btn.setAttribute('aria-label', on ? 'Zastavit a uložit' : call ? 'Nahrát hovor' : 'Nahrávat');
    }
    const pb = $('pauseBtn');
    pb.classList.toggle('ghost', !on);
    const pw = paused ? 'play' : 'pause';
    if (pb.dataset.icon !== pw) {
      pb.dataset.icon = pw;
      pb.innerHTML = IC[pw];
      pb.setAttribute('aria-label', paused ? 'Pokračovat' : 'Pozastavit');
    }

    const auto = settings.autoTranscribe !== false;
    setText($('recHint'), on
      ? (call ? 'Zapni hlasitý odposlech, ať je slyšet i druhá strana.' : 'Zastavením se nahrávka uloží' + (auto ? ' a přepíše.' : '.'))
      : call ? 'Klepnutím nahraješ probíhající hovor.'
        : 'Klepni a mluv.' + (auto ? ' Po zastavení se nahrávka sama přepíše.' : ''));
    show($('mutedWarn'), on && !!st.muted);
    show($('recHint'), !(on && st.muted));
  }

  $('recBtn').onclick = () => {
    if (st.recording) { A.stop(); toast(settings.autoTranscribe !== false ? 'Uloženo, přepisuji…' : 'Uloženo'); }
    else A.start('auto');
    setTimeout(poll, 150);
  };
  $('pauseBtn').onclick = () => {
    if (!st.recording) return;
    if (st.paused) A.resume(); else A.pause();
    setTimeout(poll, 100);
  };
  $('mutedHelp').onclick = () => openSettings();

  function renderBusy() {
    const busy = st.busyId ? find(st.busyId) : null;
    const on = !!busy || st.imports > 0;
    show($('busy'), on);
    if (!on) return;
    const pct = Math.round((st.progress || 0) * 100);
    setText($('busyTitle'), busy ? 'Přepisuji: ' + busy.title + (pct > 0 ? ' · ' + pct + ' %' : '') : 'Převádím importovaný soubor…');
    $('busyProg').classList.toggle('ind', !busy || pct <= 0);
    $('busyProg').firstElementChild.style.width = busy && pct > 0 ? pct + '%' : '';
    show($('busyCancel'), !!busy);
  }
  $('busyCancel').onclick = () => { A.cancelTranscribe(); setTimeout(poll, 200); };

  // ------------------------------------------------------------------ seznam
  function badge(it) {
    switch (it.status) {
      case 'recording': return '<span class="badge rec">Nahrává se</span>';
      case 'queued': return '<span class="badge run">Čeká na přepis</span>';
      case 'running': return '<span class="badge run">Přepisuji…</span>';
      case 'converting': return '<span class="badge run">Převádím soubor</span>';
      case 'error': if (!it.text) return '<span class="badge err">Přepis se nezdařil</span>'; break;
    }
    if (it.text) return '<div class="prev">' + esc(it.text) + '</div>';
    return '<span class="badge">Bez přepisu</span>';
  }

  function renderList() {
    const q = norm(query.trim());
    const list = q ? items.filter((x) => norm(x.title + ' ' + x.text).includes(q)) : items;
    show($('search'), items.length >= 4 || !!query);
    setText($('listTitle'), 'Nahrávky' + (items.length ? ' · ' + items.length : ''));
    renderTips();
    if (!items.length) {
      $('items').innerHTML = '<div class="empty">' + IC.mic + 'Zatím žádné nahrávky.<br>Nahrávej tlačítkem nahoře, z widgetu na ploše, nebo importuj soubor.</div>';
      return;
    }
    if (!list.length) {
      $('items').innerHTML = '<div class="empty">Nic nenalezeno.</div>';
      return;
    }
    $('items').innerHTML = list.map((it) => {
      const k = it.kind === 'call' ? 'call' : it.kind === 'import' ? 'import' : 'dict';
      const icon = k === 'call' ? IC.phone : k === 'import' ? IC.file : IC.mic;
      return '<button class="item" data-id="' + esc(it.id) + '"><span class="kind ' + k + '">' + icon + '</span><span class="body">' +
        '<div class="title">' + esc(it.title) + '</div><div class="meta">' + esc(when(it.created)) + ' · ' + dur(it.durMs) + '</div>' + badge(it) + '</span></button>';
    }).join('');
  }

  $('items').onclick = (e) => {
    const b = e.target.closest('.item');
    if (b) openDetail(b.dataset.id);
  };
  $('search').oninput = (e) => { query = e.target.value; renderList(); };
  $('importBtn').onclick = () => A.importFile();
  $('tipClose').onclick = () => { localStorage.setItem('tipClosed', '1'); renderTips(); };
  $('tileTipClose').onclick = () => { localStorage.setItem('tileTipClosed', '1'); renderTips(); };
  $('tileAdd').onclick = () => { if (!A.addTile()) toast('Přidej ji ručně v rychlém nastavení'); };

  // Nahoře je vždy nejvýš jeden tip: nejdřív dlaždice, potom widget.
  function renderTips() {
    const tile = !ci.tile && !localStorage.getItem('tileTipClosed');
    show($('tileTip'), tile);
    show($('widgetTip'), !tile && !localStorage.getItem('tipClosed'));
    const canAdd = (perms.sdk || 0) >= 33;
    show($('tileAdd'), canAdd);
    show($('tileHow'), !canAdd);
  }

  window.onTileAdded = (r) => {
    if (r === 1 || r === 2) { ci.tile = true; toast(r === 2 ? 'Dlaždice přidána' : 'Dlaždice už v rychlém nastavení je'); }
    else if (r === 0) toast('Dlaždice nepřidána');
    else toast('Přidej ji ručně: stáhni lištu dvakrát → Upravit → přetáhni Diktafon');
    renderTips();
    if (view === 'settings') renderTileGroup();
  };

  // ------------------------------------------------------------------ detail
  let saveTimer = 0, dirty = false;

  function openDetail(id) {
    detailId = id;
    view = 'detail';
    dirty = false;
    $('dText').value = '';
    setText($('dSaved'), '');
    show($('detail'), true);
    $('detail').scrollTop = 0;
    renderDetail(true);
    renderPlayer();
  }

  function closeSub() {
    if (view === 'detail') {
      flushSave();
      const p = st.player || {};
      if (p.id === detailId) A.stopPlay();
      show($('detail'), false);
      detailId = null;
    }
    if (view === 'settings') show($('settings'), false);
    view = 'home';
    poll();
  }

  function renderDetail(full) {
    const it = find(detailId);
    if (!it) { if (view === 'detail') closeSub(); return; }
    setText($('dTitle'), it.title);
    setText($('dMeta'), when(it.created) + ' · ' + dur(it.durMs) + ' · ' + (KIND[it.kind] || 'Nahrávka') + (!it.file && it.src ? ' z aplikace Telefon' : ''));

    const box = $('dState'), ta = $('dText');
    let html = '';
    const busy = it.status === 'queued' || it.status === 'running';
    if (it.status === 'recording') html = '<p>Nahrávání ještě běží.</p>';
    else if (it.status === 'converting') html = '<p>Soubor se převádí, potom se přepíše.</p>';
    else if (busy) html = '<p>' + (it.status === 'queued' ? 'Čeká na přepis…' : 'Přepisuji…') + '</p><button class="btn soft" data-act="cancel">Zrušit přepis</button>';
    else if (!it.text && it.status === 'error') html = '<p class="err">' + esc(it.err || 'Přepis se nezdařil.') + '</p><button class="btn" data-act="tr">' + IC.redo + 'Zkusit znovu</button>';
    else if (!it.text) html = '<p>Nahrávka zatím není přepsaná.</p><button class="btn" data-act="tr">Přepsat</button>' + (it.muted ? '<small>Pozor: během nahrávání byl mikrofon ztlumený.</small>' : '');

    show(box, !!html);
    if (html && box.dataset.html !== html) { box.innerHTML = html; box.dataset.html = html; }
    show(ta, !html);
    if (!html && (full || (!dirty && document.activeElement !== ta)) && ta.value !== it.text) ta.value = it.text;
    if (!html) autoGrow();

    const has = !!it.text;
    $('aCopy').disabled = !has;
    $('aShareText').disabled = !has;
    $('aDelete').disabled = it.status === 'recording' || busy;

    let diag = '';
    if (it.text && !busy) diag += '<button class="text-btn" data-act="retr">' + 'Přepsat znovu' + '</button><br>';
    if (it.engine) diag += 'Přepis: ' + esc(it.engine);
    if (it.text && it.err) diag += (diag ? '<br>' : '') + esc(it.err);
    if (it.muted && it.text) diag += (diag ? '<br>' : '') + 'Během nahrávání byl mikrofon chvíli ztlumený.';
    if ($('dDiag').dataset.html !== diag) { $('dDiag').innerHTML = diag; $('dDiag').dataset.html = diag; }
  }

  function autoGrow() {
    const ta = $('dText');
    ta.style.height = 'auto';
    ta.style.height = Math.max(220, ta.scrollHeight + 4) + 'px';
  }

  function flushSave() {
    if (!dirty || !detailId) return;
    clearTimeout(saveTimer);
    A.setText(detailId, $('dText').value);
    dirty = false;
    setText($('dSaved'), 'Uloženo');
  }

  $('dText').oninput = () => {
    dirty = true;
    autoGrow();
    setText($('dSaved'), 'Ukládám…');
    clearTimeout(saveTimer);
    saveTimer = setTimeout(flushSave, 700);
  };
  $('dText').onblur = flushSave;

  async function retranscribe(ask) {
    const it = find(detailId);
    if (!it) return;
    if (ask && !(await confirmBox('Přepsat znovu?', 'Současný text včetně tvých úprav se nahradí novým přepisem.', 'Přepsat'))) return;
    dirty = false;
    A.transcribe(it.id);
    setTimeout(poll, 200);
  }

  $('detail').addEventListener('click', (e) => {
    const b = e.target.closest('[data-act]');
    if (!b) return;
    const a = b.dataset.act;
    if (a === 'tr') retranscribe(false);
    else if (a === 'retr') retranscribe(true);
    else if (a === 'cancel') { A.cancelTranscribe(); setTimeout(poll, 200); }
  });

  $('detailBack').onclick = closeSub;
  $('dRename').onclick = async () => {
    const it = find(detailId);
    if (!it) return;
    const v = await promptBox('Název nahrávky', it.title);
    if (v && v.trim()) { A.rename(it.id, v.trim()); poll(); }
  };
  $('aCopy').onclick = () => { flushSave(); A.copyText($('dText').value); toast('Text zkopírován'); };
  $('aShareText').onclick = () => { flushSave(); A.shareText(detailId); };
  $('aShareAudio').onclick = () => A.shareAudio(detailId);
  $('aDelete').onclick = async () => {
    const it = find(detailId);
    if (!it) return;
    const msg = !it.file && it.src
      ? '„' + it.title + '“ zmizí ze seznamu i s přepisem. Původní nahrávka v aplikaci Telefon zůstane.'
      : '„' + it.title + '“ i s přepisem zmizí z telefonu. Vrátit to nejde.';
    if (await confirmBox('Smazat nahrávku?', msg, 'Smazat', true)) {
      dirty = false;
      A.remove(it.id);
      closeSub();
      toast('Smazáno');
    }
  };

  // přehrávač
  let seeking = false;
  function renderPlayer() {
    const it = find(detailId);
    if (!it) return;
    const p = st.player && st.player.id === detailId ? st.player : null;
    const playing = !!(p && p.playing);
    const btn = $('dPlay');
    const w = playing ? 'pause' : 'play';
    if (btn.dataset.icon !== w) { btn.dataset.icon = w; btn.innerHTML = IC[w]; btn.setAttribute('aria-label', playing ? 'Pozastavit' : 'Přehrát'); }
    const total = p && p.dur > 0 ? p.dur : it.durMs;
    const pos = p ? p.pos : 0;
    btn.disabled = it.status === 'recording' || it.status === 'converting' || !it.durMs;
    setText($('dDur'), dur(total));
    if (!seeking) {
      setText($('dPos'), dur(pos));
      const v = total ? Math.round(pos / total * 1000) : 0;
      $('dSeek').value = v;
      $('dSeek').style.setProperty('--p', v / 10 + '%');
    }
  }
  $('dPlay').onclick = () => {
    const p = st.player || {};
    if (p.id === detailId && p.playing) A.pausePlay(); else A.play(detailId);
    setTimeout(poll, 150);
  };
  $('dSeek').oninput = (e) => {
    seeking = true;
    const it = find(detailId);
    const p = st.player && st.player.id === detailId ? st.player : null;
    const total = p && p.dur > 0 ? p.dur : (it ? it.durMs : 0);
    setText($('dPos'), dur(e.target.value / 1000 * total));
    e.target.style.setProperty('--p', e.target.value / 10 + '%');
  };
  $('dSeek').onchange = (e) => {
    const it = find(detailId);
    const p = st.player && st.player.id === detailId ? st.player : null;
    const total = p && p.dur > 0 ? p.dur : (it ? it.durMs : 0);
    if (!p) A.play(detailId);
    A.seek(Math.round(e.target.value / 1000 * total));
    seeking = false;
    setTimeout(poll, 150);
  };

  // ------------------------------------------------------------------ nastavení
  const ANDROID = { 26: '8', 27: '8.1', 28: '9', 29: '10', 30: '11', 31: '12', 32: '12L', 33: '13', 34: '14', 35: '15', 36: '16' };

  function openSettings() {
    view = 'settings';
    settings = parse(A.settings()) || {};
    show($('settings'), true);
    $('settings').scrollTop = 0;
    renderSettings();
    A.checkModel();
  }

  function renderSettings() {
    document.querySelectorAll('#settings .switch').forEach((s) => s.setAttribute('aria-checked', String(settings[s.dataset.key] !== false)));
    $('sLang').value = settings.lang || 'cs-CZ';
    $('sSource').value = settings.callSource || 'recognition';
    renderPerms();
  }

  let askedMic = false;
  function renderPerms() {
    perms = parse(A.perms()) || {};
    const row = (state, title, sub, btn, act) =>
      '<div class="row"><span class="dot ' + state + '"></span><div class="lbl"><div>' + title + '</div>' + (sub ? '<small>' + sub + '</small>' : '') + '</div>' +
      (btn ? '<button class="small-btn" data-perm="' + act + '">' + btn + '</button>' : '') + '</div>';
    const lite = perms.a11yAvail === false;
    document.body.classList.toggle('lite', lite);
    let h = '';
    h += row(perms.mic ? 'ok' : 'bad', 'Mikrofon', perms.mic ? 'Povoleno' : 'Bez něj nejde nahrávat.', perms.mic ? '' : 'Povolit', 'mic');
    h += row(perms.notif ? 'ok' : 'opt', 'Oznámení', perms.notif ? 'Povoleno' : lite ? 'Stopky, tlačítko Stop a hotové přepisy hovorů.' : 'Stopky, tlačítko Stop a nabídka nahrát hovor.', perms.notif ? '' : 'Povolit', 'notif');
    if (!lite) h += row(perms.a11y ? 'ok' : 'opt', 'Služba přístupnosti', perms.a11y ? 'Zapnuto – nahrávání hovorů a ukazatel ● REC' : 'Potřebná pro nahrávání hovorů.', perms.a11y ? '' : 'Zapnout', 'a11y');
    if (!lite && !perms.a11y && perms.sdk >= 33) {
      h += row('opt', 'Povolit omezená nastavení', 'Když je služba v nastavení šedá: Informace o aplikaci → ⋮ → Povolit omezená nastavení.', 'Otevřít', 'info');
    }
    if (!lite) h += row(perms.phone ? 'ok' : 'opt', 'Stav telefonu (volitelné)', perms.phone ? 'Povoleno' : 'Spolehlivěji pozná začátek a konec hovoru. Čísla volajících nečte.', perms.phone ? '' : 'Povolit', 'phone');
    $('perms').innerHTML = h;
    renderCallImport();
    renderTileGroup();

    const v = ANDROID[perms.sdk] || '?';
    let d = 'Telefon: ' + esc(perms.device || '?') + ' · Android ' + v + ' (API ' + esc(perms.sdk) + ')<br>';
    d += 'Rozpoznávání řeči: ' + (perms.recognizer ? 'ano ' + esc(perms.service || '') : '<b>nenalezeno</b> – nainstaluj nebo zapni aplikaci Google') + '<br>';
    if (perms.others) d += 'Záložní služby: ' + esc(perms.others) + '<br>';
    d += 'Přepis v telefonu: ' + (perms.onDevice ? 'podporován' : 'nepodporován');
    if (perms.sdk < 33) d += '<br><b>Přepis nahrávek potřebuje Android 13 nebo novější.</b> Nahrávat a sdílet jde i tak.';
    $('diag').innerHTML = d;
    setText($('ver'), 'Diktafon ' + (A.version() || ''));
  }

  function renderCallImport() {
    ci = parse(A.callImport()) || {};
    const row = (inner) => '<div class="row">' + inner + '</div>';
    let h = '';
    if (!ci.supported) {
      h = row('<div class="lbl"><div>Automatický přepis nahrávek hovorů</div><small>Potřebuje Android 13 nebo novější. Nahrávku hovoru jde i tak poslat přes Sdílet → Přepsat v Diktafonu.</small></div>');
    } else {
      const on = !!(ci.on && ci.perm);
      h += row('<div class="lbl"><div>Automaticky přepisovat</div><small>Když aplikace Telefon uloží nahrávku hovoru, Diktafon ji sám přepíše a pošle oznámení s textem. Zvuk nekopíruje, přehrává originál.</small></div>' +
        '<button class="switch" role="switch" data-ci="toggle" aria-checked="' + on + '" aria-label="Automaticky přepisovat nahrávky hovorů"></button>');
      if (ci.perm) {
        const f = ci.folders || [];
        h += row('<div class="lbl folders">' + (f.length
          ? 'Nalezeno: ' + f.map((x) => '<b>' + esc(x.path.replace(/\/$/, '')) + '</b> (' + x.count + ')').join(', ')
          : 'Zatím jsem nenašel žádnou nahrávku hovoru. Zapni nahrávání hovorů v aplikaci Telefon. Google Telefon (Pixel, Motorola…) je ukládá tak, že k nim jiné aplikace nemají přístup.') + '</div>');
        h += row('<div class="lbl"><div>Přepsat poslední hovor</div><small>Vyzkoušení, nebo hovor z doby před zapnutím.</small></div>' +
          '<button class="small-btn" data-ci="last"' + (f.length ? '' : ' disabled') + '>Přepsat</button>');
        h += row('<span class="dot ' + (ci.battery ? 'ok' : 'opt') + '"></span><div class="lbl"><div>Přepis bez klepnutí</div><small>' +
          (ci.battery ? 'Povoleno – přepis se spustí sám i na pozadí.' : 'Bez tohoto Android někdy chce klepnout na oznámení Přepsat. Vypne pro Diktafon optimalizaci baterie.') + '</small></div>' +
          (ci.battery ? '' : '<button class="small-btn" data-ci="battery">Povolit</button>'));
      }
    }
    $('callImport').innerHTML = h;
  }

  function renderTileGroup() {
    const canAdd = (perms.sdk || 0) >= 33;
    $('tileGroup').innerHTML =
      '<div class="row"><span class="dot ' + (ci.tile ? 'ok' : 'opt') + '"></span><div class="lbl"><div>Dlaždice v rychlém nastavení</div><small>' +
      (ci.tile ? 'Přidána. Klepnutí spustí nebo zastaví nahrávání, podržení otevře nastavení.' : 'Stáhni lištu dvakrát → tužka (Upravit) → přetáhni Diktafon.') + '</small></div>' +
      (!ci.tile && canAdd ? '<button class="small-btn" data-ci="tile">Přidat</button>' : '') + '</div>' +
      '<div class="row"><div class="lbl"><div>Widget na plochu</div><small>Podrž prst na volném místě plochy → Widgety → Diktafon.</small></div></div>';
  }

  $('callImport').onclick = (e) => {
    const b = e.target.closest('[data-ci]');
    if (!b) return;
    const a = b.dataset.ci;
    if (a === 'toggle') {
      const on = b.getAttribute('aria-checked') !== 'true';
      b.setAttribute('aria-checked', String(on));
      A.setCallImport(on);
    } else if (a === 'last') A.transcribeLastCall();
    else if (a === 'battery') A.openBattery();
  };
  $('tileGroup').onclick = (e) => {
    if (e.target.closest('[data-ci="tile"]') && !A.addTile()) toast('Přidej ji ručně v rychlém nastavení');
  };
  window.onLastCall = (r) => {
    if (r === 'none') toast('Nahrávka hovoru nenalezena');
    else { toast('Přepisuji poslední hovor'); rev = -1; poll(); }
  };

  $('perms').onclick = (e) => {
    const b = e.target.closest('[data-perm]');
    if (!b) return;
    const p = b.dataset.perm;
    if (p === 'mic') { if (askedMic) A.openAppInfo(); else { askedMic = true; A.askMic(); } }
    else if (p === 'notif') A.askNotif();
    else if (p === 'phone') A.askPhone();
    else if (p === 'a11y') A.openA11y();
    else if (p === 'info') A.openAppInfo();
  };

  document.querySelectorAll('#settings .switch').forEach((s) => {
    s.onclick = () => {
      const k = s.dataset.key, v = settings[k] === false;
      settings[k] = v;
      A.setSetting(k, String(v));
      s.setAttribute('aria-checked', String(v));
      if (k === 'offline') A.checkModel();
    };
  });
  $('sLang').onchange = (e) => { settings.lang = e.target.value; A.setSetting('lang', e.target.value); A.checkModel(); };
  $('sSource').onchange = (e) => { settings.callSource = e.target.value; A.setSetting('callSource', e.target.value); };

  window.onModel = (o) => {
    o = o || {};
    const opt = $('sLang').selectedOptions[0];
    const name = opt ? opt.textContent : 'jazyk';
    const L = name.charAt(0).toUpperCase() + name.slice(1);
    const T = {
      installed: L + ': staženo, přepis funguje i bez internetu.',
      pending: L + ': stahuje se…',
      available: o.via === 'default' ? L + ': zatím nestaženo. Na některých telefonech přepis nahrávek funguje jen se staženým jazykem.' : L + ': zatím nestaženo, do té doby se přepisuje online.',
      unsupported: L + ': přepis bez internetu telefon neumí, použije se online služba.',
      unavailable: 'Telefon přepis bez internetu nepodporuje, použije se online služba.',
      error: 'Stav přepisu bez internetu se nepodařilo zjistit' + (o.code ? ' (kód ' + o.code + ')' : '') + '.',
    };
    setText($('modelInfo'), T[o.state] || T.error);
    show($('modelRow'), o.state === 'available');
    setText($('modelText'), 'Stáhnout: ' + name);
  };
  $('modelBtn').onclick = () => {
    if (A.downloadModel()) { toast('Stahování spuštěno'); show($('modelRow'), false); setText($('modelInfo'), 'Stahuje se…'); setTimeout(() => A.checkModel(), 8000); }
  };

  $('openSettings').onclick = openSettings;
  $('settingsBack').onclick = closeSub;

  // ------------------------------------------------------------------ volání z Androidu
  window.onAndroidBack = () => {
    if (dialogClose) { dialogClose(); return true; }
    if (view !== 'home') { closeSub(); return true; }
    return false;
  };
  window.onAndroidResume = () => {
    settings = parse(A.settings()) || settings;
    perms = parse(A.perms()) || perms;
    ci = parse(A.callImport()) || ci;
    renderTips();
    if (view === 'settings') { renderPerms(); A.checkModel(); }
    poll();
  };
  window.onPerms = () => { if (view === 'settings') renderPerms(); poll(); };
  window.onPlayEnd = () => poll();
  window.openItem = (id) => {
    if (view !== 'home') closeSub();
    rev = -1;
    poll();
    if (find(id)) openDetail(id);
  };
  window.openSettingsView = () => {
    if (view === 'detail') closeSub();
    if (view !== 'settings') openSettings();
  };
  window.onImport = (k) => {
    if (k === 'copy') toast('Načítám soubor…');
    else if (k === 'ok') toast('Soubor se převede a přepíše');
    else toast('Soubor se nepodařilo načíst');
    setTimeout(poll, 300);
  };
  document.addEventListener('visibilitychange', () => { if (!document.hidden) poll(); });

  poll();

  // náhled v prohlížeči: ?detail=<id> nebo ?settings
  const qs = new URLSearchParams(location.search);
  if (!window.Android && qs.get('detail')) openDetail(qs.get('detail'));
  if (!window.Android && qs.has('settings')) openSettings();

  // ------------------------------------------------------------------ náhrada Androidu pro prohlížeč
  function makeMock() {
    const q = new URLSearchParams(location.search);
    const t0 = Date.now();
    const H = 3600e3;
    let items = q.has('empty') ? [] : [
      { id: 'a1', title: 'Nápady na schůzku', file: 'a1.wav', created: t0 - 0.4 * H, durMs: 83000, kind: 'dict', status: 'done', engine: 'v zařízení',
        text: 'Na schůzce probrat rozpočet na třetí čtvrtletí. Zeptat se Petry na termín dodání podkladů. Navrhnout přesun prezentace na čtvrtek.' },
      { id: 'a2', title: 'Hovor 19. 12. 16:05', file: 'a2.wav', created: t0 - 20 * H, durMs: 412000, kind: 'call', status: 'done', engine: 'výchozí služba (com.google.android.as)',
        text: 'Dobrý den, volám kvůli té objednávce. Ano, dorazí v pondělí mezi osmou a desátou. Dobře, děkuji, na shledanou.' },
      { id: 'a3', title: 'Hlasová zpráva', file: 'a3.wav', created: t0 - 50 * H, durMs: 27000, kind: 'import', status: 'error', text: '', err: 'Služba rozpoznávání řeči se při přepisu souboru odpojila (kód 11).\nZkoušeno: v zařízení – jazyk nestažen (13) · výchozí služba (com.google.android.tts) – spadla (11) · služba (com.google.android.googlequicksearchbox) – spadla (11).\nPomoct může stažení jazyka: Nastavení → Přepisovat v telefonu → Stáhnout, pak Zkusit znovu.' },
      { id: 'a4', title: 'Nákup', file: 'a4.wav', created: t0 - 400 * H, durMs: 9000, kind: 'dict', status: 'none', text: '' },
    ];
    if (!q.has('empty')) items.splice(1, 0, { id: 'c1', title: 'Hovor: Jan Novák', file: '', src: 'content://media/external/audio/media/77', created: t0 - 2 * H, durMs: 254000, kind: 'call', status: 'done', auto: true, engine: 'v zařízení',
      text: 'Ahoj, tady Jan. Volám kvůli sobotě, platí to v deset u nádraží? Jo, platí. Vezmu i kola. Super, tak v sobotu.' });
    let rev = 1, rec = null, busy = null, prog = 0, player = null, imports = 0;
    const ci = { perm: q.has('ci'), on: q.has('ci'), battery: false, tile: q.has('tile') };
    const set = { lang: 'cs-CZ', autoTranscribe: true, offline: true, callPrompt: true, callAutoStop: true, callSource: 'recognition' };
    const perm = { mic: !q.has('nomic'), notif: true, phone: false, a11yAvail: !q.has('lite'), others: 'com.google.android.googlequicksearchbox', a11y: q.has('a11y'), a11yRunning: false, sdk: +(q.get('sdk') || 35), recognizer: true, onDevice: true, service: '(com.google.android.as)', device: 'Google Pixel 8' };
    const bump = () => { rev++; };
    const get = (id) => items.find((x) => x.id === id);
    if (q.has('rec') || q.has('callrec')) rec = { mode: q.has('callrec') ? 'call' : 'dict', start: t0 - 67000, paused: q.has('paused'), id: null };
    if (q.has('busy')) { busy = 'a4'; get('a4').status = 'running'; prog = 0.42; }

    function finishTranscribe() {
      if (!busy) return;
      prog += 0.07;
      if (prog >= 1) {
        const it = get(busy);
        if (it) { it.status = 'done'; it.text = 'Tohle je ukázkový přepis nahrávky z prohlížeče. V telefonu sem přijde skutečný text.'; it.engine = 'v zařízení'; }
        busy = null; prog = 0; bump();
        return;
      }
      setTimeout(finishTranscribe, 250);
    }
    function transcribe(id) {
      const it = get(id); if (!it) return;
      it.status = 'running'; it.err = ''; busy = id; prog = 0; bump();
      setTimeout(finishTranscribe, 300);
    }
    return {
      state() {
        const el = rec ? (rec.paused ? rec.pausedAt : Date.now()) - rec.start : 0;
        let pl = {};
        if (player) { const pos = player.playing ? Math.min(player.dur, player.base + Date.now() - player.at) : player.base; if (pos >= player.dur) player.playing = false; pl = { id: player.id, pos, dur: player.dur, playing: player.playing }; }
        return JSON.stringify({ recording: !!rec, paused: rec ? rec.paused : false, mode: rec ? rec.mode : 'dict', recId: rec && rec.id, elapsed: el,
          level: rec && !rec.paused ? Math.abs(Math.sin(Date.now() / 180)) * (0.3 + Math.random() * 0.6) : 0, muted: q.has('muted') && !!rec,
          busyId: busy, progress: prog, imports, inCall: q.has('call') || (rec && rec.mode === 'call'), rev, player: pl });
      },
      list: () => JSON.stringify(items),
      start(m) { if (!perm.mic) { perm.mic = true; } rec = { mode: m === 'call' || q.has('call') ? 'call' : 'dict', start: Date.now(), paused: false }; },
      stop() {
        if (!rec) return;
        const d = Date.now() - rec.start;
        const id = 'n' + Date.now().toString(36);
        const now = new Date();
        items.unshift({ id, title: (rec.mode === 'call' ? 'Hovor ' : 'Diktát ') + now.getDate() + '. ' + (now.getMonth() + 1) + '. ' + now.getHours() + ':' + String(now.getMinutes()).padStart(2, '0'),
          file: id + '.wav', created: Date.now(), durMs: d, kind: rec.mode, status: 'none', text: '' });
        rec = null; bump();
        if (set.autoTranscribe) transcribe(id);
      },
      pause() { if (rec) { rec.paused = true; rec.pausedAt = Date.now(); } },
      resume() { if (rec) { rec.start += Date.now() - rec.pausedAt; rec.paused = false; } },
      transcribe,
      cancelTranscribe() { const it = get(busy); if (it) { it.status = 'error'; it.err = 'Přepis zrušen.'; } busy = null; bump(); },
      rename(id, t) { const it = get(id); if (it) { it.title = t; bump(); } },
      setText(id, t) { const it = get(id); if (it) { it.text = t; bump(); } },
      remove(id) { items = items.filter((x) => x.id !== id); bump(); },
      shareAudio() {}, shareText() {}, copyText() {},
      play(id) { const it = get(id); if (!it) return; if (player && player.id === id) { player.at = Date.now(); player.playing = true; return; } player = { id, dur: it.durMs, base: 0, at: Date.now(), playing: true }; },
      pausePlay() { if (player && player.playing) { player.base = Math.min(player.dur, player.base + Date.now() - player.at); player.playing = false; } },
      stopPlay() { player = null; },
      seek(ms) { if (player) { player.base = ms; player.at = Date.now(); } },
      settings: () => JSON.stringify(set),
      setSetting(k, v) { set[k] = v === 'true' ? true : v === 'false' ? false : v; },
      perms: () => JSON.stringify(perm),
      askMic() { perm.mic = true; setTimeout(() => window.onPerms && window.onPerms(), 100); },
      askNotif() { perm.notif = true; setTimeout(() => window.onPerms && window.onPerms(), 100); },
      askPhone() { perm.phone = true; setTimeout(() => window.onPerms && window.onPerms(), 100); },
      openA11y() { perm.a11y = true; setTimeout(() => window.onPerms && window.onPerms(), 300); },
      openAppInfo() {},
      checkModel() { setTimeout(() => window.onModel && window.onModel({ state: q.get('model') || 'available', via: q.get('via') || 'device' }), 200); },
      downloadModel: () => true,
      importFile() {
        imports = 1; bump();
        setTimeout(() => { imports = 0; const id = 'i' + Date.now().toString(36); items.unshift({ id, title: 'Hlasovka WhatsApp', file: id + '.wav', created: Date.now(), durMs: 41000, kind: 'import', status: 'none', text: '' }); bump(); transcribe(id); }, 1500);
      },
      callImport: () => JSON.stringify({ supported: perm.sdk >= 33, perm: ci.perm, on: ci.on, battery: ci.battery, tile: ci.tile,
        folders: q.has('nofolders') ? [] : [{ path: 'Recordings/Call/', count: 12 }] }),
      setCallImport(on) { ci.on = on; ci.perm = ci.perm || on; setTimeout(() => window.onPerms && window.onPerms(), 100); },
      transcribeLastCall() { setTimeout(() => window.onLastCall && window.onLastCall('exists:c1'), 100); },
      openBattery() { ci.battery = true; setTimeout(() => window.onPerms && window.onPerms(), 200); },
      addTile() { setTimeout(() => window.onTileAdded && window.onTileAdded(2), 200); ci.tile = true; return perm.sdk >= 33; },
      version: () => '1.5 (náhled)',
    };
  }
})();
