package mcs.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mcs.App;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * FRP 内网穿透客户端管理：下载 frp 发布包、生成配置、启动/停止 frpc。
 */
public class FrpTunnel {
    private static final String LATEST_API = "https://api.github.com/repos/fatedier/frp/releases/latest";
    private static final String[] MIRRORS = {"", "https://ghfile.geekertao.top/", "https://gh-proxy.com/"};

    private volatile Process process;
    private volatile Consumer<String> lineSink;
    private volatile Runnable onExit;

    public boolean isRunning() {
        Process p = process;
        return p != null && p.isAlive();
    }

    public static Path frpDir() {
        return App.dataDir().resolve("tools").resolve("frp");
    }

    public static Path frpcExe() {
        return frpDir().resolve("frpc.exe");
    }

    /**
     * 确保 frpc.exe 已就绪；没有就从 GitHub Releases 下载 frp 发布包并解压。
     */
    public static Path ensureDownloaded(Progress p) throws IOException, InterruptedException {
        Path dir = frpDir();
        Path exe = frpcExe();
        if (Files.isRegularFile(exe)) {
            return exe;
        }
        Files.createDirectories(dir);
        if (p != null) {
            p.report("正在获取 frp 版本信息…", 0, 0);
        }
        JsonObject rel = Downloader.getJson(LATEST_API).getAsJsonObject();
        String tag = rel.get("tag_name").getAsString();
        String assetUrl = null;
        long size = -1;
        JsonArray assets = rel.getAsJsonArray("assets");
        for (JsonElement el : assets) {
            JsonObject a = el.getAsJsonObject();
            String name = a.get("name").getAsString();
            if (name.contains("windows_amd64") && name.endsWith(".zip")) {
                assetUrl = a.get("browser_download_url").getAsString();
                size = a.has("size") ? a.get("size").getAsLong() : -1;
                break;
            }
        }
        if (assetUrl == null) {
            throw new IOException("没有找到适用于 Windows 的 frp 发布包");
        }
        Path zip = dir.resolve("frp.zip");
        IOException last = null;
        boolean ok = false;
        for (String mirror : MIRRORS) {
            try {
                if (p != null) {
                    p.report("正在下载 frp " + tag + "（约 14 MB）…", 0, size);
                }
                Downloader.download(mirror + assetUrl, zip, size, (s, d, t) -> {
                    if (p != null && t > 0) {
                        p.report(null, d, t);
                    }
                });
                ok = true;
                break;
            } catch (IOException e) {
                last = e;
                Files.deleteIfExists(zip);
            }
        }
        if (!ok) {
            throw last != null ? last : new IOException("frp 下载失败");
        }
        if (p != null) {
            p.report("正在解压 frpc…", 0, 0);
        }
        boolean gotClient = false;
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(Files.newInputStream(zip)))) {
            ZipEntry e;
            byte[] buf = new byte[128 * 1024];
            while ((e = zis.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                String lower = name.toLowerCase();
                if (e.isDirectory() || !(lower.endsWith("/frpc.exe") || lower.endsWith("/frps.exe"))) {
                    continue;
                }
                Path out = dir.resolve(lower.endsWith("/frpc.exe") ? "frpc.exe" : "frps.exe");
                try (OutputStream os = Files.newOutputStream(out)) {
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        os.write(buf, 0, n);
                    }
                }
                if (lower.endsWith("/frpc.exe")) {
                    gotClient = true;
                }
            }
        }
        Files.deleteIfExists(zip);
        if (!gotClient || !Files.isRegularFile(exe)) {
            throw new IOException("frp 压缩包里没有找到 frpc.exe");
        }
        return exe;
    }

    /**
     * 生成 frpc TOML 配置并启动。
     */
    public void start(Path frpcExe, String server, int serverPort, String token, String name,
                      int localPort, int remotePort, Consumer<String> lineSink, Runnable onExit) throws IOException {
        stop();
        Files.createDirectories(frpDir());
        Path cfg = frpDir().resolve("frpc-" + safe(name) + ".toml");
        StringBuilder sb = new StringBuilder();
        sb.append("serverAddr = \"").append(server.trim()).append("\"\n");
        sb.append("serverPort = ").append(serverPort).append("\n");
        sb.append("loginFailExit = false\n");
        if (token != null && !token.isBlank()) {
            sb.append("auth.method = \"token\"\n");
            sb.append("auth.token = \"").append(token.trim().replace("\"", "\\\"")).append("\"\n");
        }
        sb.append("\n[[proxies]]\n");
        sb.append("name = \"").append(safe(name)).append("\"\n");
        sb.append("type = \"tcp\"\n");
        sb.append("localIP = \"127.0.0.1\"\n");
        sb.append("localPort = ").append(localPort).append("\n");
        sb.append("remotePort = ").append(remotePort).append("\n");
        Files.writeString(cfg, sb.toString(), StandardCharsets.UTF_8);

        ProcessBuilder pb = new ProcessBuilder(frpcExe.toString(), "-c", cfg.toString());
        pb.directory(frpDir().toFile());
        pb.redirectErrorStream(true);
        Process proc = pb.start();
        this.process = proc;
        this.lineSink = lineSink;
        this.onExit = onExit;
        Thread reader = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    Consumer<String> sink = this.lineSink;
                    if (sink != null) {
                        sink.accept(line);
                    }
                }
            } catch (IOException ignored) {
            }
        }, "flint-frpc-out");
        reader.setDaemon(true);
        reader.start();
        Thread waiter = new Thread(() -> {
            try {
                proc.waitFor();
            } catch (InterruptedException ignored) {
            }
            if (this.process == proc) {
                this.process = null;
            }
            Runnable exit = this.onExit;
            if (exit != null) {
                exit.run();
            }
        }, "flint-frpc-wait");
        waiter.setDaemon(true);
        waiter.start();
        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
    }

    public void stop() {
        Process p = process;
        process = null;
        if (p != null && p.isAlive()) {
            p.destroy();
            try {
                if (!p.waitFor(3, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException ignored) {
                p.destroyForcibly();
            }
        }
    }

    private static String safe(String s) {
        String t = s == null ? "" : s.replaceAll("[^a-zA-Z0-9_-]", "_");
        return t.isEmpty() ? "tunnel" : t;
    }
}
