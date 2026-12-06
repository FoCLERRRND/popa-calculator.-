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
ipcMain.handle("popa-token:get", () => {
  requireSecureStorage();
  const file = tokenFile();
  if (!fs.existsSync(file)) return "";
  const encrypted = fs.readFileSync(file);
  return safeStorage.decryptString(encrypted);
});
ipcMain.handle("popa-token:set", (_event, token) => {
  requireSecureStorage();
  if (typeof token !== "string" || token.length > 8192) throw new Error("Некорректный токен.");
  const file = tokenFile();
  const temp = file + ".tmp";
  fs.writeFileSync(temp, safeStorage.encryptString(token), { mode: 0o600 });
  fs.renameSync(temp, file);
  return true;
});
ipcMain.handle("popa-token:clear", () => {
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
    if (!url.startsWith("file://")) event.preventDefault();
  });
  win.loadFile(path.join(__dirname, "index.html"));
}
app.whenReady().then(() => {
  createWindow();
  app.on("activate", () => { if (BrowserWindow.getAllWindows().length === 0) createWindow(); });
});
app.on("window-all-closed", () => { if (process.platform !== "darwin") app.quit(); });
