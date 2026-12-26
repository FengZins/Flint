package mcs.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;

public final class Downloader {
    public static final String UA = "MCS-Launcher/0.1 (local desktop app)";
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private Downloader() {
    }

    public static String getString(String url) throws IOException, InterruptedException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return getStringOnce(url);
            } catch (IOException e) {
                last = e;
                if (attempt == 0) {
                    Thread.sleep(400);
                }
            }
        }
        throw last;
    }

    private static String getStringOnce(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", UA)
                .header("Accept", "*/*")
                .GET().build();
        HttpResponse<byte[]> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (res.statusCode() / 100 != 2) {
            throw new IOException("请求失败（HTTP " + res.statusCode() + "）");
        }
        return new String(res.body(), StandardCharsets.UTF_8);
    }

    public static byte[] getBytes(String url) throws IOException, InterruptedException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(45))
                        .header("User-Agent", UA)
                        .GET().build();
                HttpResponse<byte[]> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() / 100 != 2) {
                    throw new IOException("请求失败（HTTP " + res.statusCode() + "）");
                }
                return res.body();
            } catch (IOException e) {
                last = e;
                if (attempt == 0) {
                    Thread.sleep(400);
                }
            }
        }
        throw last;
    }

    public static JsonElement getJson(String url) throws IOException, InterruptedException {
        return JsonParser.parseString(getString(url));
    }

    public static void download(String url, Path dest, long expectedSize, Progress p) throws IOException, InterruptedException {
        IOException last = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                downloadOnce(url, dest, expectedSize, p);
                return;
            } catch (IOException e) {
                last = e;
                try {
                    Files.deleteIfExists(dest.resolveSibling(dest.getFileName() + ".part"));
                } catch (IOException ignored) {
                }
                if (attempt == 0) {
                    if (p != null) {
                        p.report("网络波动，正在重试…", 0, expectedSize > 0 ? expectedSize : -1);
                    }
                    Thread.sleep(400);
                }
            }
        }
        throw last;
    }

    private static void downloadOnce(String url, Path dest, long expectedSize, Progress p) throws IOException, InterruptedException {
        Path parent = dest.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Path tmp = dest.resolveSibling(dest.getFileName() + ".part");
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(120))
                .header("User-Agent", UA)
                .GET().build();
        HttpResponse<InputStream> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() / 100 != 2) {
            res.body().close();
            throw new IOException("下载失败（HTTP " + res.statusCode() + "）");
        }
        long total = res.headers().firstValueAsLong("Content-Length").orElse(expectedSize);
        try (InputStream in = res.body(); OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp))) {
            byte[] buf = new byte[128 * 1024];
            long read = 0, lastReport = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                read += n;
                if (p != null && read - lastReport >= 256 * 1024) {
                    lastReport = read;
                    p.report(null, read, total);
                }
            }
            if (p != null) {
                p.report(null, read, total > 0 ? total : read);
            }
        } catch (IOException e) {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
            throw e;
        }
        try {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static String sha256(Path file) throws IOException {
        return digest(file, "SHA-256");
    }

    public static String sha1(Path file) throws IOException {
        return digest(file, "SHA-1");
    }

    private static String digest(Path file, String algorithm) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] buf = new byte[128 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
