package mcs.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 备份服务：打包实例的世界/配置/插件，供备份页与定时任务共用。
 */
public final class BackupService {
    private static final Set<String> SKIP_DIRS = Set.of("logs", "cache", "libraries", "versions", "backups", "crash-reports", ".fabric");

    private BackupService() {
    }

    public record BackupFile(Path path, String name, long size, long mtime) {
    }

    public static Path backupsDir(Instance inst) {
        return Paths.get(inst.dir).resolve("backups");
    }

    public static Path createBackup(Instance inst) throws IOException {
        Path dir = Paths.get(inst.dir);
        Path backups = dir.resolve("backups");
        Files.createDirectories(backups);
        String name = "backup-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".zip";
        Path zip = backups.resolve(name);
        try (OutputStream fos = new BufferedOutputStream(Files.newOutputStream(zip));
             ZipOutputStream zos = new ZipOutputStream(fos)) {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs) {
                    if (d.equals(dir)) {
                        return FileVisitResult.CONTINUE;
                    }
                    String first = dir.relativize(d).getName(0).toString();
                    return SKIP_DIRS.contains(first) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Path rel = dir.relativize(file);
                    String firstName = rel.getName(0).toString();
                    if (SKIP_DIRS.contains(firstName)) {
                        return FileVisitResult.CONTINUE;
                    }
                    if (rel.getNameCount() == 1 && (firstName.toLowerCase(Locale.ROOT).endsWith(".jar") || firstName.startsWith(".fabric"))) {
                        return FileVisitResult.CONTINUE;
                    }
                    zos.putNextEntry(new ZipEntry(rel.toString().replace('\\', '/')));
                    Files.copy(file, zos);
                    zos.closeEntry();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return zip;
    }

    public static List<BackupFile> listBackups(Instance inst) {
        List<BackupFile> out = new ArrayList<>();
        Path dir = backupsDir(inst);
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")).forEach(p -> {
                try {
                    BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class);
                    out.add(new BackupFile(p, p.getFileName().toString(), a.size(), a.lastModifiedTime().toMillis()));
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparingLong(BackupFile::mtime).reversed());
        return out;
    }

    /**
     * 只保留最新的 keep 份备份（keep <= 0 表示不限制），返回删除的数量。
     */
    public static int prune(Instance inst, int keep) {
        if (keep <= 0) {
            return 0;
        }
        List<BackupFile> all = listBackups(inst);
        int removed = 0;
        for (int i = keep; i < all.size(); i++) {
            try {
                if (Files.deleteIfExists(all.get(i).path())) {
                    removed++;
                }
            } catch (IOException ignored) {
            }
        }
        return removed;
    }

    public static void restore(Path zip, Path dir) throws IOException {
        Files.createDirectories(dir);
        try (InputStream fis = new BufferedInputStream(Files.newInputStream(zip));
             ZipInputStream zis = new ZipInputStream(fis)) {
            ZipEntry e;
            byte[] buf = new byte[128 * 1024];
            while ((e = zis.getNextEntry()) != null) {
                Path out = dir.resolve(e.getName()).normalize();
                if (!out.startsWith(dir)) {
                    continue;
                }
                if (e.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    if (out.getParent() != null) {
                        Files.createDirectories(out.getParent());
                    }
                    try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(out))) {
                        int n;
                        while ((n = zis.read(buf)) > 0) {
                            os.write(buf, 0, n);
                        }
                    }
                }
            }
        }
    }
}
