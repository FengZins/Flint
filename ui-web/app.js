(() => {
  'use strict';

  /* ================= 伪装原生应用：禁用一切浏览器痕迹 ================= */
  document.addEventListener('contextmenu', (e) => e.preventDefault());
  document.addEventListener('selectstart', (e) => {
    const t = e.target;
    if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA')) return;
    e.preventDefault();
  });
  document.addEventListener('dragstart', (e) => e.preventDefault());
  document.addEventListener('auxclick', (e) => e.preventDefault());
  window.addEventListener('keydown', (e) => {
    const k = (e.key || '').toLowerCase();
    const ctrl = e.ctrlKey || e.metaKey;
    if (k === 'f5' || k === 'f12' || k === 'f3') { e.preventDefault(); return; }
    if (ctrl && ['r', 'f', 'g', 'p', 's', 'u', 'j', 'h', 'd', 'o', 'n', 't', 'w'].includes(k)) { e.preventDefault(); return; }
    if (ctrl && ['+', '-', '=', '0'].includes(k)) { e.preventDefault(); return; }
    if (e.altKey && (e.key === 'ArrowLeft' || e.key === 'ArrowRight' || e.key === 'ArrowUp')) { e.preventDefault(); return; }
    if (k === 'browserback') { e.preventDefault(); }
  }, { capture: true });
  window.addEventListener('wheel', (e) => { if (e.ctrlKey) e.preventDefault(); }, { passive: false });

  // 防御：移除任何非本应用注入的顶层悬浮元素（如浏览器/系统的滚动提示）
  const OWN_IDS = new Set(['bg-layer', 'modal-mask', 'wiz-mask', 'pack-mask', 'toast']);
  const cleanForeign = () => {
    for (const el of Array.from(document.body.children)) {
      if (el.tagName === 'SCRIPT' || el.tagName === 'STYLE') continue;
      if (el.classList && (el.classList.contains('app') || OWN_IDS.has(el.id))) continue;
      el.remove();
    }
  };
  new MutationObserver(cleanForeign).observe(document.body, { childList: true });
  cleanForeign();

  /* ================= 常量 ================= */
  const CORES = [
    { id: 'VANILLA', label: 'Vanilla', blurb: '官方原版，不带任何改动', rec: '适合原汁原味的生存' },
    { id: 'PAPER', label: 'Paper', blurb: '性能好、支持插件，最常用的服务端', rec: '推荐 · 最常用' },
    { id: 'PURPUR', label: 'Purpur', blurb: '基于 Paper，可调项更多', rec: '可调项更多' },
    { id: 'FOLIA', label: 'Folia', blurb: 'Paper 的分支，按区域多线程并行', rec: '区域多线程' },
    { id: 'LEAVES', label: 'Leaves', blurb: 'Paper 分支，偏向生电与性能优化', rec: '生电优化' },
    { id: 'SPIGOT', label: 'Spigot', blurb: 'Bukkit 的高性能分支，插件生态广', rec: '老牌插件核心' },
    { id: 'BUKKIT', label: 'Bukkit', blurb: '经典 Bukkit 服务端，老插件兼容好', rec: '经典兼容' },
    { id: 'FABRIC', label: 'Fabric', blurb: '轻量模组加载器', rec: '轻量模组' },
    { id: 'FORGE', label: 'Forge', blurb: '老牌模组加载器，模组生态最全', rec: '模组生态最全' },
  ];
  const coreInfo = (id) => CORES.find((c) => c.id === id) || CORES[0];
  const coreSupportsPlugins = (id) => ['PAPER', 'PURPUR', 'FOLIA', 'LEAVES', 'SPIGOT', 'BUKKIT'].includes(id);
  const coreSupportsMods = (id) => id === 'FABRIC' || id === 'FORGE';

  // 服务器类型分类（参照 MSL 的服务器类型）
  const ic = {
    puzzle: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M19 11h-1.5a2.5 2.5 0 0 1 0-5H19V4a2 2 0 0 0-2-2h-3v1.5a2.5 2.5 0 0 1-5 0V2H6a2 2 0 0 0-2 2v3h1.5a2.5 2.5 0 0 1 0 5H4v5a2 2 0 0 0 2 2h3v-1.5a2.5 2.5 0 0 1 5 0V19h3a2 2 0 0 0 2-2v-6z"/></svg>',
    cube: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2.5 3.5 7v10L12 21.5 20.5 17V7L12 2.5z"/><path d="M3.5 7 12 11.5 20.5 7M12 11.5v10"/></svg>',
    layers: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="m12 3 9 5-9 5-9-5 9-5z"/><path d="m3.5 12.5 8.5 4.7 8.5-4.7"/><path d="m3.5 16.5 8.5 4.7 8.5-4.7"/></svg>',
    chev: '<svg class="cat-chev" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m9 5 7 7-7 7"/></svg>',
    crown: '<svg width="13" height="13" viewBox="0 0 24 24" fill="currentColor"><path d="M3 18h18v2H3v-2zm0-11 5.5 4L12 4l3.5 7L21 7l-1.6 9H4.6L3 7z"/></svg>',
  };
  const CATEGORIES = [
    { id: 'plugin', label: '插件服务器', desc: '在服务端安装插件，客户端无需安装任何东西：Paper、Purpur、Folia、Leaves、Spigot、Bukkit', glyph: ic.puzzle, cores: ['PAPER', 'PURPUR', 'FOLIA', 'LEAVES', 'SPIGOT', 'BUKKIT'], rec: 'PAPER' },
    { id: 'mod', label: '模组服务器', desc: '安装模组，客户端需要安装同款模组：Fabric（轻量）、Forge（生态最全）', glyph: ic.cube, cores: ['FABRIC', 'FORGE'], rec: 'FABRIC' },
    { id: 'vanilla', label: '原版服务器', desc: '官方原版，不带任何改动，适合原汁原味的生存', glyph: ic.layers, cores: ['VANILLA'], rec: 'VANILLA' },
  ];
  const catById = (id) => CATEGORIES.find((c) => c.id === id) || CATEGORIES[0];

  function reqJava(v) {
    if (!v) return 21;
    try {
      const parts = String(v).trim().split(/[.\-_ ]/);
      const first = parseInt(parts[0], 10);
      if (first === 1) {
        const minor = parts.length > 1 ? parseInt(parts[1], 10) : 0;
        const patch = parts.length > 2 ? (parseInt(parts[2], 10) || 0) : 0;
        if (minor >= 21) return 21;
        if (minor === 20) return patch >= 5 ? 21 : 17;
        if (minor >= 18) return 17;
        if (minor === 17) return 16;
        return 8;
      }
      if (first >= 26) return 25;
      return first >= 20 ? 21 : 17;
    } catch (e) { return 21; }
  }

  /* ================= 基础状态 ================= */
  const $ = (s) => document.querySelector(s);
  const $$ = (s) => Array.from(document.querySelectorAll(s));
  const S = {
    instances: [],
    javas: [],
    javaList: [],
    version: '',
    author: '',
    github: '',
    afdian: '',
    dataDir: '',
    settings: null,
    view: 'home',
    currentId: null,
    viewedId: null,
    tab: 'console',
    logs: new Map(),
    es: null,
    propsEntries: [],
    modResults: [],
    modLoading: false,
    installing: false,
    installStatus: { phase: '', status: '', done: 0, total: -1, error: '' },
  };

  const els = {
    instList: $('#inst-list'),
    instCount: $('#inst-count'),
    preview: $('#preview'),
    instName: $('#inst-name'),
    instMeta: $('#inst-meta'),
    pill: $('#inst-pill'),
    pillText: $('#inst-pill-text'),
    btnStart: $('#btn-start'),
    consoleEl: $('#console'),
    cmdInput: $('#cmd-input'),
    cmdSend: $('#cmd-send'),
    modalMask: $('#modal-mask'),
    modalTitle: $('#modal-title'),
    modalText: $('#modal-text'),
    modalOk: $('#modal-ok'),
    modalCancel: $('#modal-cancel'),
    modalAlt: $('#modal-alt'),
    toast: $('#toast'),
    nav: $('#topnav'),
    tabInk: $('#tab-ink'),
    wizMask: $('#wiz-mask'),
    wizCats: $('#wiz-cats'),
    wizCores: $('#wiz-cores'),
    wizSteps: $('#wiz-steps'),
    wizVersion: $('#wiz-version'),
    wizName: $('#wiz-name'),
    wizDir: $('#wiz-dir'),
    wizStep2Hint: $('#wiz-step2-hint'),
    wizJavaBanner: $('#wiz-java-banner'),
    wizCoreSummary: $('#wiz-core-summary'),
    wizJava: $('#wiz-java'),
    wizMem: $('#wiz-mem'),
    wizJvm: $('#wiz-jvm'),
    wizStep3Hint: $('#wiz-step3-hint'),
    wizSummary: $('#wiz-summary'),
    wizProgressWrap: $('#wiz-progress-wrap'),
    wizBar: $('#wiz-bar'),
    wizStatus: $('#wiz-status'),
    wizPrev: $('#wiz-prev'),
    wizCancel: $('#wiz-cancel'),
    wizNext: $('#wiz-next'),
    wizJavaGrab: $('#wiz-java-grab'),
    wizJavaProgress: $('#wiz-java-progress'),
    wizJavaBar: $('#wiz-java-bar'),
    wizJavaStatus: $('#wiz-java-status'),
  };

  // 与后端 JavaFinder.pickFor 一致：优先正好等于要求的主版本，其次最接近的更高版本，最后才退回最高旧版本
  function pickJava(list, req) {
    let exact = null, higher = null, highest = null;
    for (const j of (list || [])) {
      if (j.major === req && (!exact || j.major > exact.major)) exact = j;
      if (j.major > req && (!higher || j.major < higher.major)) higher = j;
      if (!highest || j.major > highest.major) highest = j;
    }
    return exact || higher || highest;
  }

  const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (m) => (
    { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[m]
  ));

  async function api(path, body) {
    const opts = body
      ? { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }
      : {};
    const r = await fetch(path, opts);
    if (!r.ok) throw new Error('HTTP ' + r.status);
    return r.json();
  }

  let toastTimer = null;
  function toast(msg) {
    els.toast.textContent = msg;
    els.toast.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => els.toast.classList.remove('show'), 2600);
  }

  const instById = (id) => S.instances.find((i) => i.id === id);
  const stateLabel = (st) => ({ STOPPED: '未启动', STARTING: '启动中…', RUNNING: '运行中', STOPPING: '正在停止…' }[st] || '未启动');
  function fmtUptime(sec) {
    sec = Math.max(0, Math.floor(sec || 0));
    const h = String(Math.floor(sec / 3600)).padStart(2, '0');
    const m = String(Math.floor((sec % 3600) / 60)).padStart(2, '0');
    const s = String(sec % 60).padStart(2, '0');
    return h + ':' + m + ':' + s;
  }
  function fmtSize(n) {
    n = Number(n) || 0;
    if (n >= 1048576) return (n / 1048576).toFixed(1) + ' MB';
    if (n >= 1024) return (n / 1024).toFixed(0) + ' KB';
    return n + ' B';
  }
  function fmtTime(ms) {
    try {
      const d = new Date(Number(ms));
      const p = (x) => String(x).padStart(2, '0');
      return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
    } catch (e) { return '—'; }
  }

  /* ================= 状态拉取 ================= */
  async function refreshState() {
    try {
      const s = await api('/api/state');
      S.instances = s.instances || [];
      S.javas = s.javas || [];
      S.javaList = s.javaList || [];
      S.version = s.version || '';
      S.author = s.author || '';
      S.github = s.github || '';
      S.afdian = s.afdian || '';
      S.dataDir = s.dataDir || '';
      if (!S.viewedId && S.instances.length) S.viewedId = S.instances[0].id;
      if (S.viewedId && !instById(S.viewedId)) S.viewedId = S.instances.length ? S.instances[0].id : null;
      if (S.currentId && !instById(S.currentId)) {
        if (S.view === 'instance') showView('home');
        S.currentId = null;
      }
      renderAll();
    } catch (e) {
      toast('连接本地服务失败：' + e.message);
    }
  }
  async function loadSettings() {
    try {
      const s = await api('/api/settings');
      if (s && s.ok !== false) S.settings = s;
    } catch (e) { /* ignore */ }
    return S.settings;
  }

  function renderAll() {
    renderHomeList();
    renderPreview();
    if (S.view === 'instance') renderInstance();
    renderPages();
    applyReduceMotion();
    applyAppearance();
  }
  function applyReduceMotion() {
    document.body.classList.toggle('reduce-motion', !!(S.settings && S.settings.reduceMotion));
  }
  function applyAppearance() {
    const s = S.settings || {};
    const on = s.bgEnabled !== false;
    const op = Number.isFinite(Number(s.bgOpacity)) ? Number(s.bgOpacity) : 45;
    document.body.classList.toggle('bg-off', !on);
    document.body.classList.toggle('has-bg', on);
    document.documentElement.style.setProperty('--bg-opacity', String(Math.max(0, Math.min(100, op)) / 100));
  }

  /* ================= 视图切换 ================= */
  function showView(v) {
    S.view = v;
    $$('.view').forEach((el) => el.classList.remove('active', 'enter'));
    const el = $('#view-' + v);
    if (!el) return;
    el.classList.add('active');
    void el.offsetWidth;
    el.classList.add('enter');
    $$('.nav-item').forEach((b) => b.classList.toggle('active', v !== 'instance' && b.dataset.nav === v));
    if (v === 'settings') loadSettings().then(() => { fillSettingsForm(); applyReduceMotion(); renderPages(); });
    if (v === 'about') renderPages();
  }
  els.nav.addEventListener('click', (e) => {
    const b = e.target.closest('.nav-item');
    if (!b || !b.dataset.nav) return;
    showView(b.dataset.nav);
  });
  $('#brand').addEventListener('click', () => showView('home'));
  $('#back-home').addEventListener('click', () => showView('home'));

  /* ================= 主页 ================= */
  function renderHomeList() {
    els.instCount.textContent = S.instances.length;
    if (!S.instances.length) {
      els.instList.innerHTML = '<div class="empty-list">还没有实例，点右上角「新建实例」创建一个。</div>';
      S._listKey = 'empty';
      return;
    }
    const key = S.instances.map((i) => [i.id, i.name, i.coreLabel, i.mcVersion, i.state, i.id === S.viewedId ? 1 : 0].join('|')).join(';');
    if (S._listKey === key) return;
    S._listKey = key;
    els.instList.innerHTML = S.instances.map((it) => {
      return `
      <div class="inst-row ${it.id === S.viewedId ? 'sel' : ''}" data-id="${esc(it.id)}">
        <div class="txt">
          <div class="name">${esc(it.name)}</div>
          <div class="sub">${esc(it.coreLabel)} ${esc(it.mcVersion)}</div>
        </div>
        <span class="dot ${esc(it.state)}"></span>
      </div>`;
    }).join('');
  }

  function renderPreview() {
    const it = instById(S.viewedId);
    if (!it) {
      if (S._previewKey === 'empty') return;
      S._previewKey = 'empty';
      els.preview.innerHTML = `
        <div class="preview-inner">
          <img class="preview-mascot" src="expressions/welcome.png" alt="" draggable="false">
          <h2>还没有实例</h2>
          <p class="sub">创建实例后，这里会显示出来</p>
          <div class="preview-btns"><button class="btn primary" data-act="new">＋ 新建实例</button></div>
        </div>`;
      return;
    }
    const active = it.state === 'RUNNING' || it.state === 'STARTING';
    const face = it.state === 'RUNNING' ? 'happy'
      : it.state === 'STARTING' ? 'think'
      : it.state === 'STOPPING' ? 'silence'
      : 'sleep';
    const key = [it.id, it.name, it.coreLabel, it.mcVersion, it.port, it.maxMemMb, it.state].join('|');
    if (S._previewKey === key) return;
    S._previewKey = key;
    els.preview.innerHTML = `
      <div class="preview-inner">
        <img class="preview-face" src="expressions/${face}.png" alt="" draggable="false">
        <span class="preview-badge"><span class="dot ${esc(it.state)}" style="width:7px;height:7px;border-radius:50%;display:inline-block;background:${it.state === 'RUNNING' ? 'var(--green)' : it.state === 'STARTING' || it.state === 'STOPPING' ? 'var(--amber)' : '#c4c4cc'}"></span>${stateLabel(it.state)}</span>
        <h2>${esc(it.name)}</h2>
        <p class="sub">${esc(it.coreLabel)} ${esc(it.mcVersion)}</p>
        <div class="preview-stats">
          <div class="preview-stat"><b>${esc(it.coreLabel)}</b><span>服务端核心</span></div>
          <div class="preview-stat"><b>${esc(it.mcVersion)}</b><span>游戏版本</span></div>
          <div class="preview-stat"><b>${esc(it.port)}</b><span>端口</span></div>
          <div class="preview-stat"><b>${esc(it.maxMemMb)} MB</b><span>最大内存</span></div>
        </div>
        <div class="preview-btns">
          <button class="btn primary" data-act="enter">进入实例</button>
          <button class="btn" data-act="${active ? 'stop' : 'start'}">${active ? '停止' : '启动'}</button>
        </div>
      </div>`;
  }

  els.instList.addEventListener('click', (e) => {
    const row = e.target.closest('.inst-row');
    if (!row) return;
    S.viewedId = row.dataset.id;
    renderHomeList();
    renderPreview();
  });
  els.instList.addEventListener('dblclick', (e) => {
    const row = e.target.closest('.inst-row');
    if (row) openInstance(row.dataset.id);
  });
  els.preview.addEventListener('click', (e) => {
    const btn = e.target.closest('button[data-act]');
    if (!btn) return;
    const act = btn.dataset.act;
    if (act === 'new') { openWizard(); return; }
    const it = instById(S.viewedId);
    if (!it) return;
    if (act === 'enter') openInstance(it.id);
    else if (act === 'start') startInstance(it.id);
    else if (act === 'stop') stopInstance(it.id);
  });

  /* ================= 实例页 ================= */
  function openInstance(id) {
    S.currentId = id;
    S.tab = 'console';
    showView('instance');
    renderInstance();
    setTab('console');
    els.consoleEl.innerHTML = '<div class="ln hint">加载日志…</div>';
    loadLogs(id);
  }

  function setTab(tab) {
    S.tab = tab;
    $$('#inst-tabs .tab').forEach((b) => b.classList.toggle('active', b.dataset.tab === tab));
    $$('#view-instance .tab-pane').forEach((p) => p.classList.toggle('active', p.dataset.pane === tab));
    moveTabInk();
    if (!S.currentId) return;
    if (tab === 'console') loadLogs(S.currentId);
    if (tab === 'players') loadPlayers();
    if (tab === 'config') fillConfigTab();
    if (tab === 'backups') loadBackups();
    if (tab === 'content') prepareContentTab();
    if (tab === 'tunnel') fillTunnelTab();
  }
  function moveTabInk() {
    const ink = els.tabInk;
    const active = $('#inst-tabs .tab.active');
    if (!ink || !active) return;
    const nav = $('#inst-tabs');
    if (!nav.clientWidth) { ink.style.opacity = '0'; return; }
    ink.style.width = active.offsetWidth + 'px';
    ink.style.transform = 'translateX(' + active.offsetLeft + 'px)';
    ink.style.opacity = '1';
  }
  window.addEventListener('resize', () => { if (S.view === 'instance') moveTabInk(); });
  $('#inst-tabs').addEventListener('click', (e) => {
    const b = e.target.closest('.tab');
    if (b) setTab(b.dataset.tab);
  });

  async function loadLogs(id) {
    try {
      const r = await api('/api/logs?id=' + encodeURIComponent(id));
      S.logs.set(id, (r.lines || []).map((l) => ({ ...l })));
      if (S.currentId === id) renderConsole(id);
      if (r.state) updateInstanceState(id, r.state);
    } catch (e) { /* ignore */ }
  }

  function renderConsole(id) {
    const el = els.consoleEl;
    const lines = S.logs.get(id) || [];
    if (!lines.length) {
      el.innerHTML = '<div class="ln hint">启动服务器后，日志会实时显示在这里。</div>';
      return;
    }
    const frag = document.createDocumentFragment();
    for (const l of lines) {
      const div = document.createElement('div');
      div.className = 'ln ' + lineClass(l);
      div.textContent = l.text;
      frag.appendChild(div);
    }
    el.innerHTML = '';
    el.appendChild(frag);
    el.scrollTop = el.scrollHeight;
  }

  function lineClass(l) {
    if (l.kind === 'SYSTEM') return 'sys';
    const t = l.text || '';
    if (/\b(ERROR|FATAL)\b|Exception|^Caused by|^\s+at\s/.test(t)) return 'err';
    if (/\bWARN\b/.test(t)) return 'warn';
    return 'out';
  }
  // 控制台按帧批量追加：服务器启动时日志会瞬间涌出很多行，逐行 append + 读 scrollHeight 会强制回流造成卡顿
  let consoleBuf = [];
  let consoleBufId = '';
  let consoleRaf = 0;
  function appendConsoleLine(m) {
    if (consoleBufId !== S.currentId) {
      consoleBuf = [];
      consoleBufId = S.currentId;
    }
    consoleBuf.push(m);
    if (consoleRaf) return;
    consoleRaf = requestAnimationFrame(flushConsoleBuffer);
  }
  function flushConsoleBuffer() {
    consoleRaf = 0;
    const el = els.consoleEl;
    if (consoleBufId !== S.currentId || !el) {
      consoleBuf = [];
      return;
    }
    if (!consoleBuf.length) return;
    const stick = el.scrollHeight - el.scrollTop - el.clientHeight < 60;
    const hint = el.querySelector('.hint');
    if (hint) hint.remove();
    const chunk = consoleBuf.splice(0, 800);
    const frag = document.createDocumentFragment();
    for (const m of chunk) {
      const div = document.createElement('div');
      div.className = 'ln ' + lineClass(m);
      div.textContent = m.text;
      frag.appendChild(div);
    }
    el.appendChild(frag);
    while (el.children.length > 3000) el.removeChild(el.firstChild);
    if (stick) el.scrollTop = el.scrollHeight;
    if (consoleBuf.length) consoleRaf = requestAnimationFrame(flushConsoleBuffer);
  }

  function renderInstance() {
    const it = instById(S.currentId);
    if (!it) return;
    els.instName.textContent = it.name;
    els.instMeta.textContent = `${it.coreLabel} ${it.mcVersion} · 端口 ${it.port}`;
    const st = it.state;
    els.pill.className = 'pill ' + st;
    els.pillText.textContent = st === 'RUNNING' ? '运行中 · ' + fmtUptime(it.uptime) : stateLabel(st);
    const active = st === 'STARTING' || st === 'RUNNING';
    els.btnStart.textContent = st === 'STOPPED' ? '启动' : (st === 'STOPPING' ? '停止中…' : '停止');
    els.btnStart.disabled = st === 'STOPPING';
    els.cmdInput.disabled = !active;
    els.cmdSend.disabled = !active;
    els.cmdInput.placeholder = active ? '输入指令，回车发送' : '服务器未运行';
  }

  function updateInstanceState(id, state) {
    const it = instById(id);
    if (it) it.state = state;
    if (S.view === 'instance' && S.currentId === id) renderInstance();
    renderHomeList();
    renderPreview();
  }

  els.btnStart.addEventListener('click', () => {
    const it = instById(S.currentId);
    if (!it) return;
    if (it.state === 'STOPPED') startInstance(it.id);
    else if (it.state !== 'STOPPING') stopInstance(it.id);
  });

  // 命令历史（↑ ↓ 翻找）
  const cmdHistory = [];
  let cmdHistIdx = -1;
  els.cmdInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { sendCommand(); return; }
    if (e.key === 'ArrowUp' && cmdHistory.length) {
      e.preventDefault();
      cmdHistIdx = cmdHistIdx < 0 ? cmdHistory.length - 1 : Math.max(0, cmdHistIdx - 1);
      els.cmdInput.value = cmdHistory[cmdHistIdx];
    } else if (e.key === 'ArrowDown' && cmdHistIdx >= 0) {
      e.preventDefault();
      cmdHistIdx++;
      if (cmdHistIdx >= cmdHistory.length) { cmdHistIdx = -1; els.cmdInput.value = ''; }
      else els.cmdInput.value = cmdHistory[cmdHistIdx];
    }
  });
  els.cmdSend.addEventListener('click', sendCommand);
  async function sendCommand() {
    const it = instById(S.currentId);
    const cmd = els.cmdInput.value.trim();
    if (!it || !cmd) return;
    els.cmdInput.value = '';
    cmdHistIdx = -1;
    if (cmdHistory[cmdHistory.length - 1] !== cmd) cmdHistory.push(cmd);
    if (cmdHistory.length > 100) cmdHistory.shift();
    try {
      const r = await api('/api/command', { id: it.id, cmd });
      if (!r.ok) toast('指令未发送：服务器未运行');
    } catch (e) { toast('发送失败：' + e.message); }
  }

  /* ================= 启动 / 停止 ================= */
  async function startInstance(id) {
    try {
      const r = await api('/api/start', { id });
      if (r.ok === false && r.needEula) {
        confirmBox({
          title: 'Minecraft EULA',
          text: '启动服务器需要同意 Minecraft EULA（https://aka.ms/MinecraftEULA）。同意并启动吗？',
          okText: '同意并启动',
          onOk: async () => {
            try {
              const r2 = await api('/api/start', { id, acceptEula: true });
              handleStartResult(r2);
            } catch (e) { toast('启动失败：' + e.message); }
          },
        });
        return;
      }
      handleStartResult(r);
    } catch (e) { toast('启动失败：' + e.message); }
  }
  function handleStartResult(r) {
    if (r && r.ok) {
      if (r.needJava) toast(`当前 Java ${r.javaMajor} 低于建议版本 ${r.reqJava}，可能无法正常启动`);
    } else if (r && r.error) {
      toast(r.error);
    }
  }
  async function stopInstance(id) {
    try { await api('/api/stop', { id }); } catch (e) { toast('停止失败：' + e.message); }
  }

  /* ================= 通用确认弹窗 ================= */
  let modalCb = null;
  function confirmBox({ title, text, okText, cancelText, altText, onOk, onCancel, onAlt }) {
    els.modalTitle.textContent = title || '提示';
    els.modalText.textContent = text || '';
    els.modalOk.textContent = okText || '确定';
    els.modalCancel.textContent = cancelText || '取消';
    if (altText) {
      els.modalAlt.style.display = '';
      els.modalAlt.textContent = altText;
    } else {
      els.modalAlt.style.display = 'none';
    }
    modalCb = { onOk, onCancel, onAlt };
    els.modalMask.classList.add('show');
  }
  function closeModal() { els.modalMask.classList.remove('show'); }
  els.modalOk.addEventListener('click', () => {
    closeModal();
    const cb = modalCb; modalCb = null;
    if (cb && cb.onOk) cb.onOk();
  });
  els.modalCancel.addEventListener('click', () => {
    closeModal();
    const cb = modalCb; modalCb = null;
    if (cb && cb.onCancel) cb.onCancel();
  });
  els.modalAlt.addEventListener('click', () => {
    closeModal();
    const cb = modalCb; modalCb = null;
    if (cb && cb.onAlt) cb.onAlt();
  });
  els.modalMask.addEventListener('click', (e) => {
    if (e.target === els.modalMask) { closeModal(); modalCb = null; }
  });

  /* ================= 玩家页 ================= */
  async function loadPlayers() {
    const it = instById(S.currentId);
    if (!it) return;
    try {
      const r = await api('/api/players?id=' + encodeURIComponent(it.id));
      if (!r.ok) return;
      $('#pv-ops').textContent = 'OP：' + (r.ops.length ? r.ops.join('、') : '暂无');
      $('#pv-wl').textContent = '白名单：' + (r.whitelist.length ? r.whitelist.join('、') : '暂无');
      $('#pv-ban').textContent = '封禁：' + (r.banned.length ? r.banned.join('、') : '暂无');
    } catch (e) { /* ignore */ }
  }
  $('#player-actions').addEventListener('click', async (e) => {
    const b = e.target.closest('button[data-pact]');
    if (!b || !S.currentId) return;
    const name = $('#player-name').value.trim();
    const hint = $('#player-hint');
    if (!name) { hint.textContent = '请先填写玩家名'; hint.className = 'hint-line err'; return; }
    try {
      const r = await api('/api/players/action', { id: S.currentId, action: b.dataset.pact, player: name });
      if (r.ok) {
        hint.textContent = '已发送指令：' + r.cmd;
        hint.className = 'hint-line ok';
      } else {
        hint.textContent = r.error || '操作失败';
        hint.className = 'hint-line err';
      }
    } catch (ex) { hint.textContent = '操作失败：' + ex.message; hint.className = 'hint-line err'; }
    setTimeout(loadPlayers, 600);
  });

  /* ================= 配置页 ================= */
  function fillConfigTab() {
    const it = instById(S.currentId);
    if (!it) return;
    $('#cfg-core').textContent = `核心：${it.coreLabel} ${it.mcVersion}`;
    $('#cfg-dir').textContent = `实例目录：${it.dir}`;
    $('#cfg-name').value = it.name || '';
    const sel = $('#cfg-java');
    sel.innerHTML = '<option value="">自动选择（按版本要求）</option>' + S.javaList.map((j) =>
      `<option value="${esc(j.path)}">${esc(j.label)}</option>`).join('');
    sel.value = it.javaPath || '';
    if (sel.value !== (it.javaPath || '')) sel.value = '';
    $('#cfg-maxmem').value = it.maxMemMb;
    $('#cfg-minmem').value = it.minMemMb;
    $('#cfg-jvmargs').value = it.jvmArgs || '';
    $('#cfg-autorestart').checked = !!it.autoRestart;
    $('#cfg-daily-on').checked = !!it.dailyRestartEnabled;
    $('#cfg-daily-time').value = it.dailyRestartTime || '04:00';
    $('#cfg-backup-hours').value = it.backupIntervalHours;
    $('#cfg-backup-keep').value = it.backupKeep;
    $('#cfg-hint').textContent = '';
    $('#cfg-hint').className = 'hint-line';
    $('#cfg-props-filter').value = '';
    loadProps();
  }

  async function loadProps() {
    const it = instById(S.currentId);
    if (!it) return;
    try {
      const r = await api('/api/props?id=' + encodeURIComponent(it.id));
      S.propsEntries = r.ok ? r.entries : [];
      renderProps();
    } catch (e) { S.propsEntries = []; renderProps(); }
  }
  function renderProps() {
    const box = $('#cfg-props');
    const filter = ($('#cfg-props-filter').value || '').trim().toLowerCase();
    box.innerHTML = S.propsEntries.map(([k, v], i) => `
      <div class="prop-row ${filter && !k.toLowerCase().includes(filter) ? 'hidden' : ''}" data-idx="${i}">
        <label>${esc(k)}</label>
        <input class="field" type="text" data-prop-key="${esc(k)}" value="${esc(v)}" spellcheck="false">
      </div>`).join('') || '<div class="list-empty">没有读到 server.properties（服务器首次启动后会自动生成）</div>';
  }
  $('#cfg-props-filter').addEventListener('input', renderProps);
  $('#cfg-props-reload').addEventListener('click', loadProps);

  $('#cfg-save').addEventListener('click', async () => {
    const it = instById(S.currentId);
    if (!it) return;
    const hint = $('#cfg-hint');
    try {
      const body = {
        id: it.id,
        name: $('#cfg-name').value.trim(),
        javaPath: $('#cfg-java').value,
        maxMemMb: parseInt($('#cfg-maxmem').value, 10) || it.maxMemMb,
        minMemMb: parseInt($('#cfg-minmem').value, 10) || it.minMemMb,
        jvmArgs: $('#cfg-jvmargs').value.trim(),
        autoRestart: $('#cfg-autorestart').checked,
        dailyRestartEnabled: $('#cfg-daily-on').checked,
        dailyRestartTime: ($('#cfg-daily-time').value || '04:00').trim(),
        backupIntervalHours: parseInt($('#cfg-backup-hours').value, 10) || 0,
        backupKeep: parseInt($('#cfg-backup-keep').value, 10) || 5,
      };
      const r = await api('/api/instance/update', body);
      if (!r.ok) throw new Error(r.error || '保存失败');
      const entries = $$('#cfg-props input[data-prop-key]').map((inp) => [inp.dataset.propKey, inp.value]);
      if (entries.length) {
        const r2 = await api('/api/props', { id: it.id, entries });
        if (!r2.ok) throw new Error(r2.error || 'server.properties 保存失败');
      }
      hint.textContent = '已保存';
      hint.className = 'hint-line ok';
      await refreshState();
      toast('配置已保存');
    } catch (e) {
      hint.textContent = '保存失败：' + e.message;
      hint.className = 'hint-line err';
    }
  });

  $('#cfg-delete').addEventListener('click', () => {
    const it = instById(S.currentId);
    if (!it) return;
    confirmBox({
      title: '删除实例',
      text: `确定删除实例「${it.name}」吗？\n\n「仅移除记录」会保留实例目录里的文件；「同时删除文件」会把 ${it.dir} 整个删掉，无法恢复。`,
      okText: '仅移除记录',
      altText: '同时删除文件',
      cancelText: '取消',
      onOk: () => deleteInstance(it.id, false),
      onAlt: () => deleteInstance(it.id, true),
    });
  });
  async function deleteInstance(id, deleteFiles) {
    try {
      const r = await api('/api/instance/delete', { id, deleteFiles });
      if (!r.ok) { toast(r.error || '删除失败'); return; }
      toast(deleteFiles ? '实例及文件已删除' : '实例记录已移除');
      S.currentId = null;
      showView('home');
      await refreshState();
    } catch (e) { toast('删除失败：' + e.message); }
  }

  /* ================= 备份页 ================= */
  async function loadBackups() {
    const it = instById(S.currentId);
    if (!it) return;
    const hint = $('#bk-hint');
    try {
      const r = await api('/api/backups?id=' + encodeURIComponent(it.id));
      const list = r.ok ? r.backups : [];
      const box = $('#bk-list');
      if (!list.length) {
        box.innerHTML = '<div class="list-empty">还没有备份。点右上角「立即备份」创建第一个。</div>';
        return;
      }
      box.innerHTML = list.map((b) => `
        <div class="list-row">
          <div class="grow">
            <div class="t">${esc(b.name)}</div>
            <div class="meta-sm">${fmtSize(b.size)} · ${fmtTime(b.mtime)}</div>
          </div>
          <button class="btn sm" data-bk-restore="${esc(b.name)}">恢复</button>
          <button class="btn sm danger" data-bk-delete="${esc(b.name)}">删除</button>
        </div>`).join('');
      if (hint.className.indexOf('err') < 0 && hint.className.indexOf('ok') < 0) hint.textContent = '';
    } catch (e) {
      hint.textContent = '读取备份失败：' + e.message;
      hint.className = 'hint-line err';
    }
  }
  $('#bk-create').addEventListener('click', async () => {
    const it = instById(S.currentId);
    if (!it) return;
    const hint = $('#bk-hint');
    hint.textContent = '正在备份…';
    hint.className = 'hint-line';
    try {
      const r = await api('/api/backup/create', { id: it.id });
      if (!r.ok) throw new Error(r.error || '备份失败');
      hint.textContent = '已创建备份：' + r.name;
      hint.className = 'hint-line ok';
      loadBackups();
    } catch (e) {
      hint.textContent = '备份失败：' + e.message;
      hint.className = 'hint-line err';
    }
  });
  $('#bk-list').addEventListener('click', (e) => {
    const it = instById(S.currentId);
    if (!it) return;
    const rb = e.target.closest('[data-bk-restore]');
    const db = e.target.closest('[data-bk-delete]');
    if (rb) {
      const name = rb.dataset.bkRestore;
      confirmBox({
        title: '恢复备份',
        text: `确定用备份「${name}」覆盖当前实例文件吗？\n恢复前请确保服务器已停止。`,
        okText: '恢复',
        onOk: async () => {
          const hint = $('#bk-hint');
          hint.textContent = '正在恢复…';
          hint.className = 'hint-line';
          try {
            const r = await api('/api/backup/restore', { id: it.id, name });
            if (!r.ok) throw new Error(r.error || '恢复失败');
            hint.textContent = '已恢复备份：' + name;
            hint.className = 'hint-line ok';
            toast('备份已恢复');
          } catch (ex) {
            hint.textContent = '恢复失败：' + ex.message;
            hint.className = 'hint-line err';
          }
        },
      });
    }
    if (db) {
      const name = db.dataset.bkDelete;
      confirmBox({
        title: '删除备份',
        text: `删除备份「${name}」？此操作不可恢复。`,
        okText: '删除',
        onOk: async () => {
          try {
            const r = await api('/api/backup/delete', { id: it.id, name });
            if (!r.ok) throw new Error(r.error || '删除失败');
            loadBackups();
          } catch (ex) {
            const hint = $('#bk-hint');
            hint.textContent = '删除失败：' + ex.message;
            hint.className = 'hint-line err';
          }
        },
      });
    }
  });

  /* ================= 插件 / 模组页 ================= */
  function prepareContentTab() {
    const it = instById(S.currentId);
    if (!it) return;
    const isMod = coreSupportsMods(it.core);
    const supported = coreSupportsPlugins(it.core) || isMod;
    $('#mod-title').textContent = isMod ? '模组' : '插件';
    const hint = $('#mod-hint');
    const q = $('#mod-query');
    const btn = $('#mod-search');
    const list = $('#mod-list');
    const status = $('#mod-status');
    status.textContent = '';
    status.className = 'hint-line';
    q.disabled = !supported;
    btn.disabled = !supported;
    if (!supported) {
      hint.textContent = `当前核心 ${it.coreLabel} 不支持安装插件或模组；可改用 Paper、Purpur、Folia、Leaves、Spigot、Bukkit 或 Fabric。`;
      list.innerHTML = '';
      return;
    }
    hint.textContent = isMod
      ? '从 Modrinth 搜索模组，直接安装到 mods 目录，重启服务器后生效。'
      : '从 Modrinth 搜索插件，直接安装到 plugins 目录，重启服务器后生效。';
    q.placeholder = isMod ? '输入模组名称搜索，例如 Sodium' : '输入插件名称搜索，例如 EssentialsX';
    list.innerHTML = '';
  }
  async function searchMods() {
    const it = instById(S.currentId);
    if (!it || S.modLoading) return;
    S.modLoading = true;
    const status = $('#mod-status');
    const list = $('#mod-list');
    const btn = $('#mod-search');
    btn.disabled = true;
    status.textContent = '正在搜索 Modrinth…';
    status.className = 'hint-line';
    try {
      const q = $('#mod-query').value.trim();
      const r = await api('/api/mods/search?id=' + encodeURIComponent(it.id) + '&q=' + encodeURIComponent(q));
      if (!r.ok) throw new Error(r.error || '搜索失败');
      S.modResults = r.results || [];
      status.textContent = S.modResults.length ? '' : '没有找到匹配的结果';
      if (!S.modResults.length) {
        list.innerHTML = '<div class="list-empty">换个关键词试试</div>';
      } else {
        list.innerHTML = S.modResults.map((m) => `
          <div class="list-row">
            ${m.icon ? `<img class="mod-icon" src="${esc(m.icon)}" alt="" draggable="false" referrerpolicy="no-referrer">` : '<div class="mod-icon"></div>'}
            <div class="grow">
              <div class="t">${esc(m.title)}</div>
              <div class="d">${esc(m.description)}</div>
              <div class="meta-sm">${esc(m.author)} · ${Number(m.downloads || 0).toLocaleString()} 次下载</div>
            </div>
            <button class="btn sm primary" data-mod-install="${esc(m.id)}" data-mod-title="${esc(m.title)}">安装</button>
          </div>`).join('');
      }
    } catch (e) {
      status.textContent = '搜索失败：' + e.message;
      status.className = 'hint-line err';
    } finally {
      S.modLoading = false;
      btn.disabled = false;
    }
  }
  $('#mod-search').addEventListener('click', searchMods);
  $('#mod-query').addEventListener('keydown', (e) => { if (e.key === 'Enter') searchMods(); });
  $('#mod-list').addEventListener('click', async (e) => {
    const b = e.target.closest('[data-mod-install]');
    if (!b || !S.currentId) return;
    const status = $('#mod-status');
    b.disabled = true;
    const old = b.textContent;
    b.textContent = '安装中…';
    status.textContent = '正在查找适配版本并下载…';
    status.className = 'hint-line';
    try {
      const r = await api('/api/mods/install', { id: S.currentId, projectId: b.dataset.modInstall });
      if (!r.ok) throw new Error(r.error || '安装失败');
      status.textContent = `已安装 ${r.filename}` + (r.fallback ? '（没有精确匹配当前版本的版本，装的是最新适配版）' : '') + '，重启服务器后生效。';
      status.className = 'hint-line ok';
      b.textContent = '已安装';
    } catch (ex) {
      status.textContent = '安装失败：' + ex.message;
      status.className = 'hint-line err';
      b.disabled = false;
      b.textContent = old;
    }
  });

  /* ================= 穿透页 ================= */
  async function fillTunnelTab() {
    const it = instById(S.currentId);
    if (!it) return;
    $('#tn-inner').value = it.port || '25565';
    $('#tn-outer').value = it.port || '25565';
    $('#frp-server').value = it.frpServer || '';
    $('#frp-port').value = it.frpServerPort || 7000;
    $('#frp-token').value = it.frpToken || '';
    $('#frp-remote').value = it.frpRemotePort || '';
    $('#frp-log').textContent = '';
    updateFrpState(!!it.frpRunning);
    try {
      const r = await api('/api/tunnel/info?id=' + encodeURIComponent(it.id));
      if (r.ok) {
        $('#tn-local').textContent = '本机内网 IP：' + (r.localIp || '未知');
        updateFrpState(!!r.frpRunning);
      }
    } catch (e) { /* ignore */ }
  }
  function updateFrpState(running) {
    const el = $('#frp-state');
    el.textContent = running ? '穿透运行中' : '未启动';
    el.className = 'hint-line ' + (running ? 'ok' : '');
    const it = instById(S.currentId);
    if (it) it.frpRunning = running;
  }
  function setTunnelHint(text, cls) {
    const h = $('#tn-upnp-hint');
    h.textContent = text;
    h.className = 'hint-line ' + (cls || '');
  }
  $('#tn-detect').addEventListener('click', async () => {
    setTunnelHint('正在检测公网 IP…', '');
    try {
      const r = await api('/api/tunnel/upnp', { action: 'detect' });
      if (!r.ok) throw new Error(r.error || '检测失败');
      $('#tn-local').textContent = '本机内网 IP：' + (r.localIp || '未知');
      setTunnelHint(r.publicIp ? ('公网 IP：' + r.publicIp) : (r.warn || '路由器未返回公网 IP'), r.publicIp ? 'ok' : 'err');
    } catch (e) { setTunnelHint('检测失败：' + e.message, 'err'); }
  });
  $('#tn-map').addEventListener('click', async () => {
    const innerPort = parseInt($('#tn-inner').value, 10) || 25565;
    const outerPort = parseInt($('#tn-outer').value, 10) || innerPort;
    setTunnelHint('正在添加端口映射…', '');
    try {
      const r = await api('/api/tunnel/upnp', { action: 'map', innerPort, outerPort });
      if (!r.ok) throw new Error(r.error || '映射失败');
      setTunnelHint(`映射成功：${r.externalIp}:${r.externalPort} → ${r.localIp}:${r.innerPort}`, 'ok');
    } catch (e) { setTunnelHint('映射失败：' + e.message, 'err'); }
  });
  $('#tn-unmap').addEventListener('click', async () => {
    const outerPort = parseInt($('#tn-outer').value, 10) || 25565;
    setTunnelHint('正在移除映射…', '');
    try {
      const r = await api('/api/tunnel/upnp', { action: 'unmap', outerPort });
      if (!r.ok) throw new Error(r.error || '移除失败');
      setTunnelHint('已移除端口映射（端口 ' + outerPort + '）', 'ok');
    } catch (e) { setTunnelHint('移除失败：' + e.message, 'err'); }
  });
  $('#frp-start').addEventListener('click', async () => {
    const it = instById(S.currentId);
    if (!it) return;
    const body = {
      id: it.id,
      server: $('#frp-server').value.trim(),
      serverPort: parseInt($('#frp-port').value, 10) || 7000,
      token: $('#frp-token').value.trim(),
      remotePort: parseInt($('#frp-remote').value, 10) || 0,
    };
    if (!body.server) { updateFrpState(false); $('#frp-state').textContent = '请填写 frps 地址'; $('#frp-state').className = 'hint-line err'; return; }
    const log = $('#frp-log');
    log.textContent = '正在准备 frpc…\n';
    $('#frp-start').disabled = true;
    try {
      const r = await api('/api/frp/start', body);
      if (!r.ok) throw new Error(r.error || '启动失败');
      updateFrpState(true);
      log.textContent += `已连接 ${body.server}:${body.serverPort}，本机 ${r.localPort} → 远程 ${r.remotePort}\n`;
    } catch (e) {
      updateFrpState(false);
      $('#frp-state').textContent = '启动失败：' + e.message;
      $('#frp-state').className = 'hint-line err';
    } finally {
      $('#frp-start').disabled = false;
    }
  });
  $('#frp-stop').addEventListener('click', async () => {
    const it = instById(S.currentId);
    if (!it) return;
    try {
      const r = await api('/api/frp/stop', { id: it.id });
      if (!r.ok) throw new Error(r.error || '停止失败');
      updateFrpState(false);
    } catch (e) {
      $('#frp-state').textContent = '停止失败：' + e.message;
      $('#frp-state').className = 'hint-line err';
    }
  });

  /* ================= 设置页 ================= */
  function fillSettingsForm() {
    const s = S.settings;
    if (!s) return;
    $('#st-mem').value = s.defaultMaxMemMb;
    $('#st-font').value = String(s.consoleFontSize);
    $('#st-autorestart').checked = !!s.defaultAutoRestart;
    $('#st-bmcl').checked = !!s.useBmcl;
    $('#st-tuna').checked = !!s.preferTunaJava;
    $('#st-reduce').checked = !!s.reduceMotion;
    $('#st-confirm').checked = !!s.confirmOnExit;
    const bgOn = s.bgEnabled !== false;
    const op = Number.isFinite(Number(s.bgOpacity)) ? Number(s.bgOpacity) : 45;
    $('#st-bg').checked = bgOn;
    $('#st-bg-opacity').value = String(op);
    $('#st-bg-opacity-val').textContent = op + '%';
    $('#st-bg-opacity').disabled = !bgOn;
  }
  $('#st-bg').addEventListener('change', () => {
    $('#st-bg-opacity').disabled = !$('#st-bg').checked;
    S.settings = Object.assign({}, S.settings || {}, { bgEnabled: $('#st-bg').checked });
    applyAppearance();
  });
  $('#st-bg-opacity').addEventListener('input', () => {
    const v = parseInt($('#st-bg-opacity').value, 10) || 0;
    $('#st-bg-opacity-val').textContent = v + '%';
    S.settings = Object.assign({}, S.settings || {}, { bgOpacity: v });
    applyAppearance();
  });
  $('#st-save').addEventListener('click', async () => {
    const hint = $('#st-hint');
    try {
      const r = await api('/api/settings', {
        defaultMaxMemMb: parseInt($('#st-mem').value, 10) || 2048,
        consoleFontSize: parseInt($('#st-font').value, 10) || 13,
        defaultAutoRestart: $('#st-autorestart').checked,
        useBmcl: $('#st-bmcl').checked,
        preferTunaJava: $('#st-tuna').checked,
        reduceMotion: $('#st-reduce').checked,
        confirmOnExit: $('#st-confirm').checked,
        bgEnabled: $('#st-bg').checked,
        bgOpacity: parseInt($('#st-bg-opacity').value, 10) || 0,
      });
      if (!r.ok) throw new Error(r.error || '保存失败');
      await loadSettings();
      applyReduceMotion();
      applyAppearance();
      fillSettingsForm();
      hint.textContent = '设置已保存';
      hint.className = 'hint-line ok';
    } catch (e) {
      hint.textContent = '保存失败：' + e.message;
      hint.className = 'hint-line err';
    }
  });

  /* ================= Java 下载（设置页 + 向导） ================= */
  const JD = { busy: false, feature: 0, status: '', done: 0, total: -1, error: '' };

  async function downloadJava(feature) {
    if (JD.busy) return;
    JD.busy = true;
    JD.feature = feature;
    JD.status = '正在获取 Java ' + feature + ' 下载地址…';
    JD.done = 0;
    JD.total = -1;
    JD.error = '';
    renderJavaGrab();
    paintJavaProgress();
    try {
      const r = await api('/api/java/download', { feature });
      if (!r.ok) throw new Error(r.error || '下载失败');
      JD.busy = false;
      JD.error = '';
      JD.status = 'Java ' + feature + ' 已就绪';
      await refreshState();
      if (els.wizMask.classList.contains('show') && W.step === 3) fillWizJava(r.path || '');
      toast('Java ' + feature + ' 安装完成');
    } catch (e) {
      JD.busy = false;
      JD.status = '';
      JD.error = e.message || String(e);
    }
    renderJavaGrab();
    paintJavaProgress();
  }

  function applyJavaEvent(m) {
    if (m.phase === 'start') {
      JD.busy = true;
      JD.feature = m.feature;
      JD.status = m.status || ('正在下载 Java ' + m.feature + '…');
      JD.done = 0;
      JD.total = -1;
      JD.error = '';
    } else if (m.phase === 'progress') {
      if (m.status) JD.status = m.status;
      JD.done = Number(m.done) || 0;
      JD.total = Number(m.total);
    } else if (m.phase === 'done') {
      JD.busy = false;
      JD.error = '';
      JD.status = m.status || ('Java ' + m.feature + ' 已就绪');
      refreshState().catch(() => {});
    } else if (m.phase === 'error') {
      JD.busy = false;
      JD.status = '';
      JD.error = m.error || m.status || '下载失败';
    }
    renderJavaGrab();
    paintJavaProgress();
  }

  function renderJavaGrab() {
    if (!els.wizJavaGrab) return;
    const req = reqJava(W.version);
    const picked = pickJava(S.javaList, req);
    const usable = !!(picked && picked.major >= req);
    let html = '';
    if (!usable) {
      html = `<span class="hint-line err" style="padding:0">缺少 Java ${req}，可直接下载：</span>`
        + `<button class="btn sm primary" data-java-grab="${req}" ${JD.busy ? 'disabled' : ''}>下载 Java ${req}（约 100–200 MB）</button>`;
    } else if (JD.busy && JD.feature) {
      html = `<span class="hint-line" style="padding:0">正在下载 Java ${JD.feature}…</span>`;
    }
    els.wizJavaGrab.innerHTML = html;
  }

  function paintJavaProgress() {
    const shown = JD.busy || !!JD.status || !!JD.error;
    const pct = JD.total > 0 ? Math.min(100, Math.floor(JD.done * 100 / JD.total)) : -1;
    // 设置页
    const wrap = $('#java-dl-progress');
    const bar = $('#java-dl-bar');
    const hint = $('#java-dl-hint');
    if (wrap && bar && hint) {
      wrap.classList.toggle('hidden', !shown);
      bar.classList.toggle('indet', JD.busy && pct < 0);
      bar.style.width = pct >= 0 ? pct + '%' : '';
      if (JD.error) {
        hint.textContent = '下载失败：' + JD.error;
        hint.className = 'hint-line err';
      } else {
        hint.textContent = JD.status ? (JD.status + (pct >= 0 ? '  ' + pct + '%' : '')) : '';
        hint.className = 'hint-line' + (!JD.busy && JD.status ? ' ok' : '');
      }
      $$('#settings-java-grab [data-java-grab]').forEach((b) => { b.disabled = JD.busy; });
    }
    // 向导第 3 步
    if (els.wizJavaProgress && els.wizJavaBar && els.wizJavaStatus) {
      els.wizJavaProgress.classList.toggle('hidden', !shown);
      els.wizJavaBar.classList.toggle('indet', JD.busy && pct < 0);
      els.wizJavaBar.style.width = pct >= 0 ? pct + '%' : '';
      if (JD.error) {
        els.wizJavaStatus.textContent = '下载失败：' + JD.error;
        els.wizJavaStatus.className = 'wiz-status err';
      } else {
        els.wizJavaStatus.textContent = JD.status ? (JD.status + (pct >= 0 ? '  ' + pct + '%' : '')) : '';
        els.wizJavaStatus.className = 'wiz-status';
      }
    }
  }

  $('#settings-java-grab').addEventListener('click', (e) => {
    const b = e.target.closest('[data-java-grab]');
    if (!b || b.disabled) return;
    downloadJava(parseInt(b.dataset.javaGrab, 10));
  });
  els.wizJavaGrab.addEventListener('click', (e) => {
    const b = e.target.closest('[data-java-grab]');
    if (!b || b.disabled) return;
    downloadJava(parseInt(b.dataset.javaGrab, 10));
  });
  $('#java-refresh').addEventListener('click', async () => {
    const hint = $('#java-dl-hint');
    try {
      const r = await api('/api/java/refresh', {});
      if (!r.ok) throw new Error(r.error || '检测失败');
      S.javas = r.javas || [];
      S.javaList = r.javaList || [];
      renderPages();
      renderJavaGrab();
      hint.textContent = '已重新检测 Java';
      hint.className = 'hint-line ok';
    } catch (e) {
      hint.textContent = '重新检测失败：' + e.message;
      hint.className = 'hint-line err';
    }
  });

  /* ================= 关于 / 页面渲染 / 赞助 ================= */
  const sponsorState = { loaded: false, list: [], data: null };

  function renderPages() {
    $('#about-ver').textContent = '版本 ' + (S.version || '—');
    $('#about-author-name').textContent = S.author || '锋梓君';
    $('#settings-java').textContent = S.javas.length ? ('已检测到：' + S.javas.join(' / ')) : '未检测到可用的 Java';
    $('#settings-dir').textContent = '数据目录：' + (S.dataDir || '—');
  }
  function openExternal(url) {
    if (!url) return;
    if (window.flint && window.flint.openExternal) window.flint.openExternal(url);
    else window.open(url, '_blank');
  }
  async function loadSponsors() {
    if (sponsorState.loaded) return;
    sponsorState.loaded = true;
    try {
      const r = await fetch('sponsors.json', { cache: 'no-store' });
      if (r.ok) sponsorState.data = await r.json();
    } catch (e) { sponsorState.data = null; }
    renderSponsors();
  }
  function renderSponsors() {
    const d = sponsorState.data || {};
    const list = Array.isArray(d.sponsors) ? d.sponsors.slice() : [];
    $('#sponsor-title').textContent = d.title || '赞助';
    $('#sponsor-tag').textContent = d.subtitle || '软件制作不易，您的支持就是我们的动力！';
    const wall = $('#sponsor-wall');
    const tierName = (s) => s.tier === 'gold' ? '金牌赞助者' : (s.tier === 'silver' ? '银牌赞助者' : '赞助者');
    const fmtAmt = (n) => '¥' + Number(n || 0).toLocaleString();
    const cards = list
      .sort((a, b) => Number(b.amount || 0) - Number(a.amount || 0))
      .map((s) => {
        const gold = s.tier === 'gold';
        const av = s.avatar
          ? `<img class="sp-avatar" src="${esc(s.avatar)}" alt="" draggable="false" referrerpolicy="no-referrer">`
          : `<span class="sp-avatar">${esc((s.name || '?').slice(0, 1))}</span>`;
        return `
        <div class="sp-card ${gold ? 'gold' : ''}">
          ${av}
          <div class="sp-info">
            <div class="sp-name">${gold ? ic.crown : ''}${esc(s.name || '匿名')}</div>
            <div class="sp-tier">${esc(s.note || tierName(s))}</div>
          </div>
          <div class="sp-amt">${fmtAmt(s.amount)}</div>
        </div>`;
      }).join('');
    wall.innerHTML = cards || `
      <div class="sp-empty">
        <img src="afdian_qr.png" alt="" draggable="false">
        <div>
          <div class="t">还没有赞助记录</div>
          <div class="d">用爱发电扫一扫右侧二维码，或点击「前往赞助」支持作者。名单可在 sponsors.json 里维护。</div>
        </div>
      </div>`;
  }
  function sponsorUrl() {
    return (sponsorState.data && sponsorState.data.afdianUrl) || S.afdian || '';
  }
  $('#about-sponsor-btn').addEventListener('click', () => openExternal(sponsorUrl()));
  $('#sponsor-afdian').addEventListener('click', () => openExternal(sponsorUrl()));
  $('#sponsor-go').addEventListener('click', () => openExternal(sponsorUrl()));
  $('#about-github').addEventListener('click', () => openExternal(S.github || 'https://github.com/FengZins/Flint'));

  /* ================= 新建实例向导 ================= */
  $('#btn-new').addEventListener('click', () => openWizard());

  const W = {
    step: 1,
    cat: null,
    core: null,
    versions: [],
    version: '',
    versionCache: {},
    loadingVersions: false,
    dirTouched: false,
    nameTouched: false,
    installing: false,
  };

  function openWizard() {
    W.step = 1;
    W.cat = null;
    W.core = null;
    W.versions = [];
    W.version = '';
    W.loadingVersions = false;
    W.dirTouched = false;
    W.nameTouched = false;
    W.installing = false;
    S.installStatus = { phase: '', status: '', done: 0, total: -1, error: '' };
    renderWizCats();
    renderWizCores();
    $('#wiz-name').value = '';
    $('#wiz-dir').value = '';
    $('#wiz-jvm').value = '';
    els.wizJava.innerHTML = '';
    els.wizVersion.innerHTML = '';
    els.wizMem.value = (S.settings && S.settings.defaultMaxMemMb) || 2048;
    els.wizMask.classList.add('show');
    updateWizard(0);
    if (!S.settings) {
      loadSettings().then(() => {
        if (!els.wizMem.value || els.wizMem.value === '2048') {
          els.wizMem.value = (S.settings && S.settings.defaultMaxMemMb) || 2048;
        }
      });
    }
    if (!S.instances.length && !S.dataDir) refreshState().catch(() => {});
  }

  function renderWizCats() {
    els.wizCats.innerHTML = CATEGORIES.map((c) => `
      <button class="cat-card ${W.cat === c.id ? 'sel' : ''}" data-cat="${c.id}">
        <span class="cat-glyph">${c.glyph}</span>
        <span class="cat-txt">
          <span class="cat-t">${esc(c.label)}</span>
          <span class="cat-d" style="display:block">${esc(c.desc)}</span>
        </span>
        ${ic.chev}
      </button>`).join('');
  }
  els.wizCats.addEventListener('click', (e) => {
    const b = e.target.closest('.cat-card');
    if (!b || W.installing) return;
    W.cat = b.dataset.cat;
    const cat = catById(W.cat);
    W.core = cat.rec || cat.cores[0];
    renderWizCats();
    renderWizCores();
    updateWizard();
  });

  function renderWizCores() {
    if (!W.cat) { els.wizCores.innerHTML = ''; return; }
    const cat = catById(W.cat);
    if (cat.cores.length === 1) {
      const c = coreInfo(cat.cores[0]);
      els.wizCores.innerHTML = `
        <button class="core-row single sel" style="grid-column: 1 / -1" data-core="${c.id}">
          <span class="core-radio"></span>
          <span class="cinfo"><span class="ct">${esc(c.label)}（${esc(cat.label)}）</span>
          <span class="cd" style="display:block">${esc(c.blurb)}</span></span>
        </button>`;
      return;
    }
    els.wizCores.innerHTML = cat.cores.map((id) => {
      const c = coreInfo(id);
      return `
      <button class="core-row ${W.core === id ? 'sel' : ''}" data-core="${c.id}">
        <span class="core-radio"></span>
        <span class="cinfo">
          <span class="ct">${esc(c.label)} <span style="font-weight:400;color:var(--faint);font-size:11.5px">· ${esc(c.blurb)}</span></span>
          <span class="cd" style="display:block">${esc(c.rec)}</span>
        </span>
      </button>`;
    }).join('');
  }
  els.wizCores.addEventListener('click', (e) => {
    const b = e.target.closest('.core-row');
    if (!b || W.installing) return;
    const cat = catById(W.cat);
    if (cat.cores.length === 1) return;
    W.core = b.dataset.core;
    renderWizCores();
    updateWizard();
    // 切换核心后必须重新拉对应核心的版本列表（之前沿用了上一个核心的列表，选 Forge 会显示成 Fabric 的版本）
    loadWizVersions();
  });

  function safeDirName(name) {
    let s = (name || '').trim().replace(/[\\/:*?"<>|]/g, '');
    if (!s) s = 'server';
    if (s.length > 40) s = s.substring(0, 40);
    return s;
  }
  function autoName() {
    const c = coreInfo(W.core);
    return c.label + ' 服务器';
  }
  function autoDir() {
    const base = S.dataDir || '';
    return base + '\\servers\\' + safeDirName(els.wizName.value || autoName());
  }
  els.wizName.addEventListener('input', () => {
    W.nameTouched = true;
    if (!W.dirTouched) els.wizDir.value = autoDir();
  });
  els.wizDir.addEventListener('input', () => { W.dirTouched = true; });

  async function loadWizVersions() {
    const core = W.core;
    if (!core) return;
    W.loadingVersions = true;
    W.versions = [];
    W.version = '';
    els.wizVersion.innerHTML = '<option value="">正在获取版本列表…</option>';
    els.wizVersion.disabled = true;
    els.wizStep2Hint.textContent = '';
    els.wizStep2Hint.className = 'hint-line';
    try {
      let vs = W.versionCache[core];
      if (!vs) {
        const r = await api('/api/versions?core=' + encodeURIComponent(core));
        if (!r.ok) throw new Error(r.error || '获取版本失败');
        vs = r.versions || [];
        W.versionCache[core] = vs;
      }
      if (W.core !== core) return;
      W.versions = vs;
      if (!vs.length) {
        els.wizVersion.innerHTML = '<option value="">没有可用版本</option>';
        els.wizStep2Hint.textContent = '这个核心暂时没有获取到版本，请检查网络后重试。';
        els.wizStep2Hint.className = 'hint-line err';
      } else {
        els.wizVersion.innerHTML = vs.map((v) => `<option value="${esc(v)}">${esc(v)}</option>`).join('');
        W.version = vs[0];
      }
    } catch (e) {
      if (W.core !== core) return;
      els.wizVersion.innerHTML = '<option value="">获取失败</option>';
      W.versions = [];
      els.wizStep2Hint.textContent = '获取版本失败：' + e.message;
      els.wizStep2Hint.className = 'hint-line err';
    } finally {
      W.loadingVersions = false;
      els.wizVersion.disabled = false;
      updateWizard();
    }
  }
  els.wizVersion.addEventListener('change', () => {
    W.version = els.wizVersion.value;
    updateWizard();
  });

  function fillWizJava(preferPath) {
    const req = reqJava(W.version);
    const sel = els.wizJava;
    const core = coreInfo(W.core);
    els.wizCoreSummary.textContent = core.label.toLowerCase() + '-' + (W.version || '—');
    els.wizJavaBanner.textContent = '根据你的选择，推荐 Java ' + req + ' 及以上（' + core.label + ' ' + (W.version || '') + '）。';
    sel.innerHTML = S.javaList.map((j) =>
      `<option value="${esc(j.path)}">${esc(j.label)}（Java ${j.major}）</option>`).join('');
    const hint = els.wizStep3Hint;
    if (!S.javaList.length) {
      sel.innerHTML = '<option value="">未检测到 Java</option>';
      hint.textContent = `本机还没有可用的 Java ${req}，点击下面的按钮直接下载。`;
      hint.className = 'hint-line err';
    } else {
      const pick = pickJava(S.javaList, req);
      const chosen = (preferPath && S.javaList.find((j) => j.path === preferPath)) || pick || S.javaList[0];
      sel.value = chosen ? chosen.path : '';
      if (pick && pick.major >= req) {
        hint.textContent = `已自动选择 Java ${chosen.major}` + (preferPath ? '（刚下载的运行时）' : '') + '，后续可随时在「配置」里更改。';
        hint.className = 'hint-line';
      } else {
        hint.textContent = `本机缺少合适的 Java：${W.version} 需要 Java ${req}+，当前检测到的版本偏低，可能无法启动。`;
        hint.className = 'hint-line err';
      }
    }
    renderJavaGrab();
    paintJavaProgress();
  }

  let lastWizStep = 1;
  function updateWizard(prev) {
    const prevStep = typeof prev === 'number' ? prev : lastWizStep;
    const activeChanged = prevStep !== W.step;
    lastWizStep = W.step;
    $$('.wiz-pane').forEach((p) => {
      const on = Number(p.dataset.wpane) === W.step;
      p.classList.toggle('active', on);
      if (on && activeChanged) {
        p.classList.remove('anim', 'back');
        void p.offsetWidth;
        if (W.step < prevStep) p.classList.add('back');
        p.classList.add('anim');
      }
    });
    $$('#wiz-steps .ws').forEach((s) => {
      const n = Number(s.dataset.s);
      s.classList.toggle('active', n === W.step);
      s.classList.toggle('done', n < W.step);
    });
    els.wizPrev.style.visibility = W.step === 1 ? 'hidden' : 'visible';
    els.wizPrev.disabled = W.installing;
    if (W.installing) {
      els.wizNext.textContent = '安装中…';
      els.wizNext.disabled = true;
    } else if (W.step === 4) {
      els.wizNext.textContent = '开始安装';
      els.wizNext.disabled = false;
    } else {
      els.wizNext.textContent = '下一步';
      els.wizNext.disabled = false;
    }
    if (W.step === 1) els.wizNext.disabled = !W.cat;

    if (W.step === 2) {
      els.wizNext.disabled = W.loadingVersions || !W.version;
      if (!W.nameTouched && !els.wizName.value) {
        els.wizName.value = autoName();
        if (!W.dirTouched) els.wizDir.value = autoDir();
      } else if (!W.dirTouched) {
        els.wizDir.value = autoDir();
      }
    }
    if (W.step === 3) {
      els.wizNext.disabled = !els.wizJava.value;
      const mem = parseInt(els.wizMem.value, 10);
      if (!(mem > 0)) els.wizNext.disabled = true;
    }
    if (W.step === 4) renderWizSummary();
  }

  function renderWizSummary() {
    const c = coreInfo(W.core);
    const javaOpt = els.wizJava.options[els.wizJava.selectedIndex];
    els.wizSummary.innerHTML = `
      <dt>实例名称</dt><dd>${esc(els.wizName.value.trim() || '—')}</dd>
      <dt>核心</dt><dd>${esc(c.label)} ${esc(W.version)}</dd>
      <dt>实例目录</dt><dd>${esc(els.wizDir.value.trim() || '—')}</dd>
      <dt>Java</dt><dd>${esc(javaOpt ? javaOpt.textContent : '—')}</dd>
      <dt>最大内存</dt><dd>${esc(els.wizMem.value)} MB</dd>
      <dt>JVM 参数</dt><dd>${esc(els.wizJvm.value.trim() || '（无）')}</dd>`;
    els.wizProgressWrap.classList.add('hidden');
    els.wizStatus.textContent = '等待开始';
    els.wizStatus.className = 'wiz-status';
    els.wizBar.style.width = '0%';
    els.wizBar.classList.remove('indet');
  }

  function applyInstallEvent(m) {
    if (!W.installing) return;
    if (m.phase === 'start') {
      els.wizProgressWrap.classList.remove('hidden');
      els.wizBar.classList.add('indet');
      els.wizStatus.textContent = '准备中…';
      els.wizStatus.className = 'wiz-status';
    } else if (m.phase === 'progress') {
      els.wizProgressWrap.classList.remove('hidden');
      const total = Number(m.total || -1);
      if (total > 0) {
        const pct = Math.min(100, Math.floor(Number(m.done || 0) * 100 / total));
        els.wizBar.classList.remove('indet');
        els.wizBar.style.width = pct + '%';
        els.wizStatus.textContent = (m.status || '正在下载…') + '  ' + pct + '%';
      } else {
        els.wizBar.classList.add('indet');
        els.wizStatus.textContent = m.status || '正在下载…';
      }
      els.wizStatus.className = 'wiz-status';
    } else if (m.phase === 'error') {
      els.wizBar.classList.remove('indet');
      els.wizStatus.textContent = '安装失败：' + (m.error || m.status || '未知错误');
      els.wizStatus.className = 'wiz-status err';
    }
  }

  els.wizPrev.addEventListener('click', () => {
    if (W.installing) return;
    if (W.step > 1) {
      W.step--;
      if (W.step === 3) fillWizJava();
      updateWizard();
    }
  });
  els.wizCancel.addEventListener('click', () => {
    els.wizMask.classList.remove('show');
    if (W.installing) toast('安装仍在后台继续，完成后会提示');
  });
  els.wizMask.addEventListener('click', (e) => {
    if (e.target === els.wizMask && !W.installing) els.wizMask.classList.remove('show');
  });

  els.wizNext.addEventListener('click', async () => {
    if (W.installing) return;
    if (W.step === 1) {
      if (!W.cat) return;
      W.step = 2;
      updateWizard();
      loadWizVersions();
      return;
    }
    if (W.step === 2) {
      if (!els.wizName.value.trim()) { els.wizStep2Hint.textContent = '请填写实例名称'; els.wizStep2Hint.className = 'hint-line err'; return; }
      if (!W.version) { els.wizStep2Hint.textContent = '请选择游戏版本'; els.wizStep2Hint.className = 'hint-line err'; return; }
      if (!els.wizDir.value.trim()) { els.wizStep2Hint.textContent = '请填写实例目录'; els.wizStep2Hint.className = 'hint-line err'; return; }
      W.step = 3;
      fillWizJava();
      updateWizard();
      return;
    }
    if (W.step === 3) {
      const mem = parseInt(els.wizMem.value, 10);
      if (!(mem >= 256)) { els.wizStep3Hint.textContent = '最大内存至少 256 MB'; els.wizStep3Hint.className = 'hint-line err'; return; }
      if (!els.wizJava.value) { els.wizStep3Hint.textContent = '请选择 Java 运行时'; els.wizStep3Hint.className = 'hint-line err'; return; }
      W.step = 4;
      updateWizard();
      return;
    }
    if (W.step === 4) doInstall();
  });

  async function doInstall() {
    W.installing = true;
    S.installStatus = { phase: 'start', status: '准备中…', done: 0, total: -1, error: '' };
    els.wizProgressWrap.classList.remove('hidden');
    els.wizBar.classList.add('indet');
    els.wizStatus.textContent = '准备中…';
    els.wizStatus.className = 'wiz-status';
    updateWizard();
    const body = {
      name: els.wizName.value.trim(),
      core: W.core,
      version: W.version,
      dir: els.wizDir.value.trim(),
      javaPath: els.wizJava.value,
      memMb: parseInt(els.wizMem.value, 10) || 2048,
      jvmArgs: els.wizJvm.value.trim(),
    };
    try {
      const r = await api('/api/create', body);
      if (!r.ok) throw new Error(r.error || '安装失败');
      W.installing = false;
      els.wizMask.classList.remove('show');
      toast('实例已创建');
      await refreshState();
      if (r.id) openInstance(r.id);
    } catch (e) {
      W.installing = false;
      els.wizBar.classList.remove('indet');
      els.wizStatus.textContent = '安装失败：' + e.message;
      els.wizStatus.className = 'wiz-status err';
      updateWizard();
    }
  }

  /* ================= SSE ================= */
  function connectSSE() {
    if (S.es) S.es.close();
    const es = new EventSource('/api/events');
    S.es = es;
    es.onmessage = (ev) => {
      let m;
      try { m = JSON.parse(ev.data); } catch (e) { return; }
      if (m.type === 'log') {
        let arr = S.logs.get(m.id);
        if (!arr) { arr = []; S.logs.set(m.id, arr); }
        arr.push({ text: m.text, kind: m.kind, time: m.time });
        if (arr.length > 3000) arr.splice(0, arr.length - 3000);
        if (S.view === 'instance' && S.currentId === m.id && S.tab === 'console') appendConsoleLine(m);
      } else if (m.type === 'state') {
        updateInstanceState(m.id, m.state);
        refreshState().catch(() => {});
      } else if (m.type === 'install') {
        applyInstallEvent(m);
        applyPackInstall(m);
        if (m.phase === 'done' && !W.installing) {
          refreshState().catch(() => {});
        }
      } else if (m.type === 'frp') {
        updateFrpState(!!m.running);
        const log = $('#frp-log');
        log.textContent += m.running ? '[frpc] 已启动\n' : '[frpc] 已停止\n';
      } else if (m.type === 'frp-progress') {
        if (S.currentId === m.id) {
          const log = $('#frp-log');
          log.textContent += '[frpc] ' + m.status + '\n';
        }
      } else if (m.type === 'frp-log') {
        if (S.currentId === m.id) {
          const log = $('#frp-log');
          log.textContent += m.text + '\n';
          log.scrollTop = log.scrollHeight;
        }
      } else if (m.type === 'java') {
        applyJavaEvent(m);
      } else if (m.type === 'notice') {
        if (m.text) toast(m.text);
      } else if (m.type === 'backup') {
        if (S.view === 'instance' && S.currentId === m.id && S.tab === 'backups') loadBackups();
      }
    };
  }

  /* ================= 每秒刷新运行时长 ================= */
  setInterval(() => {
    let changed = false;
    for (const it of S.instances) {
      if (it.state === 'RUNNING') { it.uptime = (it.uptime || 0) + 1; changed = true; }
    }
    if (changed && S.view === 'instance') renderInstance();
  }, 1000);

  /* ================= Electron 窗口控制 ================= */
  function initShell() {
    if (!window.flint || !window.flint.win) return;
    document.body.classList.add('is-electron');
    $('#wc-min').addEventListener('click', () => window.flint.win.min());
    $('#wc-max').addEventListener('click', () => window.flint.win.toggleMax());
    $('#wc-close').addEventListener('click', () => window.flint.win.close());
  }

  /* ================= 扩展功能：目录 / 端口 / 图标 / 快捷指令 / 整合包 ================= */
  $('#cmd-chips').addEventListener('click', async (e) => {
    const b = e.target.closest('.chip');
    if (!b || !S.currentId) return;
    const it = instById(S.currentId);
    const cmd = b.dataset.cmd || '';
    if (cmd.endsWith(' ')) { els.cmdInput.value = cmd; els.cmdInput.focus(); return; }
    if (!it || it.state !== 'RUNNING') { toast('服务器未运行，指令不会生效'); return; }
    els.cmdInput.value = cmd;
    sendCommand();
  });

  async function openDirApi(body) {
    try {
      const r = await api('/api/open', body);
      if (!r.ok) toast(r.error || '无法打开目录');
    } catch (e) { toast('打开目录失败：' + e.message); }
  }
  $('#inst-open-dir').addEventListener('click', () => { if (S.currentId) openDirApi({ kind: 'instance', id: S.currentId }); });
  $('#cfg-open-dir').addEventListener('click', () => { if (S.currentId) openDirApi({ kind: 'instance', id: S.currentId }); });
  $('#settings-open-data').addEventListener('click', () => openDirApi({ kind: 'data' }));

  $('#cfg-check-port').addEventListener('click', async () => {
    const hint = $('#cfg-port-hint');
    if (!S.currentId) return;
    hint.textContent = '检测中…';
    try {
      const pr = await api('/api/props?id=' + encodeURIComponent(S.currentId));
      let port = 25565;
      if (pr && pr.entries) {
        for (const kv of pr.entries) { if (kv[0] === 'server-port') port = parseInt(kv[1], 10) || 25565; }
      }
      const r = await api('/api/port/check', { port });
      if (!r.ok) { hint.textContent = r.error || '检测失败'; return; }
      if (r.free) { hint.textContent = `端口 ${port} 空闲，可以使用`; return; }
      if (!r.suggest) { hint.textContent = `端口 ${port} 已被占用，请手动更换`; return; }
      hint.textContent = `端口 ${port} 已被占用`;
      confirmBox({
        title: '端口已被占用',
        text: `端口 ${port} 当前被其他程序占用。\n检测到 ${r.suggest} 空闲，是否把 server-port 改为 ${r.suggest}？（重启服务器后生效）`,
        okText: `改用 ${r.suggest}`,
        cancelText: '不改',
        onOk: async () => {
          try {
            const sr = await api('/api/props', { id: S.currentId, entries: [['server-port', String(r.suggest)]] });
            if (sr.ok) { toast(`端口已改为 ${r.suggest}，重启服务器生效`); $('#cfg-props-reload').click(); }
            else toast(sr.error || '写入失败');
          } catch (err) { toast('写入失败：' + err.message); }
        },
      });
    } catch (e) { hint.textContent = '检测失败：' + e.message; }
  });

  // 服务端图标
  function loadIconPreview() {
    const img = $('#cfg-icon-preview');
    if (!S.currentId) { img.style.opacity = '.3'; return; }
    img.style.opacity = '1';
    img.onerror = () => { img.style.opacity = '.3'; };
    img.src = '/api/icon?id=' + encodeURIComponent(S.currentId) + '&t=' + Date.now();
  }
  $('#cfg-icon-pick').addEventListener('click', () => $('#cfg-icon-file').click());
  $('#cfg-icon-file').addEventListener('change', (e) => {
    const f = e.target.files && e.target.files[0];
    e.target.value = '';
    if (!f || !S.currentId) return;
    if (f.size > 4 * 1024 * 1024) { toast('图片请小于 4 MB'); return; }
    const reader = new FileReader();
    reader.onload = async () => {
      try {
        const r = await api('/api/icon', { id: S.currentId, dataBase64: String(reader.result || '') });
        if (!r.ok) { toast(r.error || '图标保存失败'); return; }
        loadIconPreview();
        toast('服务端图标已保存，重启服务器后生效');
      } catch (err) { toast('图标保存失败：' + err.message); }
    };
    reader.readAsDataURL(f);
  });
  $('#cfg-icon-clear').addEventListener('click', async () => {
    if (!S.currentId) return;
    try {
      const r = await api('/api/icon', { id: S.currentId, dataBase64: '' });
      if (r.ok) { loadIconPreview(); toast('已移除服务端图标'); } else toast(r.error || '移除失败');
    } catch (err) { toast('移除失败：' + err.message); }
  });
  $('#inst-tabs').addEventListener('click', (e) => {
    const b = e.target.closest('.tab');
    if (b && b.dataset.tab === 'config') setTimeout(loadIconPreview, 80);
  });

  // 整合包导入
  const PK = { active: false, checkedPath: '', info: null };
  function closePackModal() { $('#pack-mask').classList.remove('show'); }
  function openPackModal() {
    $('#pk-mem').value = (S.settings && S.settings.defaultMaxMemMb) || 4096;
    $('#pk-progress').classList.add('hidden');
    $('#pk-bar').style.width = '0%';
    $('#pk-start').disabled = PK.active;
    $('#pack-mask').classList.add('show');
    if (!PK.info) $('#pk-info').textContent = '选择整合包后，这里会显示版本与加载器信息。';
    else renderPkInfo(PK.info);
  }
  function renderPkInfo(info) {
    const loaderName = info.loader === 'forge' ? 'Forge' : info.loader === 'fabric' ? 'Fabric' : '原版';
    const javaTxt = info.hasJava ? `本机已有所需 Java（需 Java ${info.reqJava}+）` : `本机缺少 Java ${info.reqJava}+，建议先到「设置」下载对应 Java`;
    $('#pk-info').innerHTML = `<div class="kv"><b>${esc(info.name)}</b></div>` +
      `<div class="kv">Minecraft ${esc(info.mcVersion)} · ${esc(loaderName)} ${esc(info.loaderVersion || '')} · ${info.fileCount} 个文件</div>` +
      `<div class="kv" style="color:${info.hasJava ? 'var(--muted)' : 'var(--amber)'}">${esc(javaTxt)}</div>`;
  }
  async function inspectPack() {
    const p = $('#pk-path').value.trim();
    if (!p || PK.checkedPath === p) return;
    PK.checkedPath = p;
    $('#pk-info').textContent = '正在读取整合包信息…';
    try {
      const r = await api('/api/modpack/inspect', { path: p });
      if (!r.ok) { $('#pk-info').textContent = r.error || '无法读取整合包'; PK.info = null; return; }
      PK.info = r;
      renderPkInfo(r);
      if (!$('#pk-name').value.trim()) $('#pk-name').value = r.name || '';
      const nm = ($('#pk-name').value || 'server').replace(/[\\/:*?"<>|]/g, '_');
      if (S.dataDir) $('#pk-dir').value = S.dataDir + '\\servers\\' + nm;
    } catch (e) { $('#pk-info').textContent = '读取失败：' + e.message; }
  }
  $('#btn-import-pack').addEventListener('click', openPackModal);
  $('#pk-close').addEventListener('click', closePackModal);
  $('#pk-path').addEventListener('change', inspectPack);
  $('#pk-path').addEventListener('blur', inspectPack);
  $('#pk-name').addEventListener('change', () => {
    const nm = ($('#pk-name').value || 'server').replace(/[\\/:*?"<>|]/g, '_');
    if (S.dataDir) $('#pk-dir').value = S.dataDir + '\\servers\\' + nm;
  });
  $('#pk-browse').addEventListener('click', async () => {
    if (window.flint && typeof window.flint.pickPack === 'function') {
      const p = await window.flint.pickPack();
      if (p) { $('#pk-path').value = p; PK.checkedPath = ''; inspectPack(); }
    } else {
      $('#pk-path').focus();
      toast('请直接输入整合包文件路径');
    }
  });
  $('#pk-start').addEventListener('click', async () => {
    const p = $('#pk-path').value.trim();
    if (!p) { toast('请先选择整合包文件'); return; }
    if (!$('#pk-eula').checked) { toast('请先同意 Minecraft EULA'); return; }
    $('#pk-start').disabled = true;
    $('#pk-progress').classList.remove('hidden');
    $('#pk-bar').className = 'bar-fill indet';
    $('#pk-bar').style.width = '35%';
    $('#pk-status').className = 'wiz-status';
    $('#pk-status').textContent = '正在提交导入任务…';
    try {
      const r = await api('/api/modpack/import', {
        path: p,
        name: $('#pk-name').value.trim(),
        dir: $('#pk-dir').value.trim(),
        memMb: parseInt($('#pk-mem').value, 10) || 4096,
        overwrite: $('#pk-overwrite').checked,
      });
      if (!r.ok) {
        PK.active = false;
        $('#pk-start').disabled = false;
        $('#pk-status').className = 'wiz-status err';
        $('#pk-status').textContent = r.error || '导入失败';
        return;
      }
      PK.active = true;
      $('#pk-status').textContent = '正在导入整合包…';
    } catch (e) {
      PK.active = false;
      $('#pk-start').disabled = false;
      $('#pk-status').className = 'wiz-status err';
      $('#pk-status').textContent = '导入失败：' + e.message;
    }
  });
  function applyPackInstall(m) {
    if (!PK.active) return;
    if (m.phase === 'start') {
      $('#pk-progress').classList.remove('hidden');
      $('#pk-bar').classList.add('indet');
      $('#pk-status').textContent = m.status || '准备中…';
    } else if (m.phase === 'progress') {
      $('#pk-progress').classList.remove('hidden');
      const total = Number(m.total || -1);
      if (total > 0) {
        const pct = Math.min(100, Math.floor(Number(m.done || 0) * 100 / total));
        $('#pk-bar').classList.remove('indet');
        $('#pk-bar').style.width = pct + '%';
        $('#pk-status').textContent = (m.status || '正在下载…') + '  ' + pct + '%';
      } else {
        $('#pk-bar').classList.add('indet');
        $('#pk-status').textContent = m.status || '正在导入…';
      }
      $('#pk-status').className = 'wiz-status';
    } else if (m.phase === 'done') {
      PK.active = false;
      $('#pk-bar').classList.remove('indet');
      $('#pk-bar').style.width = '100%';
      $('#pk-status').className = 'wiz-status ok';
      $('#pk-status').textContent = '导入完成';
      $('#pk-start').disabled = false;
      refreshState().then(() => {
        setTimeout(() => {
          closePackModal();
          if (m.id) openInstance(m.id);
        }, 500);
      });
    } else if (m.phase === 'error') {
      PK.active = false;
      $('#pk-start').disabled = false;
      $('#pk-bar').classList.remove('indet');
      $('#pk-status').className = 'wiz-status err';
      $('#pk-status').textContent = '导入失败：' + (m.error || m.status || '未知错误');
    }
  }

  /* ================= 启动 ================= */
  initShell();
  loadSponsors();
  refreshState().then(() => {
    connectSSE();
    showView('home');
    loadSettings().then(() => { applyReduceMotion(); applyAppearance(); });
  });
})();
