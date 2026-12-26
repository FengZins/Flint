package mcs.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mcs.App;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Modrinth 整合包（.mrpack）导入：安装对应核心、下载 mods/config 等文件、解压 overrides。
 */
public final class ModpackInstaller {
    public record PackFile(String path, String url, long size) {
    }

    public record PackInfo(String name, String mcVersion, String loader, String loaderVersion, List<PackFile> files) {
    }

    private ModpackInstaller() {
    }

    public static PackInfo read(Path pack) throws IOException {
        try (ZipFile zf = new ZipFile(pack.toFile())) {
            ZipEntry e = zf.getEntry("modrinth.index.json");
            if (e == null) {
                throw new IOException("不是有效的 Modrinth 整合包（缺少 modrinth.index.json）");
            }
            String json;
            try (InputStream in = zf.getInputStream(e)) {
                json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String name = root.has("name") ? root.get("name").getAsString() : "整合包";
            name = name.trim();
            if (name.length() > 32) {
                name = name.substring(0, 32);
            }
            JsonObject deps = root.getAsJsonObject("dependencies");
            if (deps == null || !deps.has("minecraft")) {
                throw new IOException("整合包缺少 Minecraft 版本信息");
            }
            String mc = deps.get("minecraft").getAsString();
            String loader;
            String loaderVer = "";
            if (deps.has("fabric-loader")) {
                loader = "fabric";
                loaderVer = deps.get("fabric-loader").getAsString();
            } else if (deps.has("forge") && !deps.get("forge").isJsonNull() && !deps.get("forge").getAsString().isBlank()) {
                loader = "forge";
                loaderVer = deps.get("forge").getAsString();
            } else if (deps.has("neoforge") || deps.has("forge")) {
                throw new IOException("暂不支持 NeoForge 整合包，目前支持 Forge / Fabric 整合包与原版整合包");
            } else {
                loader = "vanilla";
            }
            List<PackFile> files = new ArrayList<>();
            if (root.has("files")) {
                JsonArray arr = root.getAsJsonArray("files");
                for (JsonElement el : arr) {
                    JsonObject o = el.getAsJsonObject();
                    String path = o.has("path") ? o.get("path").getAsString() : "";
                    if (path.isEmpty() || path.contains("..") || path.startsWith("/") || path.startsWith("\\")) {
                        continue;
                    }
                    if (o.has("env")) {
                        JsonObject env = o.getAsJsonObject("env");
                        if (env.has("server") && "unsupported".equalsIgnoreCase(env.get("server").getAsString())) {
                            continue;
                        }
                    }
                    JsonArray downloads = o.getAsJsonArray("downloads");
                    if (downloads == null || downloads.isEmpty()) {
                        continue;
                    }
                    String url = downloads.get(0).getAsString();
                    long size = o.has("fileSize") ? o.get("fileSize").getAsLong() : -1;
                    files.add(new PackFile(path, url, size));
                }
            }
            return new PackInfo(name, mc, loader, loaderVer, files);
        }
    }

    /**
     * 把整合包安装到指定目录，返回待保存的实例对象（尚未写入 InstanceStore）。
     */
    public static Instance install(Path pack, Path dir, Progress p) throws IOException, InterruptedException {
        PackInfo info = read(pack);
        Files.createDirectories(dir);
        int req = JavaReq.required(info.mcVersion());
        List<JavaInfo> list = JavaFinder.detect();
        JavaInfo java = JavaFinder.pickFor(list, req);
        if ("fabric".equals(info.loader())) {
            if (java == null || java.major() < req) {
                throw new IOException("导入 Fabric 整合包需要本机有可用的 Java " + req + "，请先在设置里下载");
            }
            report(p, "正在安装 Fabric 服务端（" + info.mcVersion() + "）…", 0, 0);
            CoreInstaller.install(CoreType.FABRIC, info.mcVersion(), dir, java.path(), (s, d, t) -> report(p, s, d, t));
        } else if ("forge".equals(info.loader())) {
            report(p, "正在安装 Forge 服务端（" + info.mcVersion() + "）…", 0, 0);
            CoreInstaller.installForge(info.mcVersion(), info.loaderVersion(), dir, java == null ? null : java.path(), (s, d, t) -> report(p, s, d, t));
        } else {
            report(p, "正在下载原版服务端（" + info.mcVersion() + "）…", 0, 0);
            CoreInstaller.install(CoreType.VANILLA, info.mcVersion(), dir, null, (s, d, t) -> report(p, s, d, t));
        }

        // 下载整合包列出的文件
        long total = 0;
        for (PackFile f : info.files()) {
            if (f.size() > 0) {
                total += f.size();
            }
        }
        final long totalF = Math.max(0, total);
        long doneBefore = 0;
        int idx = 0;
        for (PackFile f : info.files()) {
            idx++;
            Path out = dir.resolve(f.path()).normalize();
            if (!out.startsWith(dir)) {
                continue;
            }
            String shortPath = f.path().length() > 38 ? f.path().substring(0, 38) + "…" : f.path();
            report(p, "正在下载整合包文件（" + idx + "/" + info.files().size() + "）：" + shortPath, doneBefore, totalF);
            final long base = doneBefore;
            Downloader.download(f.url(), out, f.size(), (s, d, t) -> report(p, null, base + d, totalF));
            if (f.size() > 0) {
                doneBefore += f.size();
            }
        }

        // 解压 overrides 与 server-overrides
        report(p, "正在解压整合包配置…", 0, 0);
        try (ZipFile zf = new ZipFile(pack.toFile())) {
            extractDir(zf, "overrides/", dir);
            extractDir(zf, "server-overrides/", dir);
        }

        LinkedHashMap<String, String> defaults = new LinkedHashMap<>();
        defaults.put("motd", info.name());
        defaults.put("server-port", "25565");
        defaults.put("max-players", "20");
        defaults.put("online-mode", "true");
        ServerProperties.apply(dir.resolve("server.properties"), Map.of(), defaults);

        Instance inst = new Instance();
        inst.id = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        inst.name = info.name();
        inst.dir = dir.toAbsolutePath().toString();
        inst.core = "fabric".equals(info.loader()) ? CoreType.FABRIC.name()
                : ("forge".equals(info.loader()) ? CoreType.FORGE.name() : CoreType.VANILLA.name());
        inst.mcVersion = info.mcVersion();
        inst.javaPath = java != null ? java.path().toString() : "";
        inst.minMemMb = 512;
        inst.maxMemMb = App.settings().defaultMaxMemMb;
        inst.jvmArgs = "";
        inst.autoRestart = App.settings().defaultAutoRestart;
        inst.createdAt = System.currentTimeMillis();
        report(p, "整合包导入完成", 1, 1);
        return inst;
    }

    private static void extractDir(ZipFile zf, String prefix, Path dir) throws IOException {
        Enumeration<? extends ZipEntry> en = zf.entries();
        byte[] buf = new byte[128 * 1024];
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            String name = e.getName().replace('\\', '/');
            if (!name.startsWith(prefix) || e.isDirectory()) {
                continue;
            }
            String rel = name.substring(prefix.length());
            if (rel.isEmpty()) {
                continue;
            }
            Path out = dir.resolve(rel).normalize();
            if (!out.startsWith(dir)) {
                continue;
            }
            Files.createDirectories(out.getParent());
            try (InputStream in = zf.getInputStream(e); OutputStream os = new BufferedOutputStream(Files.newOutputStream(out))) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                }
            }
        }
    }

    private static void report(Progress p, String status, long done, long total) {
        if (p != null) {
            p.report(status, done, total);
        }
    }
}
