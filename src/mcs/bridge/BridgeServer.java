package mcs.bridge;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import mcs.App;
import mcs.core.BackupService;
import mcs.core.CoreInstaller;
import mcs.core.CoreType;
import mcs.core.Downloader;
import mcs.core.FrpTunnel;
import mcs.core.Instance;
import mcs.core.JavaFinder;
import mcs.core.JavaInfo;
import mcs.core.JavaReq;
import mcs.core.ServerProcess;
import mcs.core.ServerProperties;
import mcs.core.Upnp;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * Flint 的本地 HTTP 桥接服务：复用 mcs.core 的核心能力（实例、进程、日志、下载、备份、穿透……），
 * 给 Web UI / Electron 外壳提供 JSON + SSE 接口。
 *
 * 仅监听 127.0.0.1。
 */
public final class BridgeServer {
    private static final Gson GSON = new Gson();
    private static final Map<String, ServerProcess> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<String, FrpTunnel> TUNNELS = new ConcurrentHashMap<>();
    private static final List<HttpExchange> SSE_CLIENTS = new CopyOnWriteArrayList<>();
    private static volatile List<JavaInfo> javas;
    private static volatile boolean installing;

    private BridgeServer() {
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 17321;
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/state", BridgeServer::handleState);
        server.createContext("/api/logs", BridgeServer::handleLogs);
        server.createContext("/api/start", BridgeServer::handleStart);
        server.createContext("/api/stop", BridgeServer::handleStop);
        server.createContext("/api/command", BridgeServer::handleCommand);
        server.createContext("/api/events", BridgeServer::handleEvents);
        server.createContext("/api/diag", BridgeServer::handleDiag);
        server.createContext("/api/versions", BridgeServer::handleVersions);
        server.createContext("/api/create", BridgeServer::handleCreate);
        server.createContext("/api/instance/update", BridgeServer::handleInstanceUpdate);
        server.createContext("/api/instance/delete", BridgeServer::handleInstanceDelete);
        server.createContext("/api/props", BridgeServer::handleProps);
        server.createContext("/api/backups", BridgeServer::handleBackups);
        server.createContext("/api/backup/create", BridgeServer::handleBackupCreate);
        server.createContext("/api/backup/restore", BridgeServer::handleBackupRestore);
        server.createContext("/api/backup/delete", BridgeServer::handleBackupDelete);
        server.createContext("/api/mods/search", BridgeServer::handleModsSearch);
        server.createContext("/api/mods/install", BridgeServer::handleModsInstall);
        server.createContext("/api/players", BridgeServer::handlePlayers);
        server.createContext("/api/players/action", BridgeServer::handlePlayersAction);
        server.createContext("/api/tunnel/info", BridgeServer::handleTunnelInfo);
        server.createContext("/api/tunnel/upnp", BridgeServer::handleUpnp);
        server.createContext("/api/frp/start", BridgeServer::handleFrpStart);
        server.createContext("/api/frp/stop", BridgeServer::handleFrpStop);
        server.createContext("/api/settings", BridgeServer::handleSettings);
        server.createContext("/api/shutdown", BridgeServer::handleShutdown);
        server.createContext("/", BridgeServer::handleStatic);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("FLINT_WEB_READY http://127.0.0.1:" + port + "/");
    }

    // ---------- 基础 API ----------

    private static void handleState(HttpExchange ex) throws IOException {
        try {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("version", App.VERSION);
            out.put("author", App.AUTHOR);
            out.put("github", App.GITHUB_URL);
            out.put("afdian", App.AFDIAN_URL);
            out.put("dataDir", App.dataDir().toString());
            List<String> jl = new ArrayList<>();
            List<Map<String, Object>> javaArr = new ArrayList<>();
            for (JavaInfo j : javas()) {
                jl.add(j.label());
                Map<String, Object> jm = new LinkedHashMap<>();
                jm.put("path", j.path().toString());
                jm.put("label", j.label());
                jm.put("major", j.major());
                jm.put("version", j.version());
                javaArr.add(jm);
            }
            out.put("javas", jl);
            out.put("javaList", javaArr);

            List<Map<String, Object>> arr = new ArrayList<>();
            for (Instance it : App.store().all()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", it.id);
                m.put("name", it.name);
                m.put("core", it.core);
                m.put("coreLabel", it.coreType().label);
                m.put("mcVersion", it.mcVersion);
                m.put("dir", it.dir);
                m.put("dirExists", Files.isDirectory(Paths.get(it.dir)));
                m.put("javaPath", it.javaPath == null ? "" : it.javaPath);
                m.put("maxMemMb", it.maxMemMb);
                m.put("minMemMb", it.minMemMb);
                m.put("jvmArgs", it.jvmArgs == null ? "" : it.jvmArgs);
                m.put("autoRestart", it.autoRestart);
                m.put("dailyRestartEnabled", it.dailyRestartEnabled);
                m.put("dailyRestartTime", it.dailyRestartTime);
                m.put("backupIntervalHours", it.backupIntervalHours);
                m.put("backupKeep", it.backupKeep);
                m.put("frpServer", it.frpServer == null ? "" : it.frpServer);
                m.put("frpServerPort", it.frpServerPort);
                m.put("frpToken", it.frpToken == null ? "" : it.frpToken);
                m.put("frpRemotePort", it.frpRemotePort);
                String p = "25565";
                try {
                    p = ServerProperties.load(Paths.get(it.dir).resolve("server.properties"))
                            .getOrDefault("server-port", "25565");
                } catch (Exception ignored) {
                }
                m.put("port", p);
                ServerProcess sp = SESSIONS.get(it.id);
                m.put("state", sp == null ? "STOPPED" : sp.state().name());
                m.put("uptime", sp == null || sp.startedAt() <= 0 ? 0 : (System.currentTimeMillis() - sp.startedAt()) / 1000);
                m.put("frpRunning", isFrpRunning(it.id));
                arr.add(m);
            }
            out.put("instances", arr);
            sendJson(ex, 200, out);
        } catch (Exception e) {
            sendJson(ex, 500, err(e));
        }
    }

    private static void handleLogs(HttpExchange ex) throws IOException {
        String id = queryParam(ex, "id");
        ServerProcess p = id == null ? null : SESSIONS.get(id);
        List<Map<String, Object>> arr = new ArrayList<>();
        if (p != null) {
            for (ServerProcess.LogLine l : p.snapshot()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("text", l.text());
                m.put("kind", l.kind().name());
                m.put("time", l.time());
                arr.add(m);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("lines", arr);
        out.put("state", p == null ? "STOPPED" : p.state().name());
        sendJson(ex, 200, out);
    }

    private static void handleStart(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = req.has("id") ? req.get("id").getAsString() : "";
            boolean acceptEula = req.has("acceptEula") && req.get("acceptEula").getAsBoolean();
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            ServerProcess proc = session(inst);
            if (proc.state() != ServerProcess.State.STOPPED) {
                sendJson(ex, 200, Map.of("ok", true, "state", proc.state().name()));
                return;
            }
            Path dir = Paths.get(inst.dir);
            if (!Files.isRegularFile(dir.resolve("server.jar")) && !Files.isRegularFile(dir.resolve("fabric-server-launch.jar"))) {
                sendJson(ex, 200, Map.of("ok", false, "error", "找不到 server.jar，请确认实例目录完整"));
                return;
            }
            int reqJava = JavaReq.required(inst.mcVersion);
            JavaInfo java = resolveJava(inst);
            if (java == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "未检测到可用的 Java（需要 Java " + reqJava + " 或更高）"));
                return;
            }
            boolean needJava = java.major() < reqJava;
            Path eula = dir.resolve("eula.txt");
            boolean agreed = false;
            try {
                agreed = Files.isRegularFile(eula)
                        && Files.readString(eula, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT).contains("eula=true");
            } catch (IOException ignored) {
            }
            if (!agreed) {
                if (!acceptEula) {
                    Map<String, Object> r = new LinkedHashMap<>();
                    r.put("ok", false);
                    r.put("needEula", true);
                    r.put("needJava", needJava);
                    r.put("javaMajor", java.major());
                    r.put("reqJava", reqJava);
                    sendJson(ex, 200, r);
                    return;
                }
                Files.writeString(eula, "eula=true\n", StandardCharsets.UTF_8);
            }
            dlog("start id=" + id + " launch=" + java.launchExe() + " dir=" + dir
                    + " mem=" + inst.minMemMb + "-" + inst.maxMemMb + " args=[" + inst.jvmArgs + "]");
            proc.start(java.launchExe(), dir, inst.minMemMb, inst.maxMemMb,
                    inst.jvmArgs == null ? "" : inst.jvmArgs);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("state", proc.state().name());
            r.put("needJava", needJava);
            r.put("javaMajor", java.major());
            r.put("reqJava", reqJava);
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleStop(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = req.has("id") ? req.get("id").getAsString() : "";
            ServerProcess p = SESSIONS.get(id);
            if (p != null && p.isActive()) {
                p.stop();
            }
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleCommand(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = req.has("id") ? req.get("id").getAsString() : "";
            String cmd = req.has("cmd") ? req.get("cmd").getAsString() : "";
            ServerProcess p = SESSIONS.get(id);
            boolean sent = p != null && p.sendCommand(cmd);
            sendJson(ex, 200, Map.of("ok", sent));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleEvents(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, 0);
        SSE_CLIENTS.add(ex);
        try {
            OutputStream os = ex.getResponseBody();
            os.write(": connected\n\n".getBytes(StandardCharsets.UTF_8));
            os.flush();
            while (true) {
                Thread.sleep(15000);
                synchronized (ex) {
                    os.write(": ping\n\n".getBytes(StandardCharsets.UTF_8));
                    os.flush();
                }
            }
        } catch (Exception ignored) {
        } finally {
            SSE_CLIENTS.remove(ex);
            try {
                ex.close();
            } catch (Exception ignored) {
            }
        }
    }

    /** 诊断端点：从桥接进程内部尝试启动若干子进程，返回退出码与输出。 */
    private static void handleDiag(HttpExchange ex) throws IOException {
        List<Map<String, Object>> arr = new ArrayList<>();
        Path j25 = Paths.get(System.getenv("APPDATA"), "Flint", "java", "jdk-25", "bin", "javaw.exe");
        Path j25c = Paths.get(System.getenv("APPDATA"), "Flint", "java", "jdk-25", "bin", "java.exe");
        String[][] tests = {
                {j25c.toString(), "-version"},
                {j25.toString(), "-version"},
                {"cmd.exe", "/c", "echo hi"},
        };
        for (String[] t : tests) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("cmd", String.join(" ", t));
            try {
                ProcessBuilder pb = new ProcessBuilder(t);
                pb.redirectErrorStream(true);
                Process p = pb.start();
                int code = p.waitFor();
                String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                m.put("exit", code);
                m.put("outLen", out.length());
                m.put("out", out.length() > 200 ? out.substring(0, 200) : out);
            } catch (Exception e) {
                m.put("error", friendly(e));
            }
            arr.add(m);
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("tests", arr);
        sendJson(ex, 200, r);
    }

    // ---------- 新建实例向导 ----------

    private static void handleVersions(HttpExchange ex) throws IOException {
        try {
            String core = queryParam(ex, "core");
            CoreType type = CoreType.parse(core == null ? "VANILLA" : core);
            List<String> versions = CoreInstaller.fetchVersions(type);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("versions", versions);
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleCreate(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String name = str(req, "name").trim();
            String core = str(req, "core").trim().toUpperCase(Locale.ROOT);
            String version = str(req, "version").trim();
            String dirStr = str(req, "dir").trim();
            String javaPath = str(req, "javaPath").trim();
            int memMb = req.has("memMb") ? req.get("memMb").getAsInt() : 2048;
            String jvmArgs = str(req, "jvmArgs").trim();
            if (name.isEmpty()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请填写实例名称"));
                return;
            }
            CoreType type;
            try {
                type = CoreType.valueOf(core);
            } catch (Exception e) {
                sendJson(ex, 200, Map.of("ok", false, "error", "未知的核心类型"));
                return;
            }
            if (version.isEmpty()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请选择版本"));
                return;
            }
            if (dirStr.isEmpty()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请填写实例目录"));
                return;
            }
            memMb = Math.max(256, Math.min(65536, memMb));
            if (installing) {
                sendJson(ex, 200, Map.of("ok", false, "error", "已有安装任务正在进行"));
                return;
            }
            final Path dir = Paths.get(dirStr).toAbsolutePath().normalize();
            JavaInfo java = null;
            if (!javaPath.isEmpty()) {
                for (JavaInfo j : javas()) {
                    if (j.path().toString().equalsIgnoreCase(javaPath)) {
                        java = j;
                        break;
                    }
                }
                if (java == null) {
                    java = JavaFinder.probe(Paths.get(javaPath));
                }
            }
            if (java == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "所选 Java 不可用"));
                return;
            }
            installing = true;
            final CoreType fType = type;
            final String fVersion = version;
            final JavaInfo fJava = java;
            broadcastInstall("start", "准备中…", 0, -1, null, null);
            try {
                Files.createDirectories(dir);
                CoreInstaller.install(fType, fVersion, dir, fJava.path(), (status, done, total) ->
                        broadcastInstall("progress", status, done, total, null, null));
                preseedVanillaCache(dir);

                LinkedHashMap<String, String> defaults = new LinkedHashMap<>();
                defaults.put("motd", name);
                defaults.put("server-port", "25565");
                defaults.put("max-players", "20");
                defaults.put("online-mode", "true");
                ServerProperties.apply(dir.resolve("server.properties"), Map.of(), defaults);
                Files.writeString(dir.resolve("eula.txt"), "eula=true\n", StandardCharsets.UTF_8);

                Instance inst = new Instance();
                inst.id = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
                inst.name = name;
                inst.dir = dir.toString();
                inst.core = fType.name();
                inst.mcVersion = fVersion;
                inst.javaPath = fJava.path().toString();
                inst.minMemMb = Math.min(512, memMb);
                inst.maxMemMb = memMb;
                inst.jvmArgs = jvmArgs;
                inst.autoRestart = App.settings().defaultAutoRestart;
                inst.createdAt = System.currentTimeMillis();
                App.store().add(inst);
                App.store().save();
                broadcastInstall("done", "安装完成", 1, 1, inst.id, null);
                sendJson(ex, 200, Map.of("ok", true, "id", inst.id));
            } catch (Exception e) {
                String msg = friendly(e);
                broadcastInstall("error", msg, 0, -1, null, msg);
                sendJson(ex, 200, Map.of("ok", false, "error", msg));
            } finally {
                installing = false;
            }
        } catch (Exception e) {
            installing = false;
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    /**
     * Paper / Purpur / Folia 的 server.jar 是 Paperclip 引导包，首次启动需要下载原版服务端到 cache/。
     * 安装完成后按包内 META-INF/download-context 预下载（优先 BMCLAPI 镜像，失败回退官方），
     * 避免用户首次启动时因 Mojang 直连超时而启动失败。
     */
    private static void preseedVanillaCache(Path dir) {
        try {
            Path jar = dir.resolve("server.jar");
            if (!Files.isRegularFile(jar)) {
                return;
            }
            String line = null;
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(jar.toFile())) {
                java.util.zip.ZipEntry e = zf.getEntry("META-INF/download-context");
                if (e == null) {
                    return;
                }
                try (InputStream in = zf.getInputStream(e)) {
                    line = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                }
            }
            if (line == null || line.isBlank()) {
                return;
            }
            Path cacheDir = dir.resolve("cache");
            Files.createDirectories(cacheDir);
            for (String ln : line.split("\\R")) {
                String[] p = ln.split("\t");
                if (p.length != 3) {
                    continue;
                }
                String hash = p[0].trim();
                String url = p[1].trim();
                String fn = p[2].trim();
                if (hash.isEmpty() || url.isEmpty() || fn.isEmpty()
                        || fn.contains("/") || fn.contains("\\") || fn.contains("..")) {
                    continue;
                }
                Path out = cacheDir.resolve(fn);
                if (Files.isRegularFile(out) && hash.equalsIgnoreCase(sha256Of(out))) {
                    continue;
                }
                List<String> urls = new ArrayList<>();
                if (url.startsWith("https://piston-data.mojang.com/")) {
                    urls.add(url.replace("https://piston-data.mojang.com", "https://bmclapi2.bangbang93.com"));
                }
                urls.add(url);
                for (String u : urls) {
                    try {
                        Downloader.download(u, out, -1, null);
                        if (hash.equalsIgnoreCase(sha256Of(out))) {
                            break;
                        }
                        Files.deleteIfExists(out);
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String sha256Of(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void broadcastInstall(String phase, String status, long done, long total, String id, String error) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "install");
        m.put("phase", phase);
        m.put("status", status == null ? "" : status);
        m.put("done", done);
        m.put("total", total);
        if (id != null) m.put("id", id);
        if (error != null) m.put("error", error);
        broadcast(m);
    }

    // ---------- 实例编辑 / 删除 ----------

    private static void handleInstanceUpdate(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = str(req, "id");
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            if (req.has("name") && !req.get("name").isJsonNull()) {
                String n = req.get("name").getAsString().trim();
                if (!n.isEmpty()) inst.name = n;
            }
            if (req.has("javaPath") && !req.get("javaPath").isJsonNull()) {
                inst.javaPath = req.get("javaPath").getAsString().trim();
            }
            if (req.has("jvmArgs") && !req.get("jvmArgs").isJsonNull()) {
                inst.jvmArgs = req.get("jvmArgs").getAsString().trim();
            }
            if (req.has("minMemMb") && !req.get("minMemMb").isJsonNull()) {
                inst.minMemMb = Math.max(64, req.get("minMemMb").getAsInt());
            }
            if (req.has("maxMemMb") && !req.get("maxMemMb").isJsonNull()) {
                inst.maxMemMb = Math.max(128, req.get("maxMemMb").getAsInt());
            }
            if (inst.minMemMb > inst.maxMemMb) {
                inst.minMemMb = inst.maxMemMb;
            }
            if (req.has("autoRestart") && !req.get("autoRestart").isJsonNull()) {
                inst.autoRestart = req.get("autoRestart").getAsBoolean();
            }
            if (req.has("dailyRestartEnabled") && !req.get("dailyRestartEnabled").isJsonNull()) {
                inst.dailyRestartEnabled = req.get("dailyRestartEnabled").getAsBoolean();
            }
            if (req.has("dailyRestartTime") && !req.get("dailyRestartTime").isJsonNull()) {
                inst.dailyRestartTime = req.get("dailyRestartTime").getAsString().trim();
            }
            if (req.has("backupIntervalHours") && !req.get("backupIntervalHours").isJsonNull()) {
                inst.backupIntervalHours = Math.max(0, req.get("backupIntervalHours").getAsInt());
            }
            if (req.has("backupKeep") && !req.get("backupKeep").isJsonNull()) {
                inst.backupKeep = Math.max(1, req.get("backupKeep").getAsInt());
            }
            if (req.has("frpServer") && !req.get("frpServer").isJsonNull()) {
                inst.frpServer = req.get("frpServer").getAsString().trim();
            }
            if (req.has("frpServerPort") && !req.get("frpServerPort").isJsonNull()) {
                inst.frpServerPort = Math.max(1, req.get("frpServerPort").getAsInt());
            }
            if (req.has("frpToken") && !req.get("frpToken").isJsonNull()) {
                inst.frpToken = req.get("frpToken").getAsString().trim();
            }
            if (req.has("frpRemotePort") && !req.get("frpRemotePort").isJsonNull()) {
                inst.frpRemotePort = Math.max(0, req.get("frpRemotePort").getAsInt());
            }
            App.store().save();
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleInstanceDelete(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = str(req, "id");
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            ServerProcess p = SESSIONS.get(id);
            if (p != null && p.isActive()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例正在运行，请先停止服务器"));
                return;
            }
            FrpTunnel t = TUNNELS.remove(id);
            if (t != null) {
                t.stop();
            }
            boolean deleteFiles = req.has("deleteFiles") && req.get("deleteFiles").getAsBoolean();
            App.store().remove(id);
            App.store().save();
            SESSIONS.remove(id);
            if (deleteFiles) {
                Path dir = Paths.get(inst.dir).toAbsolutePath().normalize();
                // 安全限制：只允许删除数据目录 servers 下的实例目录
                if (dir.startsWith(App.serversDir().toAbsolutePath().normalize()) && !dir.equals(App.serversDir().toAbsolutePath().normalize())) {
                    deleteTree(dir);
                }
            }
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    // ---------- server.properties ----------

    private static void handleProps(HttpExchange ex) throws IOException {
        try {
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                String id = queryParam(ex, "id");
                Instance inst = App.store().get(id);
                if (inst == null) {
                    sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                    return;
                }
                LinkedHashMap<String, String> map = ServerProperties.load(Paths.get(inst.dir).resolve("server.properties"));
                List<List<String>> entries = new ArrayList<>();
                for (Map.Entry<String, String> e : map.entrySet()) {
                    List<String> kv = new ArrayList<>();
                    kv.add(e.getKey());
                    kv.add(e.getValue());
                    entries.add(kv);
                }
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("ok", true);
                r.put("entries", entries);
                sendJson(ex, 200, r);
                return;
            }
            JsonObject req = body(ex);
            String id = str(req, "id");
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            Map<String, String> changes = new LinkedHashMap<>();
            if (req.has("entries") && req.get("entries").isJsonArray()) {
                for (JsonElement el : req.getAsJsonArray("entries")) {
                    if (el.isJsonArray() && el.getAsJsonArray().size() >= 2) {
                        String k = el.getAsJsonArray().get(0).getAsString().trim();
                        String v = el.getAsJsonArray().get(1).isJsonNull() ? "" : el.getAsJsonArray().get(1).getAsString();
                        if (!k.isEmpty()) {
                            changes.put(k, v);
                        }
                    }
                }
            }
            ServerProperties.apply(Paths.get(inst.dir).resolve("server.properties"), changes, null);
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    // ---------- 备份 ----------

    private static void handleBackups(HttpExchange ex) throws IOException {
        try {
            String id = queryParam(ex, "id");
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            List<Map<String, Object>> arr = new ArrayList<>();
            for (BackupService.BackupFile f : BackupService.listBackups(inst)) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("name", f.name());
                m.put("size", f.size());
                m.put("mtime", f.mtime());
                arr.add(m);
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("backups", arr);
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleBackupCreate(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            Instance inst = App.store().get(req.has("id") ? req.get("id").getAsString() : "");
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            Path zip = BackupService.createBackup(inst);
            sendJson(ex, 200, Map.of("ok", true, "name", zip.getFileName().toString()));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleBackupRestore(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            Instance inst = App.store().get(req.has("id") ? req.get("id").getAsString() : "");
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            ServerProcess p = SESSIONS.get(inst.id);
            if (p != null && p.isActive()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请先停止服务器再恢复备份"));
                return;
            }
            String name = str(req, "name").trim();
            if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) {
                sendJson(ex, 200, Map.of("ok", false, "error", "备份文件名不合法"));
                return;
            }
            Path zip = BackupService.backupsDir(inst).resolve(name);
            if (!Files.isRegularFile(zip)) {
                sendJson(ex, 200, Map.of("ok", false, "error", "备份文件不存在"));
                return;
            }
            BackupService.restore(zip, Paths.get(inst.dir));
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleBackupDelete(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            Instance inst = App.store().get(req.has("id") ? req.get("id").getAsString() : "");
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            String name = str(req, "name").trim();
            if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) {
                sendJson(ex, 200, Map.of("ok", false, "error", "备份文件名不合法"));
                return;
            }
            Path zip = BackupService.backupsDir(inst).resolve(name);
            boolean deleted = Files.deleteIfExists(zip);
            sendJson(ex, 200, Map.of("ok", true, "deleted", deleted));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    // ---------- 插件 / 模组（Modrinth） ----------

    private static void handleModsSearch(HttpExchange ex) throws IOException {
        try {
            String id = queryParam(ex, "id");
            String q = queryParam(ex, "q");
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            CoreType core = inst.coreType();
            if (!core.supportsPlugins() && !core.supportsMods()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "当前核心不支持安装插件或模组"));
                return;
            }
            String type = core.supportsMods() ? "mod" : "plugin";
            String facets = "[[\"project_type:" + type + "\"],[\"categories:" + loaderName(core) + "\"]]";
            String url = "https://api.modrinth.com/v2/search?limit=20&index=relevance&query="
                    + URLEncoder.encode(q == null ? "" : q, StandardCharsets.UTF_8)
                    + "&facets=" + URLEncoder.encode(facets, StandardCharsets.UTF_8);
            JsonObject res = Downloader.getJson(url).getAsJsonObject();
            JsonArray hits = res.getAsJsonArray("hits");
            List<Map<String, Object>> arr = new ArrayList<>();
            for (JsonElement el : hits) {
                JsonObject o = el.getAsJsonObject();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", str(o, "project_id"));
                m.put("title", str(o, "title"));
                m.put("description", str(o, "description"));
                m.put("author", str(o, "author"));
                m.put("downloads", o.has("downloads") ? o.get("downloads").getAsLong() : 0);
                m.put("icon", o.has("icon_url") && !o.get("icon_url").isJsonNull() ? o.get("icon_url").getAsString() : "");
                arr.add(m);
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("mod", core.supportsMods());
            r.put("results", arr);
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleModsInstall(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            Instance inst = App.store().get(req.has("id") ? req.get("id").getAsString() : "");
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            CoreType core = inst.coreType();
            if (!core.supportsPlugins() && !core.supportsMods()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "当前核心不支持安装插件或模组"));
                return;
            }
            String projectId = str(req, "projectId");
            if (projectId.isEmpty()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "缺少项目 ID"));
                return;
            }
            String loader = loaderName(core);
            String mc = inst.mcVersion;
            boolean fallback = false;
            JsonArray vers = fetchModVersions(projectId, loader, mc);
            if (vers.size() == 0) {
                vers = fetchModVersions(projectId, loader, null);
                fallback = true;
            }
            if (vers.size() == 0) {
                sendJson(ex, 200, Map.of("ok", false, "error", "Modrinth 上没有适配 " + core.label + " " + mc + " 的版本"));
                return;
            }
            JsonObject ver = vers.get(0).getAsJsonObject();
            JsonObject file = pickModFile(ver);
            if (file == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "没有可下载的文件"));
                return;
            }
            String url = str(file, "url");
            String filename = safeName(str(file, "filename"));
            long size = file.has("size") ? file.get("size").getAsLong() : -1;
            Path folder = Paths.get(inst.dir, core.supportsMods() ? "mods" : "plugins");
            Files.createDirectories(folder);
            Downloader.download(url, folder.resolve(filename), size, null);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("filename", filename);
            r.put("fallback", fallback);
            r.put("versionName", str(ver, "name"));
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static String loaderName(CoreType core) {
        switch (core) {
            case FABRIC:
                return "fabric";
            case FOLIA:
                return "folia";
            case SPIGOT:
                return "spigot";
            case BUKKIT:
                return "bukkit";
            default:
                return "paper";
        }
    }

    private static JsonArray fetchModVersions(String projectId, String loader, String mc) throws IOException, InterruptedException {
        StringBuilder url = new StringBuilder("https://api.modrinth.com/v2/project/")
                .append(URLEncoder.encode(projectId, StandardCharsets.UTF_8)).append("/version");
        boolean first = true;
        if (loader != null) {
            url.append(first ? "?" : "&").append("loaders=").append(URLEncoder.encode("[\"" + loader + "\"]", StandardCharsets.UTF_8));
            first = false;
        }
        if (mc != null && !mc.isBlank()) {
            url.append(first ? "?" : "&").append("game_versions=").append(URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8));
        }
        return Downloader.getJson(url.toString()).getAsJsonArray();
    }

    private static JsonObject pickModFile(JsonObject version) {
        JsonArray files = version.getAsJsonArray("files");
        if (files == null || files.size() == 0) {
            return null;
        }
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("primary") && f.get("primary").getAsBoolean()) {
                return f;
            }
        }
        return files.get(0).getAsJsonObject();
    }

    private static String safeName(String filename) {
        String s = filename == null ? "" : filename.replaceAll("[\\\\/:*?\"<>|]", "_");
        return s.isBlank() ? "download.jar" : s;
    }

    // ---------- 玩家 ----------

    private static void handlePlayers(HttpExchange ex) throws IOException {
        try {
            String id = queryParam(ex, "id");
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("ops", readNames(Paths.get(inst.dir, "ops.json")));
            r.put("whitelist", readNames(Paths.get(inst.dir, "whitelist.json"), "name"));
            r.put("banned", readNames(Paths.get(inst.dir, "banned-players.json"), "name"));
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static List<String> readNames(Path file) {
        return readNames(file, "name");
    }

    private static List<String> readNames(Path file, String field) {
        List<String> names = new ArrayList<>();
        try {
            if (!Files.isRegularFile(file)) {
                return names;
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement el = JsonParser.parseString(text);
            if (el.isJsonArray()) {
                for (JsonElement e : el.getAsJsonArray()) {
                    if (e.isJsonObject()) {
                        JsonObject o = e.getAsJsonObject();
                        if (o.has(field) && o.get(field).isJsonPrimitive()) {
                            names.add(o.get(field).getAsString());
                        } else if (o.has("name")) {
                            names.add(o.get("name").getAsString());
                        }
                    } else if (e.isJsonPrimitive()) {
                        names.add(e.getAsString());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return names;
    }

    private static void handlePlayersAction(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = str(req, "id");
            String action = str(req, "action");
            String player = str(req, "player").trim();
            Instance inst = App.store().get(id);
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            if (player.isEmpty() || !player.matches("[A-Za-z0-9_]{1,16}")) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请输入正确的玩家名（1-16 位字母/数字/下划线）"));
                return;
            }
            String cmd;
            switch (action) {
                case "op": cmd = "op " + player; break;
                case "deop": cmd = "deop " + player; break;
                case "whitelist-add": cmd = "whitelist add " + player; break;
                case "whitelist-remove": cmd = "whitelist remove " + player; break;
                case "kick": cmd = "kick " + player; break;
                case "ban": cmd = "ban " + player; break;
                case "pardon": cmd = "pardon " + player; break;
                default:
                    sendJson(ex, 200, Map.of("ok", false, "error", "未知操作"));
                    return;
            }
            ServerProcess p = SESSIONS.get(id);
            if (p == null || !p.sendCommand(cmd)) {
                sendJson(ex, 200, Map.of("ok", false, "error", "服务器未运行，无法执行"));
                return;
            }
            sendJson(ex, 200, Map.of("ok", true, "cmd", cmd));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    // ---------- 穿透（UPnP + FRP） ----------

    private static boolean isFrpRunning(String id) {
        FrpTunnel t = TUNNELS.get(id);
        return t != null && t.isRunning();
    }

    private static void handleTunnelInfo(HttpExchange ex) throws IOException {
        try {
            String id = queryParam(ex, "id");
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("localIp", Upnp.localIp());
            r.put("frpRunning", id != null && isFrpRunning(id));
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleUpnp(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String action = str(req, "action");
            int innerPort = req.has("innerPort") ? req.get("innerPort").getAsInt() : 25565;
            int outerPort = req.has("outerPort") ? req.get("outerPort").getAsInt() : innerPort;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            switch (action) {
                case "detect": {
                    r.put("localIp", Upnp.localIp());
                    try {
                        r.put("publicIp", Upnp.publicIp());
                    } catch (Exception e) {
                        r.put("publicIp", "");
                        r.put("warn", "无法获取公网 IP：" + friendly(e));
                    }
                    break;
                }
                case "map": {
                    String ip = Upnp.localIp();
                    Upnp.Mapping m = Upnp.addPortMapping(outerPort, ip, innerPort, "Flint Minecraft Server");
                    r.put("localIp", ip);
                    r.put("externalIp", m.externalIp());
                    r.put("externalPort", m.externalPort());
                    r.put("innerPort", innerPort);
                    break;
                }
                case "unmap": {
                    Upnp.deletePortMapping(outerPort);
                    r.put("outerPort", outerPort);
                    break;
                }
                default:
                    sendJson(ex, 200, Map.of("ok", false, "error", "未知操作"));
                    return;
            }
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleFrpStart(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            Instance inst = App.store().get(str(req, "id"));
            if (inst == null) {
                sendJson(ex, 200, Map.of("ok", false, "error", "实例不存在"));
                return;
            }
            String server = str(req, "server").trim();
            int serverPort = req.has("serverPort") ? req.get("serverPort").getAsInt() : 7000;
            String token = str(req, "token").trim();
            int remotePort = req.has("remotePort") ? req.get("remotePort").getAsInt() : 0;
            if (server.isEmpty()) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请填写 frps 服务器地址"));
                return;
            }
            if (remotePort <= 0 || remotePort > 65535) {
                sendJson(ex, 200, Map.of("ok", false, "error", "请填写正确的远程端口（1-65535）"));
                return;
            }
            int localPort = 25565;
            try {
                localPort = Integer.parseInt(ServerProperties.load(Paths.get(inst.dir).resolve("server.properties"))
                        .getOrDefault("server-port", "25565").trim());
            } catch (Exception ignored) {
            }
            inst.frpServer = server;
            inst.frpServerPort = serverPort;
            inst.frpToken = token;
            inst.frpRemotePort = remotePort;
            App.store().save();

            Path exe = FrpTunnel.ensureDownloaded((st, done, total) ->
                    broadcastEvent("frp-progress", inst.id, "status", st == null ? "准备 frpc…" : st));
            FrpTunnel tunnel = TUNNELS.computeIfAbsent(inst.id, k -> new FrpTunnel());
            final int lp = localPort;
            tunnel.start(exe, server, serverPort, token, inst.id.substring(0, Math.min(8, inst.id.length())),
                    lp, remotePort,
                    line -> broadcastEvent("frp-log", inst.id, "text", line),
                    () -> broadcastEvent("frp", inst.id, "running", false));
            broadcastEvent("frp", inst.id, "running", true);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("ok", true);
            r.put("localPort", lp);
            r.put("remotePort", remotePort);
            sendJson(ex, 200, r);
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void handleFrpStop(HttpExchange ex) throws IOException {
        try {
            JsonObject req = body(ex);
            String id = str(req, "id");
            FrpTunnel t = TUNNELS.get(id);
            if (t != null) {
                t.stop();
            }
            broadcastEvent("frp", id, "running", false);
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    private static void broadcastEvent(String type, String id, String field, Object value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("id", id);
        m.put(field, value);
        broadcast(m);
    }

    // ---------- 全局设置 ----------

    private static void handleSettings(HttpExchange ex) throws IOException {
        try {
            mcs.core.AppSettings s = App.settings();
            if ("GET".equalsIgnoreCase(ex.getRequestMethod())) {
                Map<String, Object> r = new LinkedHashMap<>();
                r.put("ok", true);
                r.put("defaultMaxMemMb", s.defaultMaxMemMb);
                r.put("defaultAutoRestart", s.defaultAutoRestart);
                r.put("useBmcl", s.useBmcl);
                r.put("preferTunaJava", s.preferTunaJava);
                r.put("consoleFontSize", s.consoleFontSize);
                r.put("reduceMotion", s.reduceMotion);
                r.put("confirmOnExit", s.confirmOnExit);
                r.put("flintNodeAddr", s.flintNodeAddr == null ? "" : s.flintNodeAddr);
                r.put("flintNodePort", s.flintNodePort);
                r.put("flintNodeToken", s.flintNodeToken == null ? "" : s.flintNodeToken);
                r.put("bgEnabled", s.bgEnabled);
                r.put("bgOpacity", s.bgOpacity);
                sendJson(ex, 200, r);
                return;
            }
            JsonObject req = body(ex);
            if (req.has("defaultMaxMemMb") && !req.get("defaultMaxMemMb").isJsonNull()) {
                s.defaultMaxMemMb = Math.max(256, Math.min(65536, req.get("defaultMaxMemMb").getAsInt()));
            }
            if (req.has("defaultAutoRestart") && !req.get("defaultAutoRestart").isJsonNull()) {
                s.defaultAutoRestart = req.get("defaultAutoRestart").getAsBoolean();
            }
            if (req.has("useBmcl") && !req.get("useBmcl").isJsonNull()) {
                s.useBmcl = req.get("useBmcl").getAsBoolean();
            }
            if (req.has("preferTunaJava") && !req.get("preferTunaJava").isJsonNull()) {
                s.preferTunaJava = req.get("preferTunaJava").getAsBoolean();
            }
            if (req.has("consoleFontSize") && !req.get("consoleFontSize").isJsonNull()) {
                int f = req.get("consoleFontSize").getAsInt();
                if (f >= 11 && f <= 20) {
                    s.consoleFontSize = f;
                }
            }
            if (req.has("reduceMotion") && !req.get("reduceMotion").isJsonNull()) {
                s.reduceMotion = req.get("reduceMotion").getAsBoolean();
            }
            if (req.has("confirmOnExit") && !req.get("confirmOnExit").isJsonNull()) {
                s.confirmOnExit = req.get("confirmOnExit").getAsBoolean();
            }
            if (req.has("flintNodeAddr") && !req.get("flintNodeAddr").isJsonNull()) {
                s.flintNodeAddr = req.get("flintNodeAddr").getAsString().trim();
            }
            if (req.has("flintNodePort") && !req.get("flintNodePort").isJsonNull()) {
                s.flintNodePort = Math.max(1, req.get("flintNodePort").getAsInt());
            }
            if (req.has("flintNodeToken") && !req.get("flintNodeToken").isJsonNull()) {
                s.flintNodeToken = req.get("flintNodeToken").getAsString().trim();
            }
            if (req.has("bgEnabled") && !req.get("bgEnabled").isJsonNull()) {
                s.bgEnabled = req.get("bgEnabled").getAsBoolean();
            }
            if (req.has("bgOpacity") && !req.get("bgOpacity").isJsonNull()) {
                s.bgOpacity = Math.max(0, Math.min(100, req.get("bgOpacity").getAsInt()));
            }
            s.save();
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception e) {
            sendJson(ex, 200, Map.of("ok", false, "error", friendly(e)));
        }
    }

    // ---------- 退出 ----------

    private static void handleShutdown(HttpExchange ex) throws IOException {
        try {
            sendJson(ex, 200, Map.of("ok", true));
        } catch (Exception ignored) {
        }
        new Thread(() -> {
            try {
                for (FrpTunnel t : TUNNELS.values()) {
                    t.stop();
                }
                for (ServerProcess p : SESSIONS.values()) {
                    if (p.isActive()) {
                        p.stop();
                    }
                }
                long end = System.currentTimeMillis() + 12000;
                while (System.currentTimeMillis() < end) {
                    boolean any = false;
                    for (ServerProcess p : SESSIONS.values()) {
                        if (p.isActive()) {
                            any = true;
                        }
                    }
                    if (!any) {
                        break;
                    }
                    Thread.sleep(300);
                }
            } catch (Exception ignored) {
            }
            Runtime.getRuntime().halt(0);
        }, "flint-shutdown").start();
    }

    // ---------- 进程会话与事件 ----------

    private static ServerProcess session(Instance inst) {
        return SESSIONS.computeIfAbsent(inst.id, id -> {
            ServerProcess p = new ServerProcess();
            p.addListener(new ServerProcess.Listener() {
                @Override
                public void onLine(ServerProcess.LogLine line) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("type", "log");
                    m.put("id", id);
                    m.put("text", line.text());
                    m.put("kind", line.kind().name());
                    m.put("time", line.time());
                    broadcast(m);
                }

                @Override
                public void onState(ServerProcess.State state, int exitCode) {
                    dlog("state " + id + " " + state + " code=" + exitCode);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("type", "state");
                    m.put("id", id);
                    m.put("state", state.name());
                    m.put("exitCode", exitCode);
                    broadcast(m);
                }
            });
            return p;
        });
    }

    private static void broadcast(Object evt) {
        byte[] payload = ("data: " + GSON.toJson(evt) + "\n\n").getBytes(StandardCharsets.UTF_8);
        for (HttpExchange ex : SSE_CLIENTS) {
            try {
                synchronized (ex) {
                    OutputStream os = ex.getResponseBody();
                    os.write(payload);
                    os.flush();
                }
            } catch (Exception e) {
                SSE_CLIENTS.remove(ex);
            }
        }
    }

    // ---------- Java 解析 ----------

    private static synchronized List<JavaInfo> javas() {
        if (javas == null) {
            javas = JavaFinder.detect();
        }
        return javas;
    }

    private static JavaInfo resolveJava(Instance inst) {
        List<JavaInfo> list = javas();
        if (inst.javaPath != null && !inst.javaPath.isEmpty()) {
            for (JavaInfo j : list) {
                if (JavaFinder.samePath(j.path(), inst.javaPath)) {
                    return j;
                }
            }
            JavaInfo probed = JavaFinder.probe(Paths.get(inst.javaPath));
            if (probed != null) {
                return probed;
            }
        }
        int req = JavaReq.required(inst.mcVersion);
        JavaInfo best = null;
        for (JavaInfo j : list) {
            if (j.major() >= req && (best == null || j.major() < best.major())) {
                best = j;
            }
        }
        if (best != null) {
            return best;
        }
        return list.isEmpty() ? null : list.get(0);
    }

    // ---------- 静态文件 ----------

    private static void handleStatic(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) {
            path = "/index.html";
        }
        if (path.contains("..")) {
            sendText(ex, 404, "not found");
            return;
        }
        byte[] data = loadWeb(path.substring(1));
        if (data == null) {
            sendText(ex, 404, "not found");
            return;
        }
        ex.getResponseHeaders().set("Content-Type", contentType(path));
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    private static byte[] loadWeb(String name) {
        try {
            for (Path base : new Path[]{Paths.get("ui-web"), Paths.get("dist", "ui-web")}) {
                Path p = base.resolve(name);
                if (Files.isRegularFile(p)) {
                    return Files.readAllBytes(p);
                }
            }
        } catch (Exception ignored) {
        }
        try (InputStream in = BridgeServer.class.getResourceAsStream("/mcs/resources/web/" + name)) {
            if (in != null) {
                return in.readAllBytes();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String contentType(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html")) return "text/html; charset=utf-8";
        if (p.endsWith(".css")) return "text/css; charset=utf-8";
        if (p.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".json")) return "application/json; charset=utf-8";
        return "application/octet-stream";
    }

    // ---------- 工具 ----------

    private static void dlog(String s) {
        try {
            Files.writeString(App.dataDir().resolve("bridge.log"),
                    java.time.LocalDateTime.now() + " " + s + "\n",
                    StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Exception ignored) {
        }
    }

    private static void sendJson(HttpExchange ex, int code, Object obj) throws IOException {
        byte[] data = GSON.toJson(obj).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    private static void sendText(HttpExchange ex, int code, String text) throws IOException {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(code, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    private static JsonObject body(HttpExchange ex) throws IOException {
        String s = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return s.isBlank() ? new JsonObject() : JsonParser.parseString(s).getAsJsonObject();
    }

    private static String queryParam(HttpExchange ex, String key) {
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) {
            return null;
        }
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            if (i > 0 && kv.substring(0, i).equals(key)) {
                return java.net.URLDecoder.decode(kv.substring(i + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) {
            return "";
        }
        try {
            return o.get(key).getAsString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException exc) throws IOException {
                    Files.deleteIfExists(d);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ignored) {
        }
    }

    private static Map<String, Object> err(Exception e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", false);
        m.put("error", friendly(e));
        return m;
    }

    private static String friendly(Throwable t) {
        if (t == null) {
            return "未知错误";
        }
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) {
            c = c.getCause();
        }
        String m = c.getMessage();
        return (m == null || m.isBlank()) ? c.getClass().getSimpleName() : m;
    }
}
