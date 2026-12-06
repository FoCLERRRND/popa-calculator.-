const { contextBridge, ipcRenderer } = require("electron");
contextBridge.exposeInMainWorld("popaSecure", Object.freeze({
  getToken: () => ipcRenderer.invoke("popa-token:get"),
  setToken: (token) => ipcRenderer.invoke("popa-token:set", token),
  clearToken: () => ipcRenderer.invoke("popa-token:clear")
}));
