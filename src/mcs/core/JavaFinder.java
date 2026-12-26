package mcs.core;

import mcs.App;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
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
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class JavaFinder {
    private static final Pattern VERSION_PATTERN = Pattern.compile("version \"([^\"]+)\"");

    private JavaFinder() {
    }

    public static List<JavaInfo> detect() {
        LinkedHashMap<String, Path> candidates = new LinkedHashMap<>();
        addHome(candidates, System.getenv("JAVA_HOME"));
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(Pattern.quote(File.pathSeparator))) {
                addInDir(candidates, dir);
            }
        }
        // 应用自己下载的 Java
        Path managed = App.javaDir();
        if (Files.isDirectory(managed)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(managed, "jdk-*")) {
                for (Path d : ds) {
                    addHome(candidates, d.toString());
                }
            } catch (IOException ignored) {
            }
        }
        String pf = System.getenv("ProgramFiles");
        if (pf != null) {
            scan(candidates, Paths.get(pf, "Eclipse Adoptium"), "*");
            scan(candidates, Paths.get(pf, "Java"), "*");
            scan(candidates, Paths.get(pf, "Microsoft"), "jdk*");
            scan(candidates, Paths.get(pf, "Zulu"), "*");
            scan(candidates, Paths.get(pf, "BellSoft"), "*");
            scan(candidates, Paths.get(pf, "Amazon Corretto"), "*");
            scan(candidates, Paths.get(pf, "Semeru"), "*");
            scan(candidates, Paths.get(pf, "AdoptOpenJDK"), "*");
        }
        String pf86 = System.getenv("ProgramFiles(x86)");
        if (pf86 != null) {
            scan(candidates, Paths.get(pf86, "Java"), "*");
        }
        String local = System.getenv("LOCALAPPDATA");
        if (local != null) {
            scan(candidates, Paths.get(local, "Programs", "Eclipse Adoptium"), "*");
        }
        scan(candidates, Paths.get(System.getProperty("user.home"), ".jdks"), "*");

        List<JavaInfo> found = new ArrayList<>();
        for (Path p : candidates.values()) {
            JavaInfo info = probe(p);
            if (info != null) {
                found.add(info);
            }
        }
        found.sort((a, b) -> {
            if (a.major() != b.major()) {
                return Integer.compare(b.major(), a.major());
            }
            int c = compareVersionsDesc(a.version(), b.version());
            if (c != 0) {
                return c;
            }
            return a.path().toString().compareToIgnoreCase(b.path().toString());
        });
        return found;
    }

    public static boolean samePath(java.nio.file.Path a, String b) {
        if (a == null || b == null || b.isBlank()) {
            return false;
        }
        try {
            return a.toAbsolutePath().normalize().toString()
                    .equalsIgnoreCase(Paths.get(b).toAbsolutePath().normalize().toString());
        } catch (Exception e) {
            return false;
        }
    }

    public static JavaInfo probe(Path javaExe) {
        if (javaExe == null || !Files.isRegularFile(javaExe)) {
            return null;
        }
        Path abs = javaExe.toAbsolutePath().normalize();
        // 快路径：直接读 JDK 目录里的 release 文件（java.exe 在 bin 下，往上是安装目录）。
        // 这样冷启动时不用为每个 JDK 都拉起一个 java -version 子进程，检测从秒级降到毫秒级。
        JavaInfo fast = probeFromRelease(abs);
        if (fast != null) {
            return fast;
        }
        try {
            Process proc = new ProcessBuilder(abs.toString(), "-version")
                    .redirectErrorStream(true)
                    .start();
            String out;
            try (InputStream in = proc.getInputStream()) {
                out = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            if (!proc.waitFor(6, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                return null;
            }
            Matcher m = VERSION_PATTERN.matcher(out);
            if (!m.find()) {
                return null;
            }
            String version = m.group(1);
            int major = parseMajor(version);
            if (major <= 0) {
                return null;
            }
            return new JavaInfo(abs, major, version, vendorOf(out));
        } catch (Exception e) {
            return null;
        }
    }

    private static JavaInfo probeFromRelease(Path abs) {
        try {
            Path bin = abs.getParent();
            Path home = bin == null ? null : bin.getParent();
            if (home == null) {
                return null;
            }
            Path release = home.resolve("release");
            if (!Files.isRegularFile(release)) {
                return null;
            }
            String version = null;
            String impl = "";
            for (String line : Files.readAllLines(release, StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.startsWith("JAVA_VERSION=")) {
                    version = unquote(t.substring("JAVA_VERSION=".length()));
                } else if (t.startsWith("IMPLEMENTOR=")) {
                    impl = unquote(t.substring("IMPLEMENTOR=".length()));
                }
            }
            if (version == null || version.isBlank()) {
                return null;
            }
            int major = parseMajor(version);
            if (major <= 0) {
                return null;
            }
            return new JavaInfo(abs, major, version, vendorOf(impl));
        } catch (Exception e) {
            return null;
        }
    }

    private static String unquote(String s) {
        String t = s.trim();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }

    /**
     * 从已检测到的 Java 里挑选最适合某个版本要求的一个：优先「正好等于要求的主版本」，
     * 其次「比要求高但最接近」的版本，都没有才退回最高的旧版本。
     * 例如 1.12.2 需要 Java 8：装了 Java 8 就选 8，而不是 17（旧版 Forge 在 17 上跑不起来）。
     */
    public static JavaInfo pickFor(List<JavaInfo> list, int req) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        JavaInfo exact = null;
        JavaInfo higher = null;
        JavaInfo highest = null;
        for (JavaInfo j : list) {
            if (j.major() == req) {
                if (exact == null || compareVersionsDesc(j.version(), exact.version()) < 0) {
                    exact = j;
                }
            } else if (j.major() > req) {
                if (higher == null || j.major() < higher.major()) {
                    higher = j;
                }
            }
            if (highest == null || j.major() > highest.major()) {
                highest = j;
            }
        }
        if (exact != null) {
            return exact;
        }
        return higher != null ? higher : highest;
    }

    private static final String TUNA_LISTING = "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/%d/jdk/x64/windows/";
    // 兼容 Java 8 的命名：OpenJDK8U-jdk_x64_windows_hotspot_8u514b01.zip
    private static final Pattern ZIP_NAME = Pattern.compile("href=\"(OpenJDK\\d+U?-jdk_x64_windows_hotspot_[0-9][0-9A-Za-z._]*?\\.zip)\"");

    /**
     * 通过镜像下载并解压 JDK 到应用数据目录。优先清华镜像，失败依次回退微软（仅 17+）与 Adoptium 官方源。
     */
    public static JavaInfo download(int feature, Progress p) throws IOException, InterruptedException {
        Path base = App.javaDir();
        Files.createDirectories(base);
        Path zip = base.resolve("jdk-" + feature + ".zip");
        report(p, "正在下载 Java " + feature + "（约 " + (feature <= 8 ? 100 : 200) + " MB）…", 0, -1);

        IOException lastError = null;
        boolean ok = false;
        for (String url : jdkUrls(feature)) {
            try {
                Downloader.download(url, zip, -1, (status, done, total) -> report(p, status, done, total));
                ok = true;
                break;
            } catch (IOException e) {
                lastError = e;
                Files.deleteIfExists(zip);
            }
        }
        if (!ok) {
            throw lastError != null ? lastError : new IOException("没有可用的 Java 下载源");
        }

        report(p, "正在解压 Java " + feature + "…", 0, 0);
        Path target = base.resolve("jdk-" + feature);
        Path tmpDir = Files.createTempDirectory(base, "extract-");
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(Files.newInputStream(zip)))) {
            ZipEntry e;
            byte[] buf = new byte[128 * 1024];
            long count = 0;
            while ((e = zis.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                int slash = name.indexOf('/');
                if (slash < 0) {
                    continue;
                }
                String rel = name.substring(slash + 1);
                if (rel.isEmpty()) {
                    continue;
                }
                Path out = tmpDir.resolve(rel).normalize();
                if (!out.startsWith(tmpDir)) {
                    continue;
                }
                if (e.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(out))) {
                        int n;
                        while ((n = zis.read(buf)) > 0) {
                            os.write(buf, 0, n);
                        }
                    }
                }
                if (p != null && (++count % 40 == 0)) {
                    p.report(null, 0, 0);
                }
            }
        } catch (IOException e) {
            deleteTree(tmpDir);
            Files.deleteIfExists(zip);
            throw e;
        }
        Files.deleteIfExists(zip);
        deleteTree(target);
        try {
            Files.move(tmpDir, target);
        } catch (IOException e) {
            deleteTree(tmpDir);
            throw new IOException("无法写入 Java 目录（可能正被运行中的服务器占用）：" + e.getMessage(), e);
        }
        JavaInfo info = probe(target.resolve("bin").resolve("java.exe"));
        if (info == null) {
            throw new IOException("Java 解压后无法运行");
        }
        report(p, "Java " + feature + " 已就绪", 1, 1);
        return info;
    }

    private static List<String> jdkUrls(int feature) {
        List<String> urls = new ArrayList<>();
        if (App.settings().preferTunaJava) {
        try {
            String html = Downloader.getString(String.format(TUNA_LISTING, feature));
            Matcher m = ZIP_NAME.matcher(html);
            String best = null;
            while (m.find()) {
                String name = m.group(1);
                if (best == null || compareJdkZipNames(name, best) > 0) {
                    best = name;
                }
            }
            if (best != null) {
                urls.add(String.format(TUNA_LISTING, feature) + best);
            }
        } catch (Exception ignored) {
        }
        }
        // 微软 OpenJDK 只有 17 及以上，Java 8 请求它会 404，纯属浪费时间
        if (feature >= 17) {
            urls.add("https://aka.ms/download-jdk/microsoft-jdk-" + feature + "-windows-x64.zip");
        }
        urls.add("https://api.adoptium.net/v3/binary/latest/" + feature
                + "/ga/windows/x64/jdk/hotspot/normal/eclipse");
        return urls;
    }

    private static int compareJdkZipNames(String a, String b) {
        // 统一抽出数字段比较："8u514b01" -> [8,514,1]，"17.0.21.1_2" -> [17,0,21,1,2]
        int[] pa = numbersOf(a.replaceAll(".*hotspot_", "").replace(".zip", ""));
        int[] pb = numbersOf(b.replaceAll(".*hotspot_", "").replace(".zip", ""));
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? pa[i] : 0;
            int y = i < pb.length ? pb[i] : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    private static int[] numbersOf(String s) {
        List<Integer> nums = new ArrayList<>();
        Matcher m = Pattern.compile("\\d+").matcher(s);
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

    private static void report(Progress p, String status, long done, long total) {
        if (p != null) {
            p.report(status, done, total);
        }
    }

    private static void addHome(LinkedHashMap<String, Path> out, String home) {
        if (home == null || home.isBlank()) {
            return;
        }
        addExe(out, Paths.get(home, "bin", "java.exe"));
    }

    private static void addInDir(LinkedHashMap<String, Path> out, String dir) {
        if (dir == null || dir.isBlank()) {
            return;
        }
        addExe(out, Paths.get(dir.trim(), "java.exe"));
    }

    private static void addExe(LinkedHashMap<String, Path> out, Path exe) {
        if (!Files.isRegularFile(exe)) {
            return;
        }
        String key;
        try {
            key = exe.toRealPath().toString().toLowerCase(Locale.ROOT);
        } catch (IOException e) {
            key = exe.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
        }
        out.putIfAbsent(key, exe);
    }

    private static void scan(LinkedHashMap<String, Path> out, Path base, String pattern) {
        if (!Files.isDirectory(base)) {
            return;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(base, pattern)) {
            for (Path dir : ds) {
                addExe(out, dir.resolve("bin").resolve("java.exe"));
            }
        } catch (IOException ignored) {
        }
    }

    private static int parseMajor(String version) {
        try {
            if (version.startsWith("1.")) {
                String[] p = version.split("\\.");
                return Integer.parseInt(p[1]);
            }
            String[] p = version.split("[.\\-+_]");
            return Integer.parseInt(p[0]);
        } catch (Exception e) {
            return -1;
        }
    }

    private static int compareVersionsDesc(String a, String b) {
        String[] pa = a.split("[.\\-+_]");
        String[] pb = b.split("[.\\-+_]");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) {
                return Integer.compare(vb, va);
            }
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private static String vendorOf(String out) {
        String s = out.toLowerCase(Locale.ROOT);
        if (s.contains("temurin") || s.contains("adoptopenjdk") || s.contains("adoptium")) return "Temurin";
        if (s.contains("microsoft")) return "Microsoft";
        if (s.contains("zulu") || s.contains("azul")) return "Zulu";
        if (s.contains("oracle")) return "Oracle";
        if (s.contains("corretto") || s.contains("amazon")) return "Corretto";
        if (s.contains("semeru") || s.contains("ibm")) return "Semeru";
        if (s.contains("bellsoft") || s.contains("liberica")) return "Liberica";
        return "OpenJDK";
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
}
