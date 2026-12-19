package mcs.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mcs.App;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CoreInstaller {
    private static final String BMCL = "https://bmclapi2.bangbang93.com";
    private static final String MOJANG_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String FILL_API = "https://fill.papermc.io/v3/projects";
    private static final String PURPUR_API = "https://api.purpurmc.org/v2/purpur";
    private static final String FABRIC_META = "https://meta.fabricmc.net/v2";
    private static final String GETBUKKIT_API = "https://getbukkit.org/api/jars";
    private static final String GETBUKKIT_DL = "https://download.getbukkit.org";
    private static final String LEAVES_RELEASES = "https://api.github.com/repos/LeavesMC/Leaves/releases?per_page=100";
    private static final String GH_MIRROR = "https://gh-proxy.com/";
    private static final Pattern LEAVES_TAG = Pattern.compile("^(\\d+(?:\\.\\d+)+)-");
    private static final long CACHE_MS = 10 * 60 * 1000L;

    private static JsonObject getBukkitCache;
    private static long getBukkitAt;
    private static Map<String, LeavesBuild> leavesCache;
    private static long leavesAt;

    private record LeavesBuild(String url, long size) {
    }

    private CoreInstaller() {
    }

    public static List<String> fetchVersions(CoreType type) throws IOException, InterruptedException {
        switch (type) {
            case VANILLA:
                return vanillaVersions();
            case PAPER:
                return fillVersions("paper");
            case FOLIA:
                return fillVersions("folia");
            case PURPUR:
                return purpurVersions();
            case FABRIC:
                return fabricVersions();
            case SPIGOT:
                return getBukkitVersions("spigot");
            case BUKKIT:
                return getBukkitVersions("craftbukkit");
            case LEAVES:
                return new ArrayList<>(leavesBuilds().keySet());
            default:
                return List.of();
        }
    }

    public static void install(CoreType type, String version, Path dir, Path javaExe, Progress p) throws IOException, InterruptedException {
        Files.createDirectories(dir);
        Path target = dir.resolve("server.jar");
        report(p, "正在获取下载地址…", 0, 0);
        switch (type) {
            case VANILLA:
                installVanilla(version, target, p);
                break;
            case PAPER:
                installFill("paper", "Paper", version, target, p);
                break;
            case FOLIA:
                installFill("folia", "Folia", version, target, p);
                break;
            case PURPUR:
                installPurpur(version, target, p);
                break;
            case SPIGOT:
                installGetBukkit("spigot", "Spigot", version, target, p);
                break;
            case BUKKIT:
                installGetBukkit("craftbukkit", "Bukkit", version, target, p);
                break;
            case FABRIC:
                installFabric(version, dir, javaExe, p);
                break;
            case LEAVES:
                installLeaves(version, target, p);
                break;
        }
        report(p, "安装完成", 1, 1);
    }

    // ---------- Vanilla ----------

    private static List<String> vanillaVersions() throws IOException, InterruptedException {
        JsonElement root;
        if (App.settings().useBmcl) {
            try {
                root = Downloader.getJson(BMCL + "/mc/game/version_manifest_v2.json");
            } catch (IOException e) {
                root = Downloader.getJson(MOJANG_MANIFEST);
            }
        } else {
            root = Downloader.getJson(MOJANG_MANIFEST);
        }
        List<String> out = new ArrayList<>();
        for (JsonElement el : root.getAsJsonObject().getAsJsonArray("versions")) {
            JsonObject o = el.getAsJsonObject();
            if ("release".equals(o.get("type").getAsString())) {
                out.add(o.get("id").getAsString());
            }
        }
        return out;
    }

    private static void installVanilla(String version, Path target, Progress p) throws IOException, InterruptedException {
        JsonObject versionJson = null;
        if (App.settings().useBmcl) {
            try {
                versionJson = Downloader.getJson(BMCL + "/version/" + version + "/json").getAsJsonObject();
            } catch (IOException ignored) {
            }
        }
        if (versionJson == null) {
            JsonElement manifest = Downloader.getJson(MOJANG_MANIFEST);
            for (JsonElement el : manifest.getAsJsonObject().getAsJsonArray("versions")) {
                JsonObject o = el.getAsJsonObject();
                if (version.equals(o.get("id").getAsString())) {
                    versionJson = Downloader.getJson(o.get("url").getAsString()).getAsJsonObject();
                    break;
                }
            }
            if (versionJson == null) {
                throw new IOException("找不到版本 " + version);
            }
        }
        JsonObject downloads = versionJson.getAsJsonObject("downloads");
        JsonObject server = downloads == null ? null : downloads.getAsJsonObject("server");
        if (server == null) {
            throw new IOException("该版本没有服务端");
        }
        long size = server.has("size") ? server.get("size").getAsLong() : -1;
        String official = server.get("url").getAsString();
        report(p, "正在下载 Vanilla " + version + "…", 0, size);
        if (App.settings().useBmcl) {
            try {
                Downloader.download(BMCL + "/version/" + version + "/server", target, size, p);
                return;
            } catch (IOException e) {
                report(p, null, 0, size);
            }
        }
        Downloader.download(official, target, size, p);
    }

    // ---------- Paper / Folia (PaperMC Fill API) ----------

    private static List<String> fillVersions(String project) throws IOException, InterruptedException {
        JsonObject root = Downloader.getJson(FILL_API + "/" + project).getAsJsonObject();
        JsonObject versions = root.getAsJsonObject("versions");
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : versions.entrySet()) {
            for (JsonElement v : e.getValue().getAsJsonArray()) {
                String id = v.getAsString();
                if (id.contains("-rc") || id.contains("-pre") || id.contains("snapshot")) {
                    continue;
                }
                out.add(id);
            }
        }
        return out;
    }

    private static void installFill(String project, String display, String version, Path target, Progress p) throws IOException, InterruptedException {
        JsonArray builds = Downloader.getJson(FILL_API + "/" + project + "/versions/" + version + "/builds").getAsJsonArray();
        JsonObject best = null;
        long bestId = -1;
        for (JsonElement el : builds) {
            JsonObject b = el.getAsJsonObject();
            long id = b.get("id").getAsLong();
            if (id > bestId && serverDownload(b) != null) {
                best = b;
                bestId = id;
            }
        }
        if (best == null) {
            throw new IOException(display + " " + version + " 暂无可用构建");
        }
        JsonObject dl = serverDownload(best);
        String url = dl.get("url").getAsString();
        long size = dl.has("size") ? dl.get("size").getAsLong() : -1;
        String sha = null;
        JsonObject sums = dl.getAsJsonObject("checksums");
        if (sums != null && sums.has("sha256")) {
            sha = sums.get("sha256").getAsString();
        }
        report(p, "正在下载 " + display + " " + version + "（构建 " + bestId + "）…", 0, size);
        Downloader.download(url, target, size, p);
        if (sha != null && !Downloader.sha256(target).equalsIgnoreCase(sha)) {
            Files.deleteIfExists(target);
            throw new IOException("文件校验失败，请重试");
        }
    }

    private static JsonObject serverDownload(JsonObject build) {
        JsonObject dl = build.getAsJsonObject("downloads");
        if (dl == null) {
            return null;
        }
        if (dl.has("server:default")) {
            return dl.getAsJsonObject("server:default");
        }
        for (Map.Entry<String, JsonElement> e : dl.entrySet()) {
            if (e.getKey().startsWith("server")) {
                return e.getValue().getAsJsonObject();
            }
        }
        return null;
    }

    // ---------- Purpur ----------

    private static List<String> purpurVersions() throws IOException, InterruptedException {
        JsonArray arr = Downloader.getJson(PURPUR_API).getAsJsonObject().getAsJsonArray("versions");
        List<String> out = new ArrayList<>();
        for (JsonElement el : arr) {
            out.add(el.getAsString());
        }
        Collections.reverse(out);
        return out;
    }

    private static void installPurpur(String version, Path target, Progress p) throws IOException, InterruptedException {
        report(p, "正在下载 Purpur " + version + "…", 0, -1);
        Downloader.download(PURPUR_API + "/" + version + "/latest/download", target, -1, p);
    }

    // ---------- Fabric ----------

    private static List<String> fabricVersions() throws IOException, InterruptedException {
        JsonArray arr = Downloader.getJson(FABRIC_META + "/versions/game").getAsJsonArray();
        List<String> out = new ArrayList<>();
        for (JsonElement el : arr) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("stable") && o.get("stable").getAsBoolean()) {
                out.add(o.get("version").getAsString());
            }
        }
        return out;
    }

    private static void installFabric(String version, Path dir, Path javaExe, Progress p) throws IOException, InterruptedException {
        if (javaExe == null || !Files.isRegularFile(javaExe)) {
            throw new IOException("安装 Fabric 需要本机有可用的 Java");
        }
        // Fabric meta 已不再提供现成的服务端 jar，改用官方 installer 安装；
        // installer 自己下载原版时会访问连不上的 launchermeta.mojang.com，所以原版 jar 由我们先下好。
        installVanilla(version, dir.resolve("server.jar"), p);
        String meta = Downloader.getString("https://maven.fabricmc.net/net/fabricmc/fabric-installer/maven-metadata.xml");
        String installerVer = null;
        Matcher m = Pattern.compile("<release>([^<]+)</release>").matcher(meta);
        if (m.find()) {
            installerVer = m.group(1).trim();
        }
        if (installerVer == null) {
            Matcher m2 = Pattern.compile("<version>([^<]+)</version>").matcher(meta);
            while (m2.find()) {
                installerVer = m2.group(1).trim();
            }
        }
        if (installerVer == null) {
            throw new IOException("无法获取 Fabric 安装器版本");
        }
        Path installer = dir.resolve(".fabric-installer.jar");
        report(p, "正在下载 Fabric 安装器…", 0, -1);
        try {
            Downloader.download("https://maven.fabricmc.net/net/fabricmc/fabric-installer/" + installerVer
                    + "/fabric-installer-" + installerVer + ".jar", installer, -1, (s, d, t) -> report(p, s, d, t));
            report(p, "正在安装 Fabric（会自动下载原版服务端和依赖）…", 0, 0);
            ProcessBuilder pb = new ProcessBuilder(javaExe.toString(), "-Dfile.encoding=UTF-8", "-jar",
                    installer.toAbsolutePath().toString(), "server",
                    "-dir", dir.toAbsolutePath().toString(), "-mcversion", version);
            pb.directory(dir.toFile());
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            try (java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(proc.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (!t.isEmpty()) {
                        report(p, "正在安装 Fabric：" + (t.length() > 60 ? t.substring(0, 60) + "…" : t), 0, 0);
                    }
                }
            }
            int code = proc.waitFor();
            if (code != 0 || !Files.isRegularFile(dir.resolve("fabric-server-launch.jar"))) {
                throw new IOException("Fabric 安装失败（退出码 " + code + "）");
            }
        } finally {
            Files.deleteIfExists(installer);
        }
    }

    // ---------- Bukkit / Spigot (getbukkit) ----------

    private static JsonObject getBukkitRoot() throws IOException, InterruptedException {
        long now = System.currentTimeMillis();
        if (getBukkitCache == null || now - getBukkitAt > CACHE_MS) {
            getBukkitCache = Downloader.getJson(GETBUKKIT_API).getAsJsonObject();
            getBukkitAt = now;
        }
        return getBukkitCache;
    }

    private static List<String> getBukkitVersions(String name) throws IOException, InterruptedException {
        JsonArray arr = getBukkitRoot().getAsJsonArray(name);
        List<String> out = new ArrayList<>();
        if (arr != null) {
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("version")) {
                    out.add(o.get("version").getAsString());
                }
            }
        }
        return out;
    }

    private static void installGetBukkit(String name, String display, String version, Path target, Progress p) throws IOException, InterruptedException {
        JsonArray arr = getBukkitRoot().getAsJsonArray(name);
        JsonObject match = null;
        if (arr != null) {
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                if (version.equals(o.get("version").getAsString())) {
                    match = o;
                    break;
                }
            }
        }
        if (match == null || !match.has("downloadUrl")) {
            throw new IOException(display + " " + version + " 暂无可用构建");
        }
        String url = GETBUKKIT_DL + match.get("downloadUrl").getAsString();
        long size = match.has("size") ? match.get("size").getAsLong() : -1;
        String sha = match.has("sha256") ? match.get("sha256").getAsString() : null;
        report(p, "正在下载 " + display + " " + version + "…", 0, size);
        Downloader.download(url, target, size, p);
        if (sha != null && !Downloader.sha256(target).equalsIgnoreCase(sha)) {
            Files.deleteIfExists(target);
            throw new IOException("文件校验失败，请重试");
        }
    }

    // ---------- Leaves (GitHub Releases) ----------

    private static Map<String, LeavesBuild> leavesBuilds() throws IOException, InterruptedException {
        long now = System.currentTimeMillis();
        if (leavesCache != null && now - leavesAt <= CACHE_MS) {
            return leavesCache;
        }
        LinkedHashMap<String, LeavesBuild> map = new LinkedHashMap<>();
        for (int page = 1; page <= 2; page++) {
            JsonArray arr = Downloader.getJson(LEAVES_RELEASES + "&page=" + page).getAsJsonArray();
            if (arr.size() == 0) {
                break;
            }
            for (JsonElement el : arr) {
                JsonObject rel = el.getAsJsonObject();
                if (rel.has("draft") && rel.get("draft").getAsBoolean()) {
                    continue;
                }
                String tag = rel.get("tag_name").getAsString();
                Matcher m = LEAVES_TAG.matcher(tag);
                if (!m.find()) {
                    continue;
                }
                String mc = m.group(1);
                if (map.containsKey(mc)) {
                    continue;
                }
                for (JsonElement ae : rel.getAsJsonArray("assets")) {
                    JsonObject a = ae.getAsJsonObject();
                    String an = a.get("name").getAsString();
                    if (an.endsWith(".jar")) {
                        map.put(mc, new LeavesBuild(a.get("browser_download_url").getAsString(),
                                a.has("size") ? a.get("size").getAsLong() : -1));
                        break;
                    }
                }
            }
            if (arr.size() < 100) {
                break;
            }
        }
        leavesCache = map;
        leavesAt = now;
        return map;
    }

    private static void installLeaves(String version, Path target, Progress p) throws IOException, InterruptedException {
        LeavesBuild build = leavesBuilds().get(version);
        if (build == null) {
            leavesCache = null;
            build = leavesBuilds().get(version);
        }
        if (build == null) {
            throw new IOException("找不到 Leaves 版本 " + version);
        }
        report(p, "正在下载 Leaves " + version + "…", 0, build.size());
        IOException last = null;
        for (String url : new String[]{build.url(), GH_MIRROR + build.url()}) {
            try {
                Downloader.download(url, target, build.size(), p);
                return;
            } catch (IOException e) {
                last = e;
                report(p, null, 0, build.size());
            }
        }
        throw last != null ? last : new IOException("Leaves 下载失败");
    }

    private static void report(Progress p, String status, long done, long total) {
        if (p != null) {
            p.report(status, done, total);
        }
    }
}
