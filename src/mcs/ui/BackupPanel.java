package mcs.ui;

import mcs.core.Instance;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.Font;
import java.awt.Insets;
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
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 备份页：打包存档与配置、查看 / 恢复 / 删除备份。
 */
public class BackupPanel extends JPanel {
    private static final Set<String> SKIP_DIRS = Set.of("logs", "cache", "libraries", "versions", "backups", "crash-reports", ".fabric");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final MainFrame host;
    private final JPanel listBox = new JPanel();
    private final JLabel pathLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT3);
    private final JLabel hintLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final JButton backupBtn = Ui.primary("立即备份", Icons.Kind.BACKUP);
    private final Timer hintTimer;

    private Instance inst;
    private boolean locked;
    private boolean busy;

    private record BackupFile(Path path, String name, long size, long mtime) {
    }

    public BackupPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());

        hintTimer = new Timer(3500, e -> {
            if (!busy) {
                hintLabel.setForeground(Theme.TEXT2);
                hintLabel.setText(" ");
            }
        });
        hintTimer.setRepeats(false);

        JPanel content = new JPanel();
        content.setBackground(Theme.BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JPanel top = new JPanel(new BorderLayout(16, 0));
        top.setOpaque(false);
        top.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        JPanel headLeft = new JPanel();
        headLeft.setOpaque(false);
        headLeft.setLayout(new BoxLayout(headLeft, BoxLayout.Y_AXIS));
        JLabel headTitle = Ui.label("备份", 20, Font.BOLD, Theme.INK);
        headTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel headSub = Ui.label("把存档、配置和插件打包进 backups 文件夹；恢复前请先停止服务器。", 12, Font.PLAIN, Theme.TEXT2);
        headSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        headLeft.add(headTitle);
        headLeft.add(Box.createVerticalStrut(6));
        headLeft.add(headSub);
        top.add(headLeft, BorderLayout.CENTER);
        JPanel right = new JPanel(new GridBagLayout());
        right.setOpaque(false);
        right.add(backupBtn);
        top.add(right, BorderLayout.EAST);
        content.add(top);
        content.add(Box.createVerticalStrut(12));
        pathLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(pathLabel);
        content.add(Box.createVerticalStrut(3));
        hintLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(hintLabel);
        content.add(Box.createVerticalStrut(12));

        listBox.setBackground(Theme.BG);
        listBox.setLayout(new BoxLayout(listBox, BoxLayout.Y_AXIS));
        listBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(listBox);

        add(Ui.scroll(content, new Insets(20, 40, 24, 40)), BorderLayout.CENTER);

        backupBtn.addActionListener(e -> startBackup());
    }

    void load(Instance inst) {
        this.inst = inst;
        hintTimer.stop();
        hintLabel.setForeground(Theme.TEXT2);
        hintLabel.setText(" ");
        if (inst != null) {
            pathLabel.setText("保存位置：" + Paths.get(inst.dir).resolve("backups"));
        }
        refreshList();
    }

    void setLocked(boolean locked) {
        this.locked = locked;
        refreshList();
    }

    private void refreshList() {
        listBox.removeAll();
        if (inst == null) {
            listBox.revalidate();
            listBox.repaint();
            return;
        }
        backupBtn.setEnabled(!busy);
        List<BackupFile> files = listBackups();
        if (files.isEmpty()) {
            Ui.Card empty = new Ui.Card(new BorderLayout());
            empty.setBorder(new EmptyBorder(22, 18, 22, 18));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            empty.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
            JLabel hint = Ui.label("还没有备份。点右上角「立即备份」创建第一个。", 13, Font.PLAIN, Theme.TEXT2);
            hint.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
            empty.add(hint, BorderLayout.CENTER);
            listBox.add(empty);
        } else {
            for (BackupFile f : files) {
                if (listBox.getComponentCount() > 0) {
                    listBox.add(Box.createVerticalStrut(8));
                }
                listBox.add(backupRow(f));
            }
        }
        listBox.revalidate();
        listBox.repaint();
    }

    private JComponent backupRow(BackupFile f) {
        Ui.Card row = new Ui.Card(new BorderLayout(12, 0));
        row.setBorder(new EmptyBorder(10, 14, 10, 10));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));

        JPanel txt = new JPanel();
        txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        JLabel name = Ui.label(f.name, 13, Font.PLAIN, Theme.INK);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel meta = Ui.label(formatSize(f.size) + " · " + TIME_FMT.format(Instant.ofEpochMilli(f.mtime)), 11.5f, Font.PLAIN, Theme.TEXT3);
        meta.setAlignmentX(Component.LEFT_ALIGNMENT);
        txt.add(name);
        txt.add(Box.createVerticalStrut(3));
        txt.add(meta);
        row.add(txt, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        btns.setOpaque(false);
        JButton restore = Ui.outline("恢复");
        restore.setEnabled(!busy && !locked);
        restore.setToolTipText(locked ? "先停止服务器再恢复" : "用这个备份覆盖当前存档与配置");
        restore.addActionListener(e -> restore(f));
        JButton delete = Ui.danger("删除", Icons.Kind.TRASH);
        delete.setEnabled(!busy);
        delete.addActionListener(e -> deleteBackup(f));
        btns.add(restore);
        btns.add(delete);
        row.add(btns, BorderLayout.EAST);
        return row;
    }

    private List<BackupFile> listBackups() {
        List<BackupFile> out = new ArrayList<>();
        if (inst == null) {
            return out;
        }
        Path dir = Paths.get(inst.dir).resolve("backups");
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (java.util.stream.Stream<Path> s = Files.list(dir)) {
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

    // ---------- 备份 / 恢复 / 删除 ----------

    private void startBackup() {
        if (inst == null || busy) {
            return;
        }
        final Instance target = inst;
        busy = true;
        backupBtn.setEnabled(false);
        hintTimer.stop();
        setHint("正在打包存档与配置…", Theme.TEXT2);
        refreshList();
        new Thread(() -> {
            try {
                Path dir = Paths.get(target.dir);
                Path backups = dir.resolve("backups");
                Files.createDirectories(backups);
                String name = "backup-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date()) + ".zip";
                Path zip = backups.resolve(name);
                zipDir(dir, zip);
                SwingUtilities.invokeLater(() -> {
                    busy = false;
                    hintLabel.setForeground(Theme.GREEN);
                    hintLabel.setText("已创建备份 " + name);
                    refreshList();
                    hintTimer.restart();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    busy = false;
                    hintLabel.setForeground(Theme.RED);
                    hintLabel.setText("备份失败：" + MainFrame.friendly(ex));
                    refreshList();
                });
            }
        }, "mcs-backup").start();
    }

    private void restore(BackupFile f) {
        if (inst == null || busy || locked) {
            return;
        }
        if (!Ui.confirm(this, "恢复备份",
                "恢复会用「" + f.name + "」覆盖当前的世界和配置（不会删除备份里没有的文件）。\n恢复后请重启服务器。\n\n继续吗？",
                "恢复", "取消")) {
            return;
        }
        final Instance target = inst;
        busy = true;
        backupBtn.setEnabled(false);
        hintTimer.stop();
        setHint("正在恢复 " + f.name + "…", Theme.TEXT2);
        refreshList();
        new Thread(() -> {
            try {
                unzipTo(f.path, Paths.get(target.dir));
                SwingUtilities.invokeLater(() -> {
                    busy = false;
                    hintLabel.setForeground(Theme.GREEN);
                    hintLabel.setText("已恢复 " + f.name + "，重启服务器后生效。");
                    refreshList();
                    hintTimer.restart();
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    busy = false;
                    hintLabel.setForeground(Theme.RED);
                    hintLabel.setText("恢复失败：" + MainFrame.friendly(ex));
                    refreshList();
                });
            }
        }, "mcs-restore").start();
    }

    private void deleteBackup(BackupFile f) {
        if (busy) {
            return;
        }
        if (!Ui.confirm(this, "删除备份", "删除备份「" + f.name + "」？此操作不可恢复。", "删除", "取消")) {
            return;
        }
        try {
            Files.deleteIfExists(f.path);
            hintTimer.stop();
            setHint("已删除 " + f.name, Theme.TEXT2);
            refreshList();
        } catch (IOException ex) {
            setHint("删除失败：" + MainFrame.friendly(ex), Theme.RED);
        }
    }

    private void setHint(String text, java.awt.Color color) {
        hintLabel.setForeground(color);
        hintLabel.setText(text);
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1024.0 / 1024.0);
    }

    private static void zipDir(Path dir, Path zip) throws IOException {
        try (OutputStream fos = new BufferedOutputStream(Files.newOutputStream(zip));
             ZipOutputStream zos = new ZipOutputStream(fos)) {
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs) {
                    if (d.equals(dir)) {
                        return FileVisitResult.CONTINUE;
                    }
                    String first = dir.relativize(d).getName(0).toString();
                    if (SKIP_DIRS.contains(first)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Path rel = dir.relativize(file);
                    String firstName = rel.getName(0).toString();
                    if (SKIP_DIRS.contains(firstName)) {
                        return FileVisitResult.CONTINUE;
                    }
                    if (rel.getNameCount() == 1 && (firstName.toLowerCase(Locale.ROOT).endsWith(".jar")
                            || firstName.startsWith(".fabric"))) {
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
    }

    private static void unzipTo(Path zip, Path dir) throws IOException {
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
