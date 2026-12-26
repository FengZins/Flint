const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('flint', {
  win: {
    min: () => ipcRenderer.send('win:min'),
    toggleMax: () => ipcRenderer.send('win:toggle-max'),
    close: () => ipcRenderer.send('win:close'),
  },
  openExternal: (url) => ipcRenderer.send('open-external', url),
  pickPack: () => ipcRenderer.invoke('dialog:pick-pack'),
});
