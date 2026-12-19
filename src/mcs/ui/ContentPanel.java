package mcs.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import mcs.core.CoreType;
import mcs.core.Downloader;
import mcs.core.Instance;

import javax.imageio.ImageIO;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 插件 / 模组页：从 Modrinth 搜索并安装到 plugins 或 mods 目录。
 */
public class ContentPanel extends JPanel {
    private final MainFrame host;
    private Instance inst;
    private CoreType core = CoreType.VANILLA;

    private final JLabel headingLabel = Ui.label("插件", 20, Font.BOLD, Theme.INK);
    private final JLabel hintLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final JTextField queryField = new JTextField();
    private final JButton searchBtn = Ui.primary("搜索", Icons.Kind.SEARCH);
    private final JPanel resultBox = new JPanel();
    private final JLabel statusLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final Map<String, ImageIcon> iconCache = new HashMap<>();

    private int searchSeq;
    private boolean searching;

    private record Hit(String id, String title, String description, String author, long downloads, String iconUrl) {
    }

    public ContentPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());

        JPanel top = new JPanel();
        top.setBackground(Theme.BG);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setBorder(new EmptyBorder(20, 40, 8, 40));
        headingLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        hintLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(headingLabel);
        top.add(Box.createVerticalStrut(6));
        top.add(hintLabel);
        top.add(Box.createVerticalStrut(14));

        JPanel searchRow = new JPanel(new BorderLayout(8, 0));
        searchRow.setOpaque(false);
        searchRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        searchRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        Ui.styleField(queryField);
        queryField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "输入插件 / 模组名称搜索");
        queryField.addActionListener(e -> search());
        searchRow.add(queryField, BorderLayout.CENTER);
        searchRow.add(searchBtn, BorderLayout.EAST);
        top.add(searchRow);
        add(top, BorderLayout.NORTH);

        resultBox.setBackground(Theme.BG);
        resultBox.setLayout(new BoxLayout(resultBox, BoxLayout.Y_AXIS));
        add(Ui.scroll(resultBox, new Insets(8, 40, 8, 40)), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBackground(Theme.BG);
        bottom.setBorder(new EmptyBorder(0, 40, 14, 40));
        statusLabel.setFont(Theme.ui(12, Font.PLAIN));
        bottom.add(statusLabel, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        searchBtn.addActionListener(e -> search());
    }

    private boolean supported() {
        return core.supportsPlugins() || core.supportsMods();
    }

    private String loaderName() {
        switch (core) {
            case FABRIC:
                return "fabric";
            case FOLIA:
                return "folia";
            case SPIGOT:
                return "spigot";
            case BUKKIT:
                return "bukkit";
            default:
                return "paper";
        }
    }

    private String folderName() {
        return core.supportsMods() ? "mods" : "plugins";
    }

    void setInstance(Instance inst) {
        this.inst = inst;
        this.core = inst == null ? CoreType.VANILLA : inst.coreType();
        searchSeq++;
        searching = false;
        boolean mod = core.supportsMods();
        headingLabel.setText(mod ? "模组" : "插件");
        if (!supported()) {
            hintLabel.setText("当前核心 " + core.label + " 不支持安装插件或模组；可改用 Paper、Purpur、Folia、Leaves、Spigot、Bukkit 或 Fabric。");
        } else if (mod) {
            hintLabel.setText("从 Modrinth 搜索模组，直接安装到 mods 目录，重启服务器后生效。");
        } else {
            hintLabel.setText("从 Modrinth 搜索插件，直接安装到 plugins 目录，重启服务器后生效。");
        }
        boolean en = supported();
        queryField.setEnabled(en);
        searchBtn.setEnabled(en);
        queryField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT,
                mod ? "输入模组名称搜索，例如 Sodium" : "输入插件名称搜索，例如 EssentialsX");
        statusLabel.setForeground(Theme.TEXT2);
        statusLabel.setText(" ");
        resultBox.removeAll();
        if (en) {
            showSuggestions();
        } else {
            Ui.Card c = new Ui.Card(new BorderLayout());
            c.setBorder(new EmptyBorder(22, 18, 22, 18));
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
            JLabel hint = Ui.label("这个核心没有插件或模组目录。", 13, Font.PLAIN, Theme.TEXT2);
            hint.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
            c.add(hint, BorderLayout.CENTER);
            resultBox.add(c);
            resultBox.revalidate();
            resultBox.repaint();
        }
    }

    private void showSuggestions() {
        resultBox.removeAll();
        boolean mod = core.supportsMods();
        Ui.Card c = new Ui.Card(new BorderLayout(0, 12));
        c.setBorder(new EmptyBorder(18, 18, 18, 18));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 122));
        c.add(Ui.label(mod ? "搜索 Modrinth 上的模组，例如：" : "搜索 Modrinth 上的插件，例如：", 13, Font.PLAIN, Theme.TEXT2), BorderLayout.NORTH);
        JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        chips.setOpaque(false);
        String[] names = mod ? new String[]{"Sodium", "Lithium", "Fabric API"} : new String[]{"EssentialsX", "LuckPerms", "CoreProtect"};
        for (String n : names) {
            JButton b = Ui.outline(n);
            b.addActionListener(e -> {
                queryField.setText(n);
                search();
            });
            chips.add(b);
        }
        c.add(chips, BorderLayout.CENTER);
        resultBox.add(c);
        resultBox.revalidate();
        resultBox.repaint();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private void search() {
        if (inst == null || !supported() || searching) {
            return;
        }
        String q = queryField.getText().trim();
        searching = true;
        int seq = ++searchSeq;
        searchBtn.setEnabled(false);
        statusLabel.setForeground(Theme.TEXT2);
        statusLabel.setText(q.isEmpty() ? "正在获取热门项目…" : "正在搜索…");
        resultBox.removeAll();
        resultBox.add(placeholderCard("正在搜索 Modrinth…"));
        resultBox.revalidate();
        resultBox.repaint();

        String type = core.supportsMods() ? "mod" : "plugin";
        String facets = "[[\"project_type:" + type + "\"],[\"categories:" + loaderName() + "\"]]";
        String url = "https://api.modrinth.com/v2/search?limit=20&index=relevance&query=" + enc(q) + "&facets=" + enc(facets);
        new Thread(() -> {
            try {
                JsonObject res = Downloader.getJson(url).getAsJsonObject();
                JsonArray hits = res.getAsJsonArray("hits");
                List<Hit> list = new ArrayList<>();
                for (JsonElement el : hits) {
                    JsonObject o = el.getAsJsonObject();
                    String icon = o.has("icon_url") && !o.get("icon_url").isJsonNull() ? o.get("icon_url").getAsString() : null;
                    list.add(new Hit(str(o, "project_id"), str(o, "title"), str(o, "description"), str(o, "author"),
                            o.has("downloads") ? o.get("downloads").getAsLong() : 0, icon));
                }
                SwingUtilities.invokeLater(() -> {
                    if (seq != searchSeq) {
                        return;
                    }
                    searching = false;
                    searchBtn.setEnabled(true);
                    renderResults(list);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    if (seq != searchSeq) {
                        return;
                    }
                    searching = false;
                    searchBtn.setEnabled(true);
                    statusLabel.setForeground(Theme.RED);
                    statusLabel.setText("搜索失败：" + MainFrame.friendly(ex));
                    showSuggestions();
                });
            }
        }, "mcs-modrinth").start();
    }

    private JPanel placeholderCard(String text) {
        Ui.Card c = new Ui.Card(new BorderLayout());
        c.setBorder(new EmptyBorder(22, 18, 22, 18));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
        JLabel hint = Ui.label(text, 13, Font.PLAIN, Theme.TEXT2);
        hint.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        c.add(hint, BorderLayout.CENTER);
        return c;
    }

    private void renderResults(List<Hit> list) {
        resultBox.removeAll();
        if (list.isEmpty()) {
            resultBox.add(placeholderCard("没有找到相关项目，换个关键词试试。"));
            statusLabel.setText(" ");
        } else {
            for (Hit h : list) {
                if (resultBox.getComponentCount() > 0) {
                    resultBox.add(Box.createVerticalStrut(8));
                }
                resultBox.add(resultRow(h));
            }
            statusLabel.setForeground(Theme.TEXT2);
            statusLabel.setText("找到 " + list.size() + " 个结果，点「安装」会直接下载到 " + folderName() + " 目录。");
        }
        resultBox.revalidate();
        resultBox.repaint();
    }

    private JPanel resultRow(Hit h) {
        Ui.Card row = new Ui.Card(new BorderLayout(10, 0));
        row.setBorder(new EmptyBorder(10, 12, 10, 10));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 78));

        JLabel icon = new JLabel();
        icon.setPreferredSize(new Dimension(32, 32));
        icon.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        row.add(icon, BorderLayout.WEST);
        loadIcon(h.iconUrl, icon);

        JPanel txt = new JPanel();
        txt.setOpaque(false);
        txt.setLayout(new BoxLayout(txt, BoxLayout.Y_AXIS));
        JLabel title = Ui.label(h.title, 13, Font.PLAIN, Theme.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        String d = h.description;
        if (d.length() > 72) {
            d = d.substring(0, 72) + "…";
        }
        JLabel desc = Ui.label(d, 11.5f, Font.PLAIN, Theme.TEXT2);
        desc.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel meta = Ui.label((h.author.isBlank() ? "" : h.author + " · ") + formatDownloads(h.downloads) + " 次下载", 11, Font.PLAIN, Theme.TEXT3);
        meta.setAlignmentX(Component.LEFT_ALIGNMENT);
        txt.add(title);
        txt.add(Box.createVerticalStrut(2));
        txt.add(desc);
        txt.add(Box.createVerticalStrut(2));
        txt.add(meta);
        row.add(txt, BorderLayout.CENTER);

        JButton install = Ui.outline("安装", Icons.Kind.DOWNLOAD);
        install.addActionListener(e -> install(h));
        JPanel rightWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        rightWrap.setOpaque(false);
        rightWrap.add(install);
        row.add(rightWrap, BorderLayout.EAST);
        return row;
    }

    private static String formatDownloads(long d) {
        if (d >= 10000) {
            return String.format(Locale.ROOT, "%.1f 万", d / 10000.0);
        }
        return String.valueOf(d);
    }

    private void loadIcon(String url, JLabel target) {
        if (url == null || url.isBlank()) {
            return;
        }
        ImageIcon cached = iconCache.get(url);
        if (cached != null) {
            target.setIcon(cached);
            return;
        }
        new Thread(() -> {
            try {
                byte[] data = Downloader.getBytes(url);
                BufferedImage src = ImageIO.read(new ByteArrayInputStream(data));
                if (src == null) {
                    return;
                }
                BufferedImage out = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = out.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.drawImage(src, 0, 0, 32, 32, null);
                g.dispose();
                ImageIcon ic = new ImageIcon(out);
                synchronized (iconCache) {
                    iconCache.put(url, ic);
                }
                SwingUtilities.invokeLater(() -> target.setIcon(ic));
            } catch (Exception ignored) {
            }
        }, "mcs-modrinth-icon").start();
    }

    // ---------- 安装 ----------

    private JsonArray fetchVersions(String projectId, String loader, String mc) throws IOException, InterruptedException {
        StringBuilder url = new StringBuilder("https://api.modrinth.com/v2/project/").append(projectId).append("/version");
        boolean first = true;
        if (loader != null) {
            url.append(first ? "?" : "&").append("loaders=").append(enc("[\"" + loader + "\"]"));
            first = false;
        }
        if (mc != null) {
            url.append(first ? "?" : "&").append("game_versions=").append(enc("[\"" + mc + "\"]"));
        }
        return Downloader.getJson(url.toString()).getAsJsonArray();
    }

    private static JsonObject pickFile(JsonObject version) {
        JsonArray files = version.getAsJsonArray("files");
        if (files == null || files.size() == 0) {
            return null;
        }
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("primary") && f.get("primary").getAsBoolean()) {
                return f;
            }
        }
        return files.get(0).getAsJsonObject();
    }

    private static String safeName(String filename) {
        String s = filename.replaceAll("[\\\\/:*?\"<>|]", "_");
        return s.isBlank() ? "download.jar" : s;
    }

    private void install(Hit hit) {
        if (inst == null || !supported()) {
            return;
        }
        final Instance target = inst;
        final String loader = loaderName();
        final String mc = target.mcVersion;
        final Path folder = Paths.get(target.dir, folderName());
        final String coreLabel = core.label;
        statusLabel.setForeground(Theme.TEXT2);
        statusLabel.setText("正在查找 " + hit.title + " 的适配版本…");
        new Thread(() -> {
            try {
                boolean fallback = false;
                JsonArray vers = fetchVersions(hit.id, loader, mc);
                if (vers.size() == 0) {
                    vers = fetchVersions(hit.id, loader, null);
                    fallback = true;
                }
                if (vers.size() == 0) {
                    final boolean fb0 = fallback;
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setForeground(Theme.RED);
                        statusLabel.setText("Modrinth 上没有适配 " + coreLabel + " " + mc + " 的版本" + (fb0 ? "。" : "。"));
                    });
                    return;
                }
                JsonObject ver = vers.get(0).getAsJsonObject();
                JsonObject file = pickFile(ver);
                if (file == null) {
                    throw new IOException("没有可下载的文件");
                }
                final String url = str(file, "url");
                final String filename = str(file, "filename");
                final long size = file.has("size") ? file.get("size").getAsLong() : -1;
                final boolean fb = fallback;
                SwingUtilities.invokeLater(() -> {
                    String saved = TaskDialog.run(host, "安装 " + hit.title, "正在下载 " + filename + "…", p -> {
                        Files.createDirectories(folder);
                        Downloader.download(url, folder.resolve(safeName(filename)), size, p);
                        return filename;
                    });
                    if (saved != null) {
                        statusLabel.setForeground(Theme.GREEN);
                        statusLabel.setText("已安装 " + saved + (fb ? "（没有精确匹配 " + mc + " 的版本，装的是最新适配版）" : "")
                                + "，重启服务器后生效。");
                    } else {
                        statusLabel.setForeground(Theme.RED);
                        statusLabel.setText("安装已取消或失败。");
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setForeground(Theme.RED);
                    statusLabel.setText("获取版本失败：" + MainFrame.friendly(ex));
                });
            }
        }, "mcs-modrinth-ver").start();
    }
}
