package mcs.bridge;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import mcs.App;
import mcs.core.Instance;
import mcs.core.JavaFinder;
import mcs.core.JavaInfo;
import mcs.core.JavaReq;
import mcs.core.ServerProcess;
import mcs.core.ServerProperties;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * Flint 的本地 HTTP 桥接服务：复用 mcs.core 的核心能力（实例、进程、日志），
 * 给 Web UI（Edge --app / Electron）提供 JSON + SSE 接口。
 *
 * 仅监听 127.0.0.1。启动后 stdout 打印 FLINT_WEB_READY <url>。
 */
public final class BridgeServer {
    private static final Gson GSON = new Gson();
    private static final Map<String, ServerProcess> SESSIONS = new ConcurrentHashMap<>();
    private static final List<HttpExchange> SSE_CLIENTS = new CopyOnWriteArrayList<>();
    private static volatile List<JavaInfo> javas;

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
        server.createContext("/", BridgeServer::handleStatic);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("FLINT_WEB_READY http://127.0.0.1:" + port + "/");
    }

    // ---------- API ----------

    private static void handleState(HttpExchange ex) throws IOException {
        try {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("version", App.VERSION);
            out.put("dataDir", App.dataDir().toString());
            List<String> jl = new ArrayList<>();
            for (JavaInfo j : javas()) {
                jl.add(j.label());
            }
            out.put("javas", jl);

            List<Map<String, Object>> arr = new ArrayList<>();
            for (Instance it : App.store().all()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", it.id);
                m.put("name", it.name);
                m.put("core", it.core);
                m.put("coreLabel", it.coreType().label);
                m.put("mcVersion", it.mcVersion);
                m.put("dir", it.dir);
                m.put("maxMemMb", it.maxMemMb);
                m.put("minMemMb", it.minMemMb);
                m.put("autoRestart", it.autoRestart);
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
            if (!Files.isRegularFile(dir.resolve("server.jar"))) {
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
