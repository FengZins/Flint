const { app, BrowserWindow, Menu, ipcMain, shell, dialog } = require('electron');
const { spawn } = require('child_process');
const http = require('http');
const net = require('net');
const path = require('path');
const fs = require('fs');

const PORT = 17321;
const BASE = 'http://127.0.0.1:' + PORT;
const ROOT = path.resolve(__dirname, '..');
const ICON = path.join(__dirname, 'icon.png');
const T0 = Date.now();

let win = null;
let bridge = null;
let bridgeError = '';
let shutting = false;
let pageShownLogged = false;

function wait(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

// 启动耗时写入日志：%APPDATA%\Flint\startup.log
function logStartup(stage) {
  try {
    const dir = path.join(process.env.APPDATA || ROOT, 'Flint');
    fs.mkdirSync(dir, { recursive: true });
    fs.appendFile(path.join(dir, 'startup.log'),
      `[${new Date().toISOString()}] electron ${stage} +${Date.now() - T0}ms\n`, () => {});
  } catch (e) { /* ignore */ }
}

function httpGet(url, timeout = 900) {
  return new Promise((resolve) => {
    const req = http.get(url, (res) => {
      res.resume();
      resolve(res.statusCode === 200);
    });
    req.on('error', () => resolve(false));
    req.setTimeout(timeout, () => {
      req.destroy();
      resolve(false);
    });
  });
}

function httpJson(url, timeout = 1500) {
  return new Promise((resolve) => {
    const req = http.get(url, (res) => {
      let data = '';
      res.setEncoding('utf8');
      res.on('data', (c) => { data += c; });
      res.on('end', () => {
        try { resolve(JSON.parse(data)); } catch (e) { resolve(null); }
      });
    });
    req.on('error', () => resolve(null));
    req.setTimeout(timeout, () => { req.destroy(); resolve(null); });
  });
}

function tcpAlive(timeout = 200) {
  return new Promise((resolve) => {
    const sock = net.connect({ host: '127.0.0.1', port: PORT });
    let done = false;
    const finish = (ok) => {
      if (done) return;
      done = true;
      sock.destroy();
      resolve(ok);
    };
    sock.setTimeout(timeout, () => finish(false));
    sock.once('connect', () => finish(true));
    sock.once('error', () => finish(false));
  });
}

let bridgeExited = false;

async function waitBridgeTcp(ms) {
  const end = Date.now() + ms;
  while (Date.now() < end) {
    if (await tcpAlive(150)) return true;
    if (bridgeError || bridgeExited) return false;
    await wait(25);
  }
  return false;
}

// 读取 JDK 目录里的 release 文件判断主版本（不启动子进程）
function javaMajorOf(javaw) {
  try {
    const home = path.resolve(path.dirname(javaw), '..');
    const rel = path.join(home, 'release');
    if (!fs.existsSync(rel)) return 0;
    const txt = fs.readFileSync(rel, 'utf8');
    const m = txt.match(/JAVA_VERSION="([^"]+)"/);
    if (!m) return 0;
    const parts = m[1].split('.');
    return parts[0] === '1' ? parseInt(parts[1] || '0', 10) : parseInt(parts[0] || '0', 10);
  } catch (e) {
    return 0;
  }
}

// 桥接服务自身需要 Java 17+；即使机器上装了 Java 8，也不能拿它来跑桥接。
// 返回所有可用候选（按主版本从高到低），并剔除 lib/modules 缺失的残缺 JDK（防止被清理软件删坏后桥接起不来）。
function findJavawCandidates() {
  const cands = [];
  const managed = path.join(process.env.APPDATA || '', 'Flint', 'java');
  try {
    for (const d of fs.readdirSync(managed)) {
      if (/^jdk-/.test(d)) cands.push(path.join(managed, d, 'bin', 'javaw.exe'));
    }
  } catch (e) { /* ignore */ }
  if (process.env.JAVA_HOME) {
    cands.push(path.join(process.env.JAVA_HOME, 'bin', 'javaw.exe'));
  }
  const pathEnv = process.env.PATH || '';
  for (const dir of pathEnv.split(path.delimiter)) {
    if (dir) cands.push(path.join(dir.replace(/^"|"$/g, ''), 'javaw.exe'));
  }
  const installRoots = [
    'C:\\Program Files\\Eclipse Adoptium', 'C:\\Program Files\\Java',
    'C:\\Program Files\\Microsoft', 'C:\\Program Files\\Zulu',
  ];
  for (const base of installRoots) {
    try {
      for (const d of fs.readdirSync(base)) cands.push(path.join(base, d, 'bin', 'javaw.exe'));
    } catch (e) { /* ignore */ }
  }
  const valid = [];
  const seen = new Set();
  for (const c of cands) {
    try {
      if (!c || !fs.existsSync(c)) continue;
      const key = c.toLowerCase();
      if (seen.has(key)) continue;
      seen.add(key);
      const home = path.resolve(path.dirname(c), '..');
      const modulesFile = path.join(home, 'lib', 'modules');
      if (!fs.existsSync(modulesFile)) continue;
      const m = javaMajorOf(c);
      if (m >= 17) valid.push({ path: c, major: m });
    } catch (e) { /* ignore */ }
  }
  valid.sort((a, b) => b.major - a.major);
  const out = valid.map((v) => v.path);
  return out.length ? out : ['javaw'];
}

function findJavaw() {
  return findJavawCandidates()[0];
}

// 拉起桥接服务：传入具体 javaw 路径（用于多候选逐个重试）
function startBridge(javawPath) {
  const javaw = javawPath || findJavaw();
  bridgeError = '';
  bridgeExited = false;
  const args = ['-Dfile.encoding=UTF-8', '-cp', 'dist/flint.jar;dist/lib/*', 'mcs.bridge.BridgeServer', String(PORT)];
  try {
    bridge = spawn(javaw, args, { cwd: ROOT, windowsHide: true, stdio: 'ignore' });
  } catch (e) {
    bridgeError = e && e.message ? e.message : String(e);
    bridgeExited = true;
    bridge = null;
    return;
  }
  bridge.on('error', (e) => {
    bridgeError = e && e.message ? e.message : String(e);
    bridgeExited = true;
    bridge = null;
  });
  bridge.on('exit', (code) => {
    bridge = null;
    bridgeExited = true;
    if (code && code !== 0 && !bridgeError) bridgeError = 'javaw 提前退出（退出码 ' + code + '）';
  });
}

function createWindow() {
  win = new BrowserWindow({
    width: 1180,
    height: 780,
    minWidth: 1000,
    minHeight: 640,
    frame: false,
    backgroundColor: '#f7f7f8',
    show: false,
    icon: ICON,
    title: 'Flint 弗林特',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      spellcheck: false,
      backgroundThrottling: false,
    },
  });
  Menu.setApplicationMenu(null);
  win.once('ready-to-show', () => {
    if (!win) return;
    win.show();
    logStartup('ready-to-show');
  });
  win.webContents.once('did-finish-load', () => {
    if (!pageShownLogged) {
      pageShownLogged = true;
      logStartup('page-loaded');
    }
  });

  // 屏蔽开发者工具与浏览器刷新等快捷键
  win.webContents.on('before-input-event', (e, input) => {
    const k = (input.key || '').toLowerCase();
    const ctrl = input.control || input.meta;
    if (k === 'f5' || k === 'f12' || k === 'f3') { e.preventDefault(); return; }
    if (input.shift && ctrl && (k === 'i' || k === 'j' || k === 'c')) { e.preventDefault(); return; }
    if (ctrl && (k === 'r' || k === 'p' || k === 's' || k === 'u')) { e.preventDefault(); }
  });
  win.webContents.on('context-menu', (e) => e.preventDefault());
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:/i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });

  win.on('close', async (e) => {
    if (shutting) return;
    e.preventDefault();
    const st = await httpJson(BASE + '/api/state');
    const running = st && Array.isArray(st.instances)
      ? st.instances.filter((i) => i.state === 'RUNNING' || i.state === 'STARTING').map((i) => i.name)
      : [];
    if (running.length) {
      const r = dialog.showMessageBoxSync(win, {
        type: 'question',
        buttons: ['取消', '仍要退出'],
        defaultId: 0,
        cancelId: 0,
        title: '退出 Flint',
        message: '仍有服务器在运行',
        detail: '正在运行：' + running.join('、') + '\n退出会先停止这些服务器。',
      });
      if (r === 0) return;
    }
    shutting = true;
    try { await httpGet(BASE + '/api/shutdown', 4000); } catch (e) { /* ignore */ }
    await wait(900);
    if (bridge) {
      try { bridge.kill(); } catch (e) { /* ignore */ }
    }
    app.exit(0);
  });
  win.on('closed', () => { win = null; });
}

const gotLock = app.requestSingleInstanceLock();
if (!gotLock) {
  app.quit();
} else {
  // 拿到单实例锁后立刻拉起第一个候选桥接，不等 app ready
  const javawCandidates = findJavawCandidates();
  startBridge(javawCandidates[0]);

  app.on('second-instance', () => {
    if (win) {
      if (win.isMinimized()) win.restore();
      win.show();
      win.focus();
    }
  });

  app.whenReady().then(async () => {
    logStartup('app-ready');
    // 先把窗口建出来（此时隐藏），桥接端口一就绪马上加载页面
    createWindow();
    // 逐个候选重试：某个 JDK 损坏/起不来时自动换下一个，最多尝试前 4 个
    const failReasons = [];
    let ok = await waitBridgeTcp(10000);
    let ci = 1;
    while (!ok && ci < javawCandidates.length && ci < 4) {
      failReasons.push(javawCandidates[ci - 1] + '：' + (bridgeError || '端口未就绪'));
      try { if (bridge) bridge.kill(); } catch (e) { /* ignore */ }
      bridge = null;
      logStartup('bridge-retry ' + javawCandidates[ci]);
      startBridge(javawCandidates[ci]);
      ci++;
      ok = await waitBridgeTcp(10000);
    }
    if (!ok) {
      failReasons.push(javawCandidates[ci - 1] + '：' + (bridgeError || '端口未就绪'));
      dialog.showErrorBox('Flint 弗林特', '本地服务启动失败。\n已尝试 ' + ci + ' 个 Java 运行时均未成功：\n\n'
        + failReasons.join('\n'));
      app.exit(1);
      return;
    }
    logStartup('bridge-tcp-ready');
    if (win) win.loadURL(BASE + '/');
  });

  app.on('window-all-closed', () => {
    if (!shutting) {
      shutting = true;
      httpGet(BASE + '/api/shutdown', 3000).finally(() => {
        setTimeout(() => app.exit(0), 600);
      });
    }
  });

  ipcMain.on('win:min', () => { if (win) win.minimize(); });
  ipcMain.on('win:toggle-max', () => {
    if (!win) return;
    if (win.isMaximized()) win.unmaximize(); else win.maximize();
  });
  ipcMain.on('win:close', () => { if (win) win.close(); });
  ipcMain.on('open-external', (_e, url) => {
    if (typeof url === 'string' && /^https?:/i.test(url)) shell.openExternal(url);
  });
  // 选择整合包文件（供「导入整合包」使用，返回绝对路径或 null）
  ipcMain.handle('dialog:pick-pack', async () => {
    const opts = {
      title: '选择整合包',
      properties: ['openFile'],
      filters: [{ name: 'Minecraft 整合包', extensions: ['zip', 'mrpack'] }],
    };
    const r = win ? await dialog.showOpenDialog(win, opts) : await dialog.showOpenDialog(opts);
    return r.canceled || !r.filePaths.length ? null : r.filePaths[0];
  });
}