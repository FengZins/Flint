const { app, BrowserWindow, Menu, ipcMain, shell, dialog } = require('electron');
const { spawn } = require('child_process');
const http = require('http');
const path = require('path');
const fs = require('fs');

const PORT = 17321;
const BASE = 'http://127.0.0.1:' + PORT;
const ROOT = path.resolve(__dirname, '..');
const ICON = path.join(__dirname, 'icon.png');

let win = null;
let bridge = null;
let shutting = false;

function wait(ms) {
  return new Promise((r) => setTimeout(r, ms));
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

async function waitBridge(ms) {
  const end = Date.now() + ms;
  while (Date.now() < end) {
    if (await httpGet(BASE + '/api/state')) return true;
    await wait(120);
  }
  return false;
}

function findJavaw() {
  const candidates = [];
  if (process.env.JAVA_HOME) {
    candidates.push(path.join(process.env.JAVA_HOME, 'bin', 'javaw.exe'));
  }
  const pathEnv = process.env.PATH || '';
  for (const dir of pathEnv.split(path.delimiter)) {
    if (dir) candidates.push(path.join(dir.replace(/^"|"$/g, ''), 'javaw.exe'));
  }
  candidates.push(path.join(process.env.APPDATA || '', 'Flint', 'java', 'jdk-25', 'bin', 'javaw.exe'));
  for (const c of candidates) {
    try {
      if (c && fs.existsSync(c)) return c;
    } catch (e) { /* ignore */ }
  }
  return 'javaw';
}

async function ensureBridge() {
  if (await httpGet(BASE + '/api/state')) return true;
  const javaw = findJavaw();
  const args = ['-Dfile.encoding=UTF-8', '-cp', 'dist/flint.jar;dist/lib/*', 'mcs.bridge.BridgeServer', String(PORT)];
  bridge = spawn(javaw, args, { cwd: ROOT, windowsHide: true, stdio: 'ignore' });
  bridge.on('exit', () => { bridge = null; });
  return waitBridge(20000);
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
  win.once('ready-to-show', () => win.show());
  win.loadURL(BASE + '/');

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
  app.on('second-instance', () => {
    if (win) {
      if (win.isMinimized()) win.restore();
      win.show();
      win.focus();
    }
  });

  app.whenReady().then(async () => {
    const ok = await ensureBridge();
    if (!ok) {
      dialog.showErrorBox('Flint 弗林特', '本地服务启动失败。\n请确认已安装 Java 17 或更高版本，并检查是否被安全软件拦截。');
      app.exit(1);
      return;
    }
    createWindow();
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
}
