const { app, BrowserWindow, ipcMain, safeStorage } = require("electron");
const path = require("path");
const fs = require("fs");

function tokenFile() {
  return path.join(app.getPath("userData"), "session.dat");
}
function requireSecureStorage() {
  if (!safeStorage.isEncryptionAvailable()) {
    throw new Error("Защищённое хранилище Windows недоступно на этом компьютере.");
  }
}
function requireTrustedRenderer(event) {
  const frameUrl = event.senderFrame?.url || "";
  if (!frameUrl.startsWith("file://") || !frameUrl.endsWith("/index.html")) {
    throw new Error("Запрос заблокирован: недоверенный источник.");
  }
}
ipcMain.handle("popa-token:get", (event) => {
  requireTrustedRenderer(event);
  requireSecureStorage();
  const file = tokenFile();
  if (!fs.existsSync(file)) return "";
  const encrypted = fs.readFileSync(file);
  return safeStorage.decryptString(encrypted);
});
ipcMain.handle("popa-token:set", (event, token) => {
  requireTrustedRenderer(event);
  requireSecureStorage();
  if (typeof token !== "string" || token.length < 20 || token.length > 8192) throw new Error("Некорректный токен.");
  const file = tokenFile();
  fs.writeFileSync(file, safeStorage.encryptString(token), { mode: 0o600 });
  return true;
});
ipcMain.handle("popa-token:clear", (event) => {
  requireTrustedRenderer(event);
  const file = tokenFile();
  if (fs.existsSync(file)) fs.unlinkSync(file);
  return true;
});

function createWindow() {
  const win = new BrowserWindow({
    width: 1440, height: 920, minWidth: 1050, minHeight: 700,
    backgroundColor: "#090d16",
    title: "POPA",
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.js"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      webSecurity: true,
      allowRunningInsecureContent: false
    }
  });
  win.webContents.setWindowOpenHandler(() => ({ action: "deny" }));
  win.webContents.on("will-navigate", (event, url) => {
    if (url !== win.webContents.getURL() && !url.endsWith("/index.html")) event.preventDefault();
  });
  win.webContents.on("will-attach-webview", event => event.preventDefault());
  win.webContents.session.setPermissionRequestHandler((_webContents, _permission, callback) => callback(false));
  win.loadFile(path.join(__dirname, "index.html"));
}
app.whenReady().then(() => {
  createWindow();
  app.on("activate", () => { if (BrowserWindow.getAllWindows().length === 0) createWindow(); });
});
app.on("window-all-closed", () => { if (process.platform !== "darwin") app.quit(); });
