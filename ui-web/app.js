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
    // 刷新 / 开发者工具 / 查找
    if (k === 'f5' || k === 'f12' || k === 'f3') { e.preventDefault(); return; }
    // 浏览器快捷键：刷新、查找、打印、保存、源码、下载、跳转、关闭、缩放等
    if (ctrl && ['r', 'f', 'g', 'p', 's', 'u', 'j', 'h', 'd', 'o', 'n', 't', 'w'].includes(k)) {
      e.preventDefault(); return;
    }
    if (ctrl && ['+', '-', '=', '0'].includes(k)) { e.preventDefault(); return; }
    if (e.altKey && (e.key === 'ArrowLeft' || e.key === 'ArrowRight')) { e.preventDefault(); return; }
    if (k === 'browserback') { e.preventDefault(); return; }
    // 屏蔽历史后退
    if (e.altKey && e.key === 'ArrowUp') { e.preventDefault(); }
  }, { capture: true });
  window.addEventListener('wheel', (e) => { if (e.ctrlKey) e.preventDefault(); }, { passive: false });
  window.addEventListener('beforeunload', (e) => {
    // 防止刷新/关闭造成"网页感"；仅在非首次交互时不提示
  });

  /* ================= 基础 ================= */
  const $ = (s) => document.querySelector(s);
  const S = {
    instances: [],
    javas: [],
    version: '',
    dataDir: '',
    view: 'home',
    currentId: null,
    viewedId: null,
    logs: new Map(),
    es: null,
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
    modalOk: $('#modal-ok'),
    modalCancel: $('#modal-cancel'),
    toast: $('#toast'),
    nav: $('#topnav'),
  };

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

  /* ================= 状态 & 渲染 ================= */
  async function refreshState() {
    try {
      const s = await api('/api/state');
      S.instances = s.instances || [];
      S.javas = s.javas || [];
      S.version = s.version || '';
      S.dataDir = s.dataDir || '';
      if (!S.viewedId && S.instances.length) S.viewedId = S.instances[0].id;
      if (S.viewedId && !instById(S.viewedId)) S.viewedId = S.instances.length ? S.instances[0].id : null;
      renderAll();
    } catch (e) {
      toast('连接本地服务失败：' + e.message);
    }
  }

  function renderAll() {
    renderHomeList();
    renderPreview();
    renderInstance();
    renderPages();
  }

  function stateLabel(st) {
    return { STOPPED: '未启动', STARTING: '启动中…', RUNNING: '运行中', STOPPING: '正在停止…' }[st] || '未启动';
  }
  function fmtUptime(sec) {
    sec = Math.max(0, Math.floor(sec || 0));
    const h = String(Math.floor(sec / 3600)).padStart(2, '0');
    const m = String(Math.floor((sec % 3600) / 60)).padStart(2, '0');
    const s = String(sec % 60).padStart(2, '0');
    return h + ':' + m + ':' + s;
  }

  function renderHomeList() {
    els.instCount.textContent = S.instances.length;
    if (!S.instances.length) {
      els.instList.innerHTML = '<div style="padding:14px 12px;color:#a1a1aa;font-size:12.5px">还没有实例</div>';
      return;
    }
    els.instList.innerHTML = S.instances.map((it) => `
      <div class="inst-row ${it.id === S.viewedId ? 'sel' : ''}" data-id="${esc(it.id)}">
        <span class="dot ${esc(it.state)}"></span>
        <div class="txt">
          <div class="name">${esc(it.name)}</div>
          <div class="sub">${esc(it.coreLabel)} ${esc(it.mcVersion)}</div>
        </div>
      </div>`).join('');
  }

  function renderPreview() {
    const it = instById(S.viewedId);
    if (!it) {
      els.preview.innerHTML = '<div class="preview-inner"><h2>还没有实例</h2><p class="sub">创建实例后，这里会显示出来</p></div>';
      return;
    }
    const active = it.state === 'RUNNING' || it.state === 'STARTING';
    els.preview.innerHTML = `
      <div class="preview-inner">
        <h2>${esc(it.name)}</h2>
        <p class="sub">${esc(it.coreLabel)} ${esc(it.mcVersion)} · 端口 ${esc(it.port)} · ${stateLabel(it.state)}</p>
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
    const it = instById(S.viewedId);
    if (!it) return;
    if (btn.dataset.act === 'enter') openInstance(it.id);
    else if (btn.dataset.act === 'start') startInstance(it.id);
    else if (btn.dataset.act === 'stop') stopInstance(it.id);
  });

  /* ================= 视图切换 ================= */
  function showView(v) {
    S.view = v;
    document.querySelectorAll('.view').forEach((el) => el.classList.remove('active', 'enter'));
    const el = $('#view-' + v);
    if (!el) return;
    el.classList.add('active');
    void el.offsetWidth; // 触发重排以重放入场动画
    el.classList.add('enter');
    document.querySelectorAll('.nav-item').forEach((b) => {
      b.classList.toggle('active', v !== 'instance' && b.dataset.nav === v);
    });
  }

  els.nav.addEventListener('click', (e) => {
    const b = e.target.closest('.nav-item');
    if (!b || !b.dataset.nav) return;
    if (b.dataset.nav === 'home') { renderHomeList(); renderPreview(); }
    showView(b.dataset.nav);
  });
  $('#brand').addEventListener('click', () => showView('home'));
  $('#back-home').addEventListener('click', () => showView('home'));

  /* ================= 实例页 ================= */
  function openInstance(id) {
    S.currentId = id;
    showView('instance');
    renderInstance();
    els.consoleEl.innerHTML = '<div class="ln hint">加载日志…</div>';
    loadLogs(id);
  }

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

  els.cmdInput.addEventListener('keydown', (e) => { if (e.key === 'Enter') sendCommand(); });
  els.cmdSend.addEventListener('click', sendCommand);
  async function sendCommand() {
    const it = instById(S.currentId);
    const cmd = els.cmdInput.value.trim();
    if (!it || !cmd) return;
    els.cmdInput.value = '';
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
        askEula(async () => {
          try {
            const r2 = await api('/api/start', { id, acceptEula: true });
            handleStartResult(r2);
          } catch (e) { toast('启动失败：' + e.message); }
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

  /* ================= 弹窗 ================= */
  let modalCb = null;
  function askEula(cb) {
    modalCb = cb;
    els.modalMask.classList.add('show');
  }
  els.modalOk.addEventListener('click', () => {
    els.modalMask.classList.remove('show');
    const cb = modalCb; modalCb = null;
    if (cb) cb();
  });
  els.modalCancel.addEventListener('click', () => {
    els.modalMask.classList.remove('show');
    modalCb = null;
  });

  /* ================= 设置 / 关于 ================= */
  function renderPages() {
    $('#about-ver').textContent = '版本 ' + (S.version || '—');
    $('#settings-java').textContent = S.javas.length ? ('已检测到：' + S.javas.join(' / ')) : '未检测到可用的 Java';
    $('#settings-dir').textContent = '数据目录：' + (S.dataDir || '—');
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
        if (S.view === 'instance' && S.currentId === m.id) {
          const el = els.consoleEl;
          const stick = el.scrollHeight - el.scrollTop - el.clientHeight < 60;
          const hint = el.querySelector('.hint');
          if (hint) el.textContent = '';
          const div = document.createElement('div');
          div.className = 'ln ' + lineClass(m);
          div.textContent = m.text;
          el.appendChild(div);
          if (el.children.length > 3000) el.removeChild(el.firstChild);
          if (stick) el.scrollTop = el.scrollHeight;
        }
      } else if (m.type === 'state') {
        updateInstanceState(m.id, m.state);
        refreshState().catch(() => {});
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

  /* ================= 启动 ================= */
  refreshState().then(() => {
    connectSSE();
    showView('home');
  });
})();
