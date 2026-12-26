package mcs.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mcs.App;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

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
    private static final String FORGE_API = BMCL + "/forge";
    private static final String FORGE_MAVEN = "https://maven.minecraftforge.net/";
    private static final String FORGE_INSTALLER_MIRROR = BMCL + "/maven/";
    private static final Pattern LEAVES_TAG = Pattern.compile("^(\\d+(?:\\.\\d+)+)-");
    private static final long CACHE_MS = 10 * 60 * 1000L;

    /** 所有核心的版本列表内存缓存（10 分钟），避免每次打开向导都等一圈接口。 */
    private static final Map<CoreType, List<String>> VERSION_CACHE = new LinkedHashMap<>();
    private static final Map<CoreType, Long> VERSION_CACHE_AT = new LinkedHashMap<>();
    private static final Map<String, JsonArray> FORGE_BUILD_CACHE = new LinkedHashMap<>();
    private static final Map<String, Long> FORGE_BUILD_CACHE_AT = new LinkedHashMap<>();

    private static JsonObject getBukkitCache;
    private static long getBukkitAt;
    private static Map<String, LeavesBuild> leavesCache;
    private static long leavesAt;

    private record LeavesBuild(String url, long size) {
    }

    private CoreInstaller() {
    }

    public static synchronized List<String> fetchVersions(CoreType type) throws IOException, InterruptedException {
        long now = System.currentTimeMillis();
        List<String> cached = VERSION_CACHE.get(type);
        Long at = VERSION_CACHE_AT.get(type);
        if (cached != null && at != null && now - at <= CACHE_MS) {
            return new ArrayList<>(cached);
        }
        List<String> fresh = fetchVersionsUncached(type);
        VERSION_CACHE.put(type, new ArrayList<>(fresh));
        VERSION_CACHE_AT.put(type, now);
        return fresh;
    }

    private static List<String> fetchVersionsUncached(CoreType type) throws IOException, InterruptedException {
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
            case FORGE:
                return forgeVersions();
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
            case FORGE:
                installForge(version, null, dir, javaExe, p);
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
                String id = o.get("id").getAsString();
                // 1.0 ~ 1.2.4 官方从未发布服务端 jar，选了也装不上，直接从列表里去掉
                if (compareMc(id, "1.2.5") < 0) {
                    continue;
                }
                out.add(id);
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

    // ---------- Forge ----------

    private static int[] versionNumbers(String v) {
        List<Integer> nums = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+").matcher(v == null ? "" : v);
        while (m.find()) {
            try {
                nums.add(Integer.parseInt(m.group()));
            } catch (Exception ignored) {
                nums.add(0);
            }
        }
        int[] out = new int[nums.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = nums.get(i);
        }
        return out;
    }

    /** 比较两个 MC 版本号（按数字段逐级比较，26.4.1 > 1.21.11）。 */
    private static int compareMc(String a, String b) {
        int[] x = versionNumbers(a);
        int[] y = versionNumbers(b);
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int p = i < x.length ? x[i] : 0;
            int q = i < y.length ? y[i] : 0;
            if (p != q) {
                return Integer.compare(p, q);
            }
        }
        return 0;
    }

    /**
     * Forge 支持的 MC 版本（来自 BMCLAPI）。
     * 只保留 1.12.2 及以上：更早的版本用的是 Forge 1.x 安装器，安装流程完全不同且缺少可靠下载源。
     */
    private static List<String> forgeVersions() throws IOException, InterruptedException {
        JsonArray arr = Downloader.getJson(FORGE_API + "/minecraft").getAsJsonArray();
        List<String> out = new ArrayList<>();
        for (JsonElement el : arr) {
            String v = el.getAsString();
            if (v.contains("_pre") || compareMc(v, "1.12.2") < 0) {
                continue;
            }
            out.add(v);
        }
        out.sort((a, b) -> compareMc(b, a));
        return out;
    }

    private static JsonArray forgeBuilds(String mc) throws IOException, InterruptedException {
        synchronized (FORGE_BUILD_CACHE) {
            long now = System.currentTimeMillis();
            JsonArray cached = FORGE_BUILD_CACHE.get(mc);
            Long at = FORGE_BUILD_CACHE_AT.get(mc);
            if (cached != null && at != null && now - at <= CACHE_MS) {
                return cached;
            }
        }
        JsonArray arr = Downloader.getJson(FORGE_API + "/minecraft/" + URLEncoder.encode(mc, StandardCharsets.UTF_8)).getAsJsonArray();
        synchronized (FORGE_BUILD_CACHE) {
            FORGE_BUILD_CACHE.put(mc, arr);
            FORGE_BUILD_CACHE_AT.put(mc, System.currentTimeMillis());
        }
        return arr;
    }

    /** 某个 MC 版本最新（build 号最大）的 Forge 版本。 */
    private static String latestForgeVersion(String mc) throws IOException, InterruptedException {
        JsonArray arr = forgeBuilds(mc);
        String best = null;
        int bestBuild = -1;
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            if (!o.has("version") || o.get("version").isJsonNull()) {
                continue;
            }
            int build = o.has("build") ? o.get("build").getAsInt() : 0;
            if (build > bestBuild) {
                bestBuild = build;
                best = o.get("version").getAsString();
            }
        }
        if (best == null) {
            throw new IOException("Forge 没有适配 Minecraft " + mc + " 的版本");
        }
        return best;
    }

    /** 找到 Forge 1.17+ 生成的 win_args.txt（位于 libraries/net/minecraftforge/forge/<ver>/ 下）。 */
    public static Path forgeArgsFile(Path dir) {
        Path base = dir.resolve("libraries").resolve("net").resolve("minecraftforge").resolve("forge");
        if (!Files.isDirectory(base)) {
            return null;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(base)) {
            for (Path d : ds) {
                Path wa = d.resolve("win_args.txt");
                if (Files.isRegularFile(wa)) {
                    return wa;
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    /** 找到 Forge 1.13 ~ 1.16.5 安装在根目录的 forge-<mc>-<ver>.jar 启动器。 */
    public static Path forgeLauncherJar(Path dir) {
        if (!Files.isDirectory(dir)) {
            return null;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "forge-*.jar")) {
            for (Path p : ds) {
                String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                if (n.contains("installer") || n.contains("sources") || n.contains("javadoc")) {
                    continue;
                }
                return p;
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    public static boolean hasForgeLaunch(Path dir) {
        return forgeArgsFile(dir) != null || forgeLauncherJar(dir) != null;
    }

    private static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) {
            return "";
        }
        try {
            return o.get(key).getAsString();
        } catch (Exception ignored) {
            return "";
        }
    }

    /** maven 坐标 -> 仓库相对路径，例如 net.minecraftforge:forge:1.20.1-47.4.32 -> net/minecraftforge/forge/1.20.1-47.4.32/forge-1.20.1-47.4.32.jar */
    private static String mavenPath(String coord) {
        if (coord == null || coord.isEmpty()) {
            return null;
        }
        String ext = "jar";
        int at = coord.indexOf('@');
        if (at > 0) {
            ext = coord.substring(at + 1);
            coord = coord.substring(0, at);
        }
        String[] p = coord.split(":");
        if (p.length < 3) {
            return null;
        }
        String group = p[0].replace('.', '/');
        String artifact = p[1];
        String version = p[2];
        String classifier = p.length > 3 ? p[3] : "";
        return group + "/" + artifact + "/" + version + "/" + artifact + "-" + version
                + (classifier.isEmpty() ? "" : "-" + classifier) + "." + ext;
    }

    /** 把官方 maven 地址改写为 BMCLAPI 的 /maven/ 镜像地址；不是已知 maven 源则返回 null。 */
    private static String mirrorMavenUrl(String url) {
        String[] prefixes = {
                "https://libraries.minecraft.net/",
                "https://maven.minecraftforge.net/",
                "https://files.minecraftforge.net/maven/",
                "http://files.minecraftforge.net/maven/"
        };
        for (String p : prefixes) {
            if (url.startsWith(p)) {
                return BMCL + "/maven/" + url.substring(p.length());
            }
        }
        return null;
    }

    private static void collectForgeLibraries(LinkedHashMap<String, String[]> out, JsonArray libs) {
        if (libs == null) {
            return;
        }
        for (JsonElement el : libs) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject l = el.getAsJsonObject();
            String name = str(l, "name");
            String rel = null;
            String url = null;
            String sha = "";
            if (l.has("downloads") && l.get("downloads").isJsonObject()) {
                JsonObject downloads = l.getAsJsonObject("downloads");
                JsonObject art = downloads.has("artifact") && downloads.get("artifact").isJsonObject()
                        ? downloads.getAsJsonObject("artifact") : null;
                if (art != null) {
                    rel = str(art, "path");
                    url = str(art, "url");
                    sha = str(art, "sha1");
                }
            }
            if (rel == null || rel.isEmpty()) {
                String base = l.has("url") && !l.get("url").isJsonNull() ? l.get("url").getAsString() : FORGE_MAVEN;
                if (base.isEmpty()) {
                    base = FORGE_MAVEN;
                }
                String pth = mavenPath(name);
                if (pth != null) {
                    rel = pth;
                    if (url == null || url.isEmpty()) {
                        url = base.endsWith("/") ? base + pth : base + "/" + pth;
                    }
                }
            }
            if (rel == null || rel.isEmpty() || rel.contains("..") || url == null || url.isEmpty() || !url.startsWith("http")) {
                // url 为空表示这个库由安装器自带（maven/ 内嵌或处理器产物），不需要预下载
                continue;
            }
            String[] prev = out.get(rel);
            if (prev == null) {
                out.put(rel, new String[]{url, sha == null ? "" : sha});
            }
        }
    }

    private static void downloadForgeLibrary(Path dir, String rel, String url, String sha) throws IOException, InterruptedException {
        Path dest = dir.resolve("libraries").resolve(rel);
        List<String> cands = new ArrayList<>();
        String mirrored = mirrorMavenUrl(url);
        if (mirrored != null) {
            cands.add(mirrored);
            cands.add(BMCL + "/maven/" + rel);
        }
        cands.add(url);
        IOException last = null;
        for (String u : cands) {
            try {
                Downloader.download(u, dest, -1, null);
                if (!sha.isEmpty() && !Downloader.sha1(dest).equalsIgnoreCase(sha)) {
                    Files.deleteIfExists(dest);
                    last = new IOException("依赖库校验失败：" + rel);
                    continue;
                }
                return;
            } catch (IOException e) {
                last = e;
                try {
                    Files.deleteIfExists(dest);
                } catch (IOException ignored) {
                }
            }
        }
        throw last != null ? last : new IOException("依赖库下载失败：" + rel);
    }

    /**
     * Forge 官方安装器只会把 maven.minecraftforge.net 换成 --mirror，libraries.minecraft.net 仍然直连
     * （国内经常连不上）。所以这里先把安装器用到的所有依赖库按 BMCLAPI 镜像预下载到 libraries/，
     * 安装器发现文件已存在且校验通过就会直接跳过。
     */
    private static void preseedForgeLibraries(Path dir, JsonObject profile, JsonObject versionJson, Progress p) throws IOException, InterruptedException {
        LinkedHashMap<String, String[]> tasks = new LinkedHashMap<>();
        if (profile != null && profile.has("libraries") && profile.get("libraries").isJsonArray()) {
            collectForgeLibraries(tasks, profile.getAsJsonArray("libraries"));
        }
        if (versionJson != null && versionJson.has("libraries") && versionJson.get("libraries").isJsonArray()) {
            collectForgeLibraries(tasks, versionJson.getAsJsonArray("libraries"));
        }
        List<String[]> todo = new ArrayList<>();
        for (Map.Entry<String, String[]> e : tasks.entrySet()) {
            Path dest = dir.resolve("libraries").resolve(e.getKey()).normalize();
            String sha = e.getValue()[1];
            try {
                if (Files.isRegularFile(dest)
                        && (sha.isEmpty() || sha.equalsIgnoreCase(Downloader.sha1(dest)))) {
                    continue;
                }
            } catch (IOException ignored) {
            }
            todo.add(new String[]{e.getKey(), e.getValue()[0], sha});
        }
        if (todo.isEmpty()) {
            return;
        }
        int total = todo.size();
        AtomicInteger done = new AtomicInteger();
        int threads = Math.min(6, Math.max(1, total));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CompletionService<Void> cs = new ExecutorCompletionService<>(pool);
        for (String[] t : todo) {
            cs.submit(() -> {
                downloadForgeLibrary(dir, t[0], t[1], t[2]);
                int d = done.incrementAndGet();
                report(p, "正在预置 Forge 依赖库（" + d + "/" + total + "）…", d, total);
                return null;
            });
        }
        try {
            for (int i = 0; i < total; i++) {
                cs.take().get();
            }
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof IOException) {
                throw (IOException) c;
            }
            if (c instanceof InterruptedException) {
                throw (InterruptedException) c;
            }
            throw new IOException("依赖库下载失败：" + (c == null ? e.getMessage() : c.getMessage()), c);
        } catch (InterruptedException e) {
            throw e;
        } finally {
            pool.shutdownNow();
        }
    }

    private static int javaForClassMajor(int classMajor) {
        if (classMajor <= 52) {
            return 8;
        }
        return classMajor - 44;
    }

    /** 把 install_profile.json 里形如 [group:artifact:version:classifier@ext] 的库坐标解析成 libraries/ 下的绝对路径。 */
    private static Path resolveForgeCoord(Path dir, String coord, String mcVersion) {
        if (coord == null) {
            return null;
        }
        String c = coord.trim();
        if (c.startsWith("[") && c.endsWith("]")) {
            c = c.substring(1, c.length() - 1);
        }
        c = c.replace("${MINECRAFT_VERSION}", mcVersion);
        String rel = mavenPath(c);
        if (rel == null || rel.isEmpty() || rel.contains("..")) {
            return null;
        }
        return dir.resolve("libraries").resolve(rel).normalize();
    }

    /**
     * 新版 Forge 安装器（1.21.1 起）的 DOWNLOAD_MOJMAPS 处理器会写死直连 launchermeta.mojang.com 拉取
     * version_manifest.json，国内网络经常超时导致整个安装失败。这里提前按安装器数据里声明的 SHA1 生成好
     * mappings 文件（官方 server.txt 走 BMCLAPI 对象镜像下载，再用安装器自带的 srgutils 转成 TSRG），
     * 安装器校验到产物已存在且 SHA1 一致时会自动跳过该处理器。
     */
    private static void preseedForgeOutputs(Path dir, JsonObject profile, String mcVersion, Progress p) {
        try {
            if (profile == null || !profile.has("processors") || !profile.get("processors").isJsonArray()) {
                return;
            }
            JsonObject data = profile.has("data") && profile.get("data").isJsonObject()
                    ? profile.getAsJsonObject("data") : null;
            if (data == null) {
                return;
            }
            for (JsonElement el : profile.getAsJsonArray("processors")) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject proc = el.getAsJsonObject();
                if (!proc.has("args") || !proc.get("args").isJsonArray()) {
                    continue;
                }
                JsonArray args = proc.getAsJsonArray("args");
                String side = "server";
                String mc = mcVersion;
                boolean isMojmaps = false;
                for (int i = 0; i + 1 < args.size(); i++) {
                    if (!args.get(i).isJsonPrimitive() || !args.get(i + 1).isJsonPrimitive()) {
                        continue;
                    }
                    String a = args.get(i).getAsString();
                    String v = args.get(i + 1).getAsString();
                    if ("--task".equals(a) && "DOWNLOAD_MOJMAPS".equals(v)) {
                        isMojmaps = true;
                    } else if ("--side".equals(a)) {
                        side = v;
                    } else if ("--version".equals(a)) {
                        mc = v;
                    }
                }
                if (!isMojmaps) {
                    continue;
                }
                // install_profile.json 里 side 是 {SIDE} 占位符（由安装器按 client/server 展开），我们装的是服务端
                if (side.startsWith("{")) {
                    side = "server";
                }
                if (mc.startsWith("{")) {
                    mc = mcVersion;
                }
                String sha = "";
                if (data.has("MOJMAPS_SHA") && data.get("MOJMAPS_SHA").isJsonObject()) {
                    sha = str(data.getAsJsonObject("MOJMAPS_SHA"), side).replace("'", "").trim();
                }
                String outToken = "";
                if (data.has("MOJMAPS") && data.get("MOJMAPS").isJsonObject()) {
                    outToken = str(data.getAsJsonObject("MOJMAPS"), side);
                }
                Path dest = resolveForgeCoord(dir, outToken, mc);
                if (dest == null) {
                    return;
                }
                try {
                    if (Files.isRegularFile(dest) && (sha.isEmpty() || sha.equalsIgnoreCase(Downloader.sha1(dest)))) {
                        return;
                    }
                } catch (IOException ignored) {
                }
                report(p, "正在准备 Minecraft " + mc + " 官方映射文件…", 0, -1);
                generateMojmaps(dir, mc, side, sha, dest);
                return;
            }
        } catch (Exception ignored) {
            // 预生成失败就让安装器自己处理，不在这里中断安装
        }
    }

    /** 生成与 Forge 安装器 DOWNLOAD_MOJMAPS 产物完全一致（SHA1 相同）的 TSRG 映射文件。 */

    /** 生成与 Forge 安装器 DOWNLOAD_MOJMAPS 产物完全一致（SHA1 相同）的 TSRG 映射文件。 */
    private static void generateMojmaps(Path dir, String mc, String side, String expectedSha, Path dest) {
        Path raw = null;
        Path tmp = null;
        try {
            JsonObject vj = Downloader.getJson(BMCL + "/version/" + URLEncoder.encode(mc, StandardCharsets.UTF_8) + "/json").getAsJsonObject();
            if (vj == null || !vj.has("downloads") || !vj.get("downloads").isJsonObject()) {
                return;
            }
            JsonObject dl = vj.getAsJsonObject("downloads");
            String key = side + "_mappings";
            if (!dl.has(key) || !dl.get(key).isJsonObject()) {
                return;
            }
            JsonObject entry = dl.getAsJsonObject(key);
            String url = str(entry, "url");
            String rawSha = str(entry, "sha1");
            if (url == null || url.isEmpty()) {
                return;
            }
            List<String> cands = new ArrayList<>();
            String mirrored = mirrorObjectUrl(url);
            if (mirrored != null) {
                cands.add(mirrored);
            }
            cands.add(url);
            raw = dir.resolve(".mojmaps-raw-" + side + ".txt");
            boolean okRaw = false;
            for (String u : cands) {
                try {
                    Downloader.download(u, raw, -1, null);
                    if (!rawSha.isEmpty() && !rawSha.equalsIgnoreCase(Downloader.sha1(raw))) {
                        Files.deleteIfExists(raw);
                        continue;
                    }
                    okRaw = true;
                    break;
                } catch (IOException e) {
                    try {
                        Files.deleteIfExists(raw);
                    } catch (IOException ignored) {
                    }
                }
            }
            if (!okRaw) {
                return;
            }
            Path srg = findSrgutilsJar(dir);
            if (srg == null) {
                return;
            }
            tmp = dir.resolve(".mojmaps-out-" + side + ".tsrg");
            convertToTsrg(srg, raw, tmp);
            String got = Downloader.sha1(tmp);
            if (expectedSha != null && !expectedSha.isEmpty() && !expectedSha.equalsIgnoreCase(got)) {
                // 和安装器期望的产物不一致，放弃预置，让安装器自行处理
                return;
            }
            if (dest.getParent() != null) {
                Files.createDirectories(dest.getParent());
            }
            Files.move(tmp, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            tmp = null;
        } catch (Exception ignored) {
            // 失败时由安装器自行下载
        } finally {
            for (Path f : new Path[]{raw, tmp}) {
                if (f != null) {
                    try {
                        Files.deleteIfExists(f);
                    } catch (IOException ignored) {
                    }
                }
            }
        }
    }

    /** 把 Mojang 的对象存储地址改写到 BMCLAPI 的 /v1/objects/ 镜像；不认识的地址返回 null。 */
    private static String mirrorObjectUrl(String url) {
        String[] prefixes = {
                "https://piston-data.mojang.com/",
                "https://launcher.mojang.com/",
                "https://piston-meta.mojang.com/",
                "https://launchermeta.mojang.com/"
        };
        for (String p : prefixes) {
            if (url.startsWith(p)) {
                return BMCL + "/" + url.substring(p.length());
            }
        }
        return null;
    }

    /** 在已预置的 Forge 依赖库里找 srgutils（安装器自己用的映射转换库）。 */
    private static Path findSrgutilsJar(Path dir) {
        Path base = dir.resolve("libraries").resolve("net").resolve("minecraftforge").resolve("srgutils");
        if (!Files.isDirectory(base)) {
            return null;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(base)) {
            for (Path ver : ds) {
                if (!Files.isDirectory(ver)) {
                    continue;
                }
                try (DirectoryStream<Path> js = Files.newDirectoryStream(ver, "srgutils-*.jar")) {
                    for (Path j : js) {
                        if (!j.getFileName().toString().contains("-sources")) {
                            return j;
                        }
                    }
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    /** 通过反射调用 srgutils：IMappingFile.load(in).write(out, Format.TSRG, false)。 */
    private static void convertToTsrg(Path srgutilsJar, Path raw, Path out) throws Exception {
        URLClassLoader cl = new URLClassLoader(new URL[]{srgutilsJar.toUri().toURL()}, CoreInstaller.class.getClassLoader());
        try {
            Class<?> imf = Class.forName("net.minecraftforge.srgutils.IMappingFile", true, cl);
            Class<?> fmt = Class.forName("net.minecraftforge.srgutils.IMappingFile$Format", true, cl);
            Object tsrg = null;
            for (Object c : fmt.getEnumConstants()) {
                if ("TSRG".equals(String.valueOf(c))) {
                    tsrg = c;
                    break;
                }
            }
            if (tsrg == null) {
                throw new IllegalStateException("TSRG format not found");
            }
            Method load = imf.getMethod("load", InputStream.class);
            Method write = imf.getMethod("write", Path.class, fmt, boolean.class);
            try (InputStream in = Files.newInputStream(raw)) {
                Object mappings = load.invoke(null, in);
                write.invoke(mappings, out, tsrg, Boolean.FALSE);
            }
        } finally {
            try {
                cl.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static String clip(String s) {
        String t = s == null ? "" : s.trim();
        return t.length() > 64 ? t.substring(0, 64) + "…" : t;
    }

    /**
     * 安装 Forge 服务端。
     *
     * @param mcVersion    Minecraft 版本
     * @param forgeVersion 指定 Forge 版本（null 表示自动选该 MC 版本最新的 Forge）
     */
    public static void installForge(String mcVersion, String forgeVersion, Path dir, Path javaExe, Progress p) throws IOException, InterruptedException {
        Files.createDirectories(dir);
        report(p, "正在获取 Forge 版本信息…", 0, 0);
        String forge = (forgeVersion == null || forgeVersion.isBlank()) ? latestForgeVersion(mcVersion) : forgeVersion.trim();
        String full = mcVersion + "-" + forge;
        Path installer = dir.resolve(".forge-installer.jar");

        report(p, "正在下载 Forge " + full + " 安装器…", 0, -1);
        String primary = FORGE_API + "/download?mcversion=" + URLEncoder.encode(mcVersion, StandardCharsets.UTF_8)
                + "&version=" + URLEncoder.encode(forge, StandardCharsets.UTF_8) + "&category=installer&format=jar";
        String official = FORGE_MAVEN + "net/minecraftforge/forge/" + full + "/forge-" + full + "-installer.jar";
        IOException last = null;
        boolean downloaded = false;
        for (String u : new String[]{primary, official}) {
            try {
                Downloader.download(u, installer, -1, (s, d, t) -> report(p, null, d, t));
                downloaded = true;
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (!downloaded) {
            throw last != null ? last : new IOException("Forge 安装器下载失败");
        }

        try {
            JsonObject profile;
            JsonObject versionJson = null;
            int classMajor = 52;
            try (ZipFile zf = new ZipFile(installer.toFile())) {
                ZipEntry pe = zf.getEntry("install_profile.json");
                if (pe == null) {
                    throw new IOException("Forge 安装器不完整（缺少 install_profile.json）");
                }
                try (InputStream in = zf.getInputStream(pe)) {
                    profile = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                }
                ZipEntry ve = zf.getEntry("version.json");
                if (ve != null) {
                    try (InputStream in = zf.getInputStream(ve)) {
                        versionJson = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                    }
                }
                java.util.Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.getName().endsWith("SimpleInstaller.class")) {
                        try (InputStream in = zf.getInputStream(e)) {
                            byte[] head = in.readNBytes(8);
                            if (head.length >= 8) {
                                classMajor = ((head[6] & 0xff) << 8) | (head[7] & 0xff);
                            }
                        }
                        break;
                    }
                }
            }

            // 1) 先准备好原版服务端 jar，Forge 安装器会直接复用它，不再去连 launchermeta.mojang.com
            String sjp = str(profile, "serverJarPath");
            if (sjp.isEmpty()) {
                sjp = "{ROOT}/minecraft_server.{MINECRAFT_VERSION}.jar";
            }
            String resolved = sjp.replace("{LIBRARY_DIR}", dir.resolve("libraries").toString())
                    .replace("{MINECRAFT_VERSION}", mcVersion)
                    .replace("{ROOT}", dir.toString());
            Path vanillaJar = Paths.get(resolved);
            if (!vanillaJar.isAbsolute()) {
                vanillaJar = dir.resolve(resolved);
            }
            vanillaJar = vanillaJar.normalize();
            boolean needVanilla = true;
            try {
                needVanilla = !Files.isRegularFile(vanillaJar) || Files.size(vanillaJar) < 1_000_000;
            } catch (IOException ignored) {
            }
            if (needVanilla) {
                if (vanillaJar.getParent() != null) {
                    Files.createDirectories(vanillaJar.getParent());
                }
                installVanilla(mcVersion, vanillaJar, p);
            }

            // 2) 预置安装器需要的依赖库（走 BMCLAPI maven 镜像）
            preseedForgeLibraries(dir, profile, versionJson, p);

            // 2.5) 预生成官方映射文件（新安装器的 DOWNLOAD_MOJMAPS 写死直连 Mojang，国内常超时）
            preseedForgeOutputs(dir, profile, mcVersion, p);

            // 3) 挑选能运行安装器的 Java（安装器 class 版本决定最低 Java）
            int needJava = javaForClassMajor(classMajor);
            Path runJava = null;
            JavaInfo cur = javaExe == null ? null : JavaFinder.probe(javaExe);
            if (cur != null && cur.major() >= needJava) {
                runJava = cur.path();
            } else {
                JavaInfo pick = JavaFinder.pickFor(JavaFinder.detect(), needJava);
                if (pick != null && pick.major() >= needJava) {
                    runJava = pick.path();
                }
            }
            if (runJava == null) {
                throw new IOException("运行 Forge 安装器需要 Java " + needJava + " 或更高版本，请先在设置里下载 Java " + needJava);
            }

            // 4) 运行官方安装器（--mirror 让它自己的下载也走国内镜像）
            List<String> cmd = new ArrayList<>();
            cmd.add(runJava.toString());
            cmd.add("-Djava.net.preferIPv4Stack=true");
            cmd.add("-Dfile.encoding=UTF-8");
            cmd.add("-jar");
            cmd.add(installer.toAbsolutePath().toString());
            cmd.add("--installServer");
            cmd.add(dir.toAbsolutePath().toString());
            cmd.add("--mirror");
            cmd.add(FORGE_INSTALLER_MIRROR);
            report(p, "正在安装 Forge " + full + "（官方安装器运行中，通常需要 30–120 秒）…", 0, 0);
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.directory(dir.toFile());
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            String lastLine = "";
            try (BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    if (!t.isEmpty()) {
                        lastLine = t;
                        report(p, "正在安装 Forge：" + clip(t), 0, 0);
                    }
                }
            }
            int code = proc.waitFor();
            if (code != 0) {
                throw new IOException("Forge 安装失败（退出码 " + code + "）：" + clip(lastLine));
            }
            if (!hasForgeLaunch(dir)) {
                throw new IOException("Forge 安装未完成：没有找到启动文件（win_args.txt 或 forge-*.jar）");
            }
        } finally {
            try {
                Files.deleteIfExists(installer);
            } catch (IOException ignored) {
            }
        }
    }

    private static void report(Progress p, String status, long done, long total) {
        if (p != null) {
            p.report(status, done, total);
        }
    }
}

