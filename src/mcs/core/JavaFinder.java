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

    private static final String TUNA_LISTING = "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/%d/jdk/x64/windows/";
    private static final Pattern ZIP_NAME = Pattern.compile("href=\"(OpenJDK\\d+U?-jdk_x64_windows_hotspot_[0-9._]+?\\.zip)\"");

    /**
     * 通过镜像下载并解压 JDK 到应用数据目录。优先清华镜像，失败依次回退微软与 Adoptium 官方源。
     */
    public static JavaInfo download(int feature, Progress p) throws IOException, InterruptedException {
        Path base = App.javaDir();
        Files.createDirectories(base);
        Path zip = base.resolve("jdk-" + feature + ".zip");
        report(p, "正在下载 Java " + feature + "（约 200 MB）…", 0, -1);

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
        urls.add("https://aka.ms/download-jdk/microsoft-jdk-" + feature + "-windows-x64.zip");
        urls.add("https://api.adoptium.net/v3/binary/latest/" + feature
                + "/ga/windows/x64/jdk/hotspot/normal/eclipse");
        return urls;
    }

    private static int compareJdkZipNames(String a, String b) {
        String va = a.replaceAll(".*hotspot_", "").replace(".zip", "");
        String vb = b.replaceAll(".*hotspot_", "").replace(".zip", "");
        String[] pa = va.split("[._]");
        String[] pb = vb.split("[._]");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int y = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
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
        if (s.contains("temurin") || s.contains("adoptopenjdk")) return "Temurin";
        if (s.contains("microsoft")) return "Microsoft";
        if (s.contains("zulu")) return "Zulu";
        if (s.contains("oracle")) return "Oracle";
        if (s.contains("corretto")) return "Corretto";
        if (s.contains("semeru") || s.contains("ibm")) return "Semeru";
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
