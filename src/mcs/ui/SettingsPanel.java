package mcs.ui;

import mcs.core.CoreInstaller;
import mcs.core.Instance;
import mcs.core.JavaFinder;
import mcs.core.JavaInfo;
import mcs.core.JavaReq;
import mcs.core.ServerProperties;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 实例配置页：卡片式分组（服务器设置 / 启动设置 / 实例目录）。
 */
public class SettingsPanel extends JPanel {
    private static final int MAXW = 780;
    private static final String[] GAMEMODES = {"survival", "creative", "adventure", "spectator"};
    private static final String[] GAMEMODE_LABELS = {"生存", "创造", "冒险", "旁观"};
    private static final String[] DIFFICULTIES = {"peaceful", "easy", "normal", "hard"};
    private static final String[] DIFFICULTY_LABELS = {"和平", "简单", "普通", "困难"};
    private static final String LOCK_TEXT = "服务器运行中，停止后才能修改。";

    private final MainFrame host;

    private final JTextField motdField = new JTextField();
    private final JTextField portField = new JTextField();
    private final JTextField maxPlayersField = new JTextField();
    private final JComboBox<String> gamemodeCombo = new JComboBox<>(GAMEMODE_LABELS);
    private final JComboBox<String> difficultyCombo = new JComboBox<>(DIFFICULTY_LABELS);
    private final JTextField viewDistField = new JTextField();
    private final JTextField simDistField = new JTextField();
    private final JCheckBox onlineBox = Ui.checkBox("仅允许正版玩家进入");
    private final JCheckBox pvpBox = Ui.checkBox("玩家对战 (PVP)");
    private final JCheckBox whitelistBox = Ui.checkBox("白名单");

    private final JComboBox<String> javaCombo = new JComboBox<>();
    private final JButton downloadJavaBtn = Ui.ghost("下载 Java…", Icons.Kind.DOWNLOAD);
    private final JTextField memField = new JTextField();
    private final JTextField jvmArgsField = new JTextField();
    private final JCheckBox autoRestartBox = Ui.checkBox("服务器意外退出时自动重启（5 分钟内最多 3 次）");
    private final JCheckBox dailyRestartBox = Ui.checkBox("每日定时重启");
    private final JTextField dailyTimeField = new JTextField();
    private final JTextField backupHoursField = new JTextField();
    private final JTextField backupKeepField = new JTextField();

    private final JLabel dirLabel = new JLabel(" ");
    private final JLabel iconPreview = new JLabel();
    private final JButton importIconBtn = Ui.outline("选择图片…", Icons.Kind.IMAGE);
    private final JButton resetIconBtn = Ui.ghost("恢复默认");
    private final JButton openDirBtn = Ui.outline("打开目录", Icons.Kind.FOLDER);
    private final JButton deleteBtn = Ui.danger("删除实例", Icons.Kind.TRASH);
    private final JButton saveBtn = Ui.primary("保存修改");
    private final JButton checkUpdateBtn = Ui.ghost("检查更新", Icons.Kind.RESTART);
    private final JLabel hintLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);

    private final JLabel infoCore = Ui.label("—", 13, Font.PLAIN, Theme.INK);
    private final JLabel infoVersion = Ui.label("—", 13, Font.PLAIN, Theme.INK);
    private final JLabel infoPort = Ui.label("—", 13, Font.PLAIN, Theme.INK);
    private final JLabel infoJava = Ui.label("—", 13, Font.PLAIN, Theme.INK);

    private final List<JComponent> propInputs = new ArrayList<>();
    private final List<JComponent> launchInputs = new ArrayList<>();
    private final Timer hintTimer;

    private Instance inst;
    private boolean locked = false;
    private List<JavaInfo> javas = List.of();

    public SettingsPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());

        hintTimer = new Timer(2400, e -> {
            if (!locked) {
                hintLabel.setForeground(Theme.TEXT2);
                hintLabel.setText(" ");
            }
        });
        hintTimer.setRepeats(false);

        propInputs.add(motdField);
        propInputs.add(portField);
        propInputs.add(maxPlayersField);
        propInputs.add(gamemodeCombo);
        propInputs.add(difficultyCombo);
        propInputs.add(viewDistField);
        propInputs.add(simDistField);
        propInputs.add(onlineBox);
        propInputs.add(pvpBox);
        propInputs.add(whitelistBox);

        launchInputs.add(javaCombo);
        launchInputs.add(downloadJavaBtn);
        launchInputs.add(memField);
        launchInputs.add(jvmArgsField);
        launchInputs.add(autoRestartBox);
        // 定时任务控件也需在运行中锁定，否则与保存逻辑的运行态约束不一致
        launchInputs.add(dailyRestartBox);
        launchInputs.add(dailyTimeField);
        launchInputs.add(backupHoursField);
        launchInputs.add(backupKeepField);

        for (JTextField f : List.of(motdField, portField, maxPlayersField, viewDistField, simDistField, memField, jvmArgsField, dailyTimeField, backupHoursField, backupKeepField)) {
            Ui.styleField(f);
        }
        dailyTimeField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "04:00");
        backupHoursField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "0");
        backupKeepField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "5");
        Ui.styleCombo(gamemodeCombo);
        Ui.styleCombo(difficultyCombo);
        Ui.styleCombo(javaCombo);
        jvmArgsField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "可选，例如 -XX:+UseG1GC");

        JPanel content = new JPanel();
        content.setBackground(Theme.BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        // ---- 页头 ----
        JLabel title = Ui.label("配置", 20, Font.BOLD, Theme.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = Ui.label("调整服务器参数与启动方式，修改后点底部「保存修改」。", 12, Font.PLAIN, Theme.TEXT2);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(6));
        content.add(sub);
        content.add(Box.createVerticalStrut(18));

        // ---- 概览 ----
        Ui.Card infoCard = new Ui.Card(new BorderLayout());
        infoCard.setBorder(new EmptyBorder(14, 18, 12, 18));
        infoCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        infoCard.setMaximumSize(new Dimension(MAXW, 78));
        JPanel infoGrid = new JPanel(new GridLayout(1, 4, 14, 0));
        infoGrid.setOpaque(false);
        infoGrid.add(infoCell("服务端核心", infoCore));
        infoGrid.add(infoCell("游戏版本", infoVersion));
        infoGrid.add(infoCell("端口", infoPort));
        infoGrid.add(infoCell("Java 运行时", infoJava));
        infoCard.add(infoGrid, BorderLayout.CENTER);
        JPanel infoEast = new JPanel(new java.awt.GridBagLayout());
        infoEast.setOpaque(false);
        infoEast.add(checkUpdateBtn);
        infoCard.add(infoEast, BorderLayout.EAST);
        content.add(infoCard);
        content.add(Box.createVerticalStrut(14));

        // ---- 服务器设置 ----
        content.add(buildServerCard());
        content.add(Box.createVerticalStrut(14));

        // ---- 启动设置 ----
        content.add(buildLaunchCard());
        content.add(Box.createVerticalStrut(14));

        // ---- 服务器图标 ----
        content.add(buildIconCard());
        content.add(Box.createVerticalStrut(14));

        // ---- 定时任务 ----
        content.add(buildScheduleCard());
        content.add(Box.createVerticalStrut(14));

        // ---- 实例目录 ----
        content.add(buildInstanceCard());
        content.add(Box.createVerticalStrut(18));

        // ---- 保存 ----
        JPanel saveRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        saveRow.setOpaque(false);
        saveRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        saveRow.add(saveBtn);
        saveRow.add(hintLabel);
        saveRow.setMaximumSize(new Dimension(MAXW, 40));
        content.add(saveRow);
        content.add(Box.createVerticalStrut(20));

        JScrollPane scroll = Ui.scroll(content, new java.awt.Insets(22, 40, 24, 40));
        add(scroll, BorderLayout.CENTER);

        saveBtn.addActionListener(e -> save());
        checkUpdateBtn.addActionListener(e -> checkUpdate());
        importIconBtn.addActionListener(e -> chooseIcon());
        resetIconBtn.addActionListener(e -> resetIcon());
        deleteBtn.addActionListener(e -> {
            if (inst != null) {
                host.deleteInstance(inst);
            }
        });
        openDirBtn.addActionListener(e -> {
            if (inst != null) {
                host.openDir(inst);
            }
        });
        downloadJavaBtn.addActionListener(e -> {
            int suggest = inst == null ? 25 : JavaReq.required(inst.mcVersion);
            host.downloadJavaFlow(suggest, info -> {
                List<JavaInfo> merged = new ArrayList<>(javas);
                merged.removeIf(j -> JavaFinder.samePath(j.path(), info.path().toString()));
                merged.add(info);
                merged.sort((a, b) -> {
                    if (a.major() != b.major()) return Integer.compare(b.major(), a.major());
                    return a.label().compareToIgnoreCase(b.label());
                });
                setJavas(merged);
                host.setJavas(merged);
                for (int i = 0; i < javas.size(); i++) {
                    if (JavaFinder.samePath(javas.get(i).path(), info.path().toString())) {
                        javaCombo.setSelectedIndex(i + 1);
                        break;
                    }
                }
                infoJava.setText(javaText());
                flashHint("Java " + info.major() + " 已下载，点击保存后生效。", Theme.GREEN);
            });
        });
    }

    // ---------- 卡片构建 ----------

    private JPanel infoCell(String caption, JLabel value) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        JLabel c = Ui.label(caption, 11, Font.PLAIN, Theme.TEXT3);
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        value.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(c);
        p.add(Box.createVerticalStrut(4));
        p.add(value);
        return p;
    }

    private Ui.Card newCard() {
        Ui.Card c = new Ui.Card(new BorderLayout());
        c.setBorder(new EmptyBorder(16, 18, 18, 18));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(MAXW, 10000));
        return c;
    }

    private JPanel cardHead(Icons.Kind kind, String title, String caption) {
        JPanel p = new JPanel(new BorderLayout(12, 0));
        p.setOpaque(false);
        p.add(new Ui.IconTile(kind, 34), BorderLayout.WEST);
        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        JLabel t = Ui.label(title, 14, Font.BOLD, Theme.INK);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel c = Ui.label(caption, 12, Font.PLAIN, Theme.TEXT2);
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        col.add(t);
        col.add(Box.createVerticalStrut(3));
        col.add(c);
        p.add(col, BorderLayout.CENTER);
        p.setBorder(new EmptyBorder(0, 0, 16, 0));
        return p;
    }

    private static JPanel column() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private static JPanel block(String label, Component field) {
        JPanel p = new JPanel(new BorderLayout(0, 7));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(Ui.label(label, 12, Font.PLAIN, Theme.TEXT2), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
        return p;
    }

    private static JPanel pair(JPanel a, JPanel b) {
        JPanel p = new JPanel(new GridLayout(1, 2, 16, 0));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(a);
        p.add(b);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
        return p;
    }

    private static JPanel checks(JCheckBox... boxes) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 2));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (int i = 0; i < boxes.length; i++) {
            if (i > 0) {
                p.add(Box.createHorizontalStrut(22));
            }
            p.add(boxes[i]);
        }
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        return p;
    }

    private Ui.Card buildServerCard() {
        JPanel body = column();
        body.add(block("MOTD（服务器列表里显示的介绍）", motdField));
        body.add(Box.createVerticalStrut(14));
        body.add(pair(block("端口", portField), block("最大玩家数", maxPlayersField)));
        body.add(Box.createVerticalStrut(14));
        body.add(pair(block("游戏模式", gamemodeCombo), block("难度", difficultyCombo)));
        body.add(Box.createVerticalStrut(14));
        body.add(pair(block("视野距离", viewDistField), block("模拟距离", simDistField)));
        body.add(Box.createVerticalStrut(12));
        body.add(checks(onlineBox, pvpBox, whitelistBox));

        Ui.Card card = newCard();
        card.add(cardHead(Icons.Kind.SERVER, "服务器设置", "对应 server.properties 中的常用项，重启服务器后生效。"), BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private Ui.Card buildLaunchCard() {
        JPanel javaRow = new JPanel(new BorderLayout(8, 0));
        javaRow.setOpaque(false);
        javaRow.add(javaCombo, BorderLayout.CENTER);
        javaRow.add(downloadJavaBtn, BorderLayout.EAST);

        JPanel body = column();
        body.add(block("Java 运行时", javaRow));
        body.add(Box.createVerticalStrut(14));
        body.add(pair(block("最大内存 (MB)", memField), block("JVM 参数（可选）", jvmArgsField)));
        body.add(Box.createVerticalStrut(12));
        autoRestartBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(autoRestartBox);

        Ui.Card card = newCard();
        card.add(cardHead(Icons.Kind.PLAY, "启动设置", "控制服务器用哪个 Java、分配多少内存，下次启动生效。"), BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private void checkUpdate() {
        if (inst == null) {
            return;
        }
        if (locked) {
            flashHint("先停止服务器，再升级核心。", Theme.RED);
            return;
        }
        checkUpdateBtn.setEnabled(false);
        final Instance target = inst;
        new Thread(() -> {
            try {
                java.util.List<String> vers = CoreInstaller.fetchVersions(target.coreType());
                String latest = vers.isEmpty() ? null : vers.get(0);
                javax.swing.SwingUtilities.invokeLater(() -> {
                    checkUpdateBtn.setEnabled(true);
                    if (latest == null) {
                        flashHint("没有获取到可用版本。", Theme.RED);
                        return;
                    }
                    if (latest.equals(target.mcVersion)) {
                        flashHint("当前已是最新版本（" + latest + "）。", Theme.GREEN);
                        return;
                    }
                    if (!Ui.confirm(SettingsPanel.this, "升级核心",
                            "发现新版本 " + latest + "（当前 " + target.mcVersion + "）。\n升级会重新下载核心并覆盖 server.jar，世界与配置不受影响。\n\n确定升级吗？",
                            "升级", "取消")) {
                        return;
                    }
                    startUpgrade(target, latest);
                });
            } catch (Exception ex) {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    checkUpdateBtn.setEnabled(true);
                    flashHint("检查更新失败：" + MainFrame.friendly(ex), Theme.RED);
                });
            }
        }, "flint-core-check").start();
    }

    private JavaInfo pickJavaForInstall() {
        if (inst != null && inst.javaPath != null && !inst.javaPath.isEmpty()) {
            for (JavaInfo j : javas) {
                if (JavaFinder.samePath(j.path(), inst.javaPath)) {
                    return j;
                }
            }
        }
        int req = JavaReq.required(inst == null ? "1.21" : inst.mcVersion);
        JavaInfo best = null;
        for (JavaInfo j : javas) {
            if (j.major() >= req && (best == null || j.major() < best.major())) {
                best = j;
            }
        }
        if (best != null) {
            return best;
        }
        return javas.isEmpty() ? null : javas.get(0);
    }

    private void startUpgrade(Instance target, String version) {
        Path dir = Paths.get(target.dir);
        JavaInfo java = pickJavaForInstall();
        Path exe = java != null ? java.path() : Paths.get(System.getProperty("java.home"), "bin", "java.exe");
        String saved = TaskDialog.run(javax.swing.SwingUtilities.getWindowAncestor(this), "升级核心 " + version,
                "正在下载并安装 " + target.coreType().label + " " + version + "…",
                p -> {
                    CoreInstaller.install(target.coreType(), version, dir, exe, (s, d, t) -> p.report(s, d, t));
                    return version;
                });
        if (saved == null) {
            flashHint("升级已取消或失败。", Theme.RED);
            return;
        }
        target.mcVersion = version;
        host.saveInstance(target);
        load(target);
        flashHint("已升级到 " + version + "，重启服务器后生效。", Theme.GREEN);
    }

    private Ui.Card buildIconCard() {
        iconPreview.setPreferredSize(new Dimension(44, 44));
        JPanel row = new JPanel(new BorderLayout(14, 0));
        row.setOpaque(false);
        row.add(iconPreview, BorderLayout.WEST);
        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        JLabel tip = new JLabel("<html><body>可选：导入你自己的服务器图标（PNG / JPG，自动裁成 64×64）。<br>应用内和 Minecraft 服务器列表都会显示它；不设置就不显示图标。</body></html>");
        tip.setFont(Theme.ui(12, Font.PLAIN));
        tip.setForeground(Theme.TEXT2);
        tip.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.LEFT_ALIGNMENT);
        btns.add(importIconBtn);
        btns.add(resetIconBtn);
        col.add(tip);
        col.add(Box.createVerticalStrut(8));
        col.add(btns);
        row.add(col, BorderLayout.CENTER);
        Ui.Card card = newCard();
        card.add(cardHead(Icons.Kind.IMAGE, "服务器图标", "默认不显示图标，可导入一张自己的图片。"), BorderLayout.NORTH);
        card.add(row, BorderLayout.CENTER);
        return card;
    }

    private void updateIconPreview() {
        if (inst == null) {
            iconPreview.setIcon(null);
            return;
        }
        boolean custom = InstanceIcons.hasCustomIcon(inst);
        iconPreview.setVisible(custom);
        if (custom) {
            iconPreview.setIcon(new javax.swing.ImageIcon(InstanceIcons.load(inst, 44)));
        }
        resetIconBtn.setVisible(custom);
    }

    private void chooseIcon() {
        if (inst == null) {
            return;
        }
        javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
        fc.setDialogTitle("选择服务器图标");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("图片文件（PNG / JPG）", "png", "jpg", "jpeg"));
        if (fc.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION || fc.getSelectedFile() == null) {
            return;
        }
        try {
            InstanceIcons.saveServerIcon(inst, fc.getSelectedFile());
            updateIconPreview();
            host.saveInstance(inst);
            flashHint("图标已保存，重启服务器后服务器列表里也会更新。", Theme.GREEN);
        } catch (Exception ex) {
            flashHint("导入图标失败：" + MainFrame.friendly(ex), Theme.RED);
        }
    }

    private void resetIcon() {
        if (inst == null) {
            return;
        }
        if (!Ui.confirm(this, "恢复默认图标", "会删除服务器目录里的 server-icon.png，应用和 Minecraft 服务器列表都会恢复默认图标。", "恢复默认", "取消")) {
            return;
        }
        try {
            InstanceIcons.removeServerIcon(inst);
            updateIconPreview();
            host.saveInstance(inst);
            flashHint("已恢复默认图标", Theme.TEXT2);
        } catch (Exception ex) {
            flashHint("操作失败：" + MainFrame.friendly(ex), Theme.RED);
        }
    }

    private Ui.Card buildScheduleCard() {
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        row1.setOpaque(false);
        row1.setAlignmentX(Component.LEFT_ALIGNMENT);
        dailyTimeField.setPreferredSize(new Dimension(84, 34));
        row1.add(dailyRestartBox);
        row1.add(Ui.label("重启时间 (HH:mm)", 12, Font.PLAIN, Theme.TEXT2));
        row1.add(dailyTimeField);
        row1.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));

        JPanel body = column();
        body.add(row1);
        body.add(Box.createVerticalStrut(14));
        body.add(pair(block("自动备份间隔（小时，0 为关闭）", backupHoursField), block("保留最近几份备份（0 为不限）", backupKeepField)));

        Ui.Card card = newCard();
        card.add(cardHead(Icons.Kind.RESTART, "定时任务", "到点自动重启服务器，按间隔自动备份并清理旧备份。"), BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private Ui.Card buildInstanceCard() {
        dirLabel.setFont(Theme.ui(12, Font.PLAIN));
        dirLabel.setForeground(Theme.TEXT2);
        JPanel left = new JPanel(new BorderLayout(0, 7));
        left.setOpaque(false);
        left.add(Ui.label("实例目录", 12, Font.PLAIN, Theme.TEXT2), BorderLayout.NORTH);
        left.add(dirLabel, BorderLayout.CENTER);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        btns.setOpaque(false);
        btns.add(openDirBtn);
        btns.add(deleteBtn);
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        row.add(left, BorderLayout.CENTER);
        row.add(btns, BorderLayout.EAST);

        Ui.Card card = newCard();
        card.add(cardHead(Icons.Kind.FOLDER, "实例目录", "服务器文件、存档与备份都保存在这个目录里。"), BorderLayout.NORTH);
        card.add(row, BorderLayout.CENTER);
        return card;
    }

    // ---------- 数据 ----------

    public void setJavas(List<JavaInfo> javas) {
        this.javas = javas == null ? List.of() : javas;
        javaCombo.removeAllItems();
        javaCombo.addItem("自动选择");
        for (JavaInfo j : this.javas) {
            javaCombo.addItem(j.label());
        }
        selectJavaOfInstance();
        infoJava.setText(javaText());
    }

    private void selectJavaOfInstance() {
        if (inst == null || javaCombo.getItemCount() == 0) {
            return;
        }
        int idx = 0;
        if (inst.javaPath != null && !inst.javaPath.isEmpty()) {
            for (int i = 0; i < javas.size(); i++) {
                if (JavaFinder.samePath(javas.get(i).path(), inst.javaPath)) {
                    idx = i + 1;
                    break;
                }
            }
        }
        if (idx >= javaCombo.getItemCount()) {
            idx = 0;
        }
        javaCombo.setSelectedIndex(idx);
    }

    private String javaText() {
        if (inst == null) {
            return "—";
        }
        if (inst.javaPath == null || inst.javaPath.isEmpty()) {
            return "自动选择";
        }
        for (JavaInfo j : javas) {
            if (JavaFinder.samePath(j.path(), inst.javaPath)) {
                return "Java " + j.major();
            }
        }
        return "待检测";
    }

    public void load(Instance inst) {
        this.inst = inst;
        Path propsFile = Paths.get(inst.dir).resolve("server.properties");
        Map<String, String> p = ServerProperties.load(propsFile);
        motdField.setText(p.getOrDefault("motd", "A Minecraft Server"));
        portField.setText(p.getOrDefault("server-port", "25565"));
        maxPlayersField.setText(p.getOrDefault("max-players", "20"));
        viewDistField.setText(p.getOrDefault("view-distance", "10"));
        simDistField.setText(p.getOrDefault("simulation-distance", "10"));
        gamemodeCombo.setSelectedIndex(indexOf(GAMEMODES, p.getOrDefault("gamemode", "survival"), 0));
        difficultyCombo.setSelectedIndex(indexOf(DIFFICULTIES, p.getOrDefault("difficulty", "easy"), 1));
        onlineBox.setSelected(!"false".equalsIgnoreCase(p.getOrDefault("online-mode", "true")));
        pvpBox.setSelected(!"false".equalsIgnoreCase(p.getOrDefault("pvp", "true")));
        whitelistBox.setSelected("true".equalsIgnoreCase(p.getOrDefault("white-list", "false")));
        memField.setText(String.valueOf(inst.maxMemMb));
        jvmArgsField.setText(inst.jvmArgs == null ? "" : inst.jvmArgs);
        autoRestartBox.setSelected(inst.autoRestart);
        dailyRestartBox.setSelected(inst.dailyRestartEnabled);
        dailyTimeField.setText(inst.dailyRestartTime == null || inst.dailyRestartTime.isBlank() ? "04:00" : inst.dailyRestartTime);
        backupHoursField.setText(String.valueOf(inst.backupIntervalHours));
        backupKeepField.setText(String.valueOf(inst.backupKeep));
        dirLabel.setText(inst.dir);
        selectJavaOfInstance();

        infoCore.setText(inst.coreType().label);
        infoVersion.setText(inst.mcVersion);
        infoPort.setText(p.getOrDefault("server-port", "25565"));
        infoJava.setText(javaText());
        updateIconPreview();

        if (!locked) {
            hintTimer.stop();
            hintLabel.setForeground(Theme.TEXT2);
            hintLabel.setText(" ");
        }
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        for (JComponent c : propInputs) {
            c.setEnabled(!locked);
        }
        for (JComponent c : launchInputs) {
            c.setEnabled(!locked);
        }
        saveBtn.setEnabled(!locked);
        deleteBtn.setEnabled(!locked);
        if (locked) {
            hintTimer.stop();
            hintLabel.setForeground(Theme.TEXT2);
            hintLabel.setText(LOCK_TEXT);
        } else if (LOCK_TEXT.equals(hintLabel.getText())) {
            hintLabel.setText(" ");
        }
    }

    private void save() {
        if (inst == null || locked) {
            return;
        }
        String bad = null;
        Integer port = parseRange(portField.getText(), 1, 65535);
        Integer maxPlayers = parseRange(maxPlayersField.getText(), 1, 2000);
        Integer viewDist = parseRange(viewDistField.getText(), 3, 32);
        Integer simDist = parseRange(simDistField.getText(), 3, 32);
        Integer mem = parseRange(memField.getText(), 256, 131072);
        String timeText = dailyTimeField.getText().trim();
        if (timeText.matches("\\d{1,2}:\\d{1,2}")) {
            String[] tp = timeText.split(":");
            timeText = String.format("%02d:%02d", Integer.parseInt(tp[0]), Integer.parseInt(tp[1]));
        }
        boolean timeOk = timeText.matches("([01]\\d|2[0-3]):[0-5]\\d");
        Integer backupHours = parseRange(backupHoursField.getText(), 0, 168);
        Integer backupKeep = parseRange(backupKeepField.getText(), 0, 100);
        if (port == null) {
            bad = "端口需要是 1–65535 的数字";
        } else if (maxPlayers == null) {
            bad = "最大玩家数需要是 1–2000 的数字";
        } else if (viewDist == null || simDist == null) {
            bad = "视野距离和模拟距离需要是 3–32 的数字";
        } else if (mem == null) {
            bad = "最大内存需要是 256–131072 的数字";
        } else if (dailyRestartBox.isSelected() && !timeOk) {
            bad = "定时重启时间需要是 HH:mm 格式，例如 04:30";
        } else if (backupHours == null) {
            bad = "备份间隔需要是 0–168 的数字（小时，0 为关闭）";
        } else if (backupKeep == null) {
            bad = "保留份数需要是 0–100 的数字（0 为不限）";
        }
        if (bad != null) {
            hintTimer.stop();
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText(bad);
            return;
        }
        try {
            LinkedHashMap<String, String> changes = new LinkedHashMap<>();
            changes.put("motd", motdField.getText().trim());
            changes.put("server-port", String.valueOf(port));
            changes.put("max-players", String.valueOf(maxPlayers));
            changes.put("gamemode", GAMEMODES[gamemodeCombo.getSelectedIndex()]);
            changes.put("difficulty", DIFFICULTIES[difficultyCombo.getSelectedIndex()]);
            changes.put("online-mode", onlineBox.isSelected() ? "true" : "false");
            changes.put("pvp", pvpBox.isSelected() ? "true" : "false");
            changes.put("white-list", whitelistBox.isSelected() ? "true" : "false");
            changes.put("view-distance", String.valueOf(viewDist));
            changes.put("simulation-distance", String.valueOf(simDist));
            ServerProperties.apply(Paths.get(inst.dir).resolve("server.properties"), changes, null);

            inst.maxMemMb = mem;
            inst.minMemMb = Math.min(inst.minMemMb, mem);
            inst.jvmArgs = jvmArgsField.getText().trim();
            inst.autoRestart = autoRestartBox.isSelected();
            inst.dailyRestartEnabled = dailyRestartBox.isSelected();
            inst.dailyRestartTime = timeOk ? timeText : "04:00";
            inst.backupIntervalHours = backupHours;
            inst.backupKeep = backupKeep;
            int ji = javaCombo.getSelectedIndex();
            inst.javaPath = ji <= 0 ? "" : javas.get(ji - 1).path().toString();
            host.saveInstance(inst);

            infoPort.setText(String.valueOf(port));
            infoJava.setText(javaText());
            flashHint("已保存", Theme.GREEN);
        } catch (Exception ex) {
            hintTimer.stop();
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText("保存失败：" + MainFrame.friendly(ex));
        }
    }

    private void flashHint(String text, Color color) {
        hintTimer.stop();
        hintLabel.setForeground(color);
        hintLabel.setText(text);
        hintTimer.restart();
    }

    private static Integer parseRange(String s, int min, int max) {
        try {
            int v = Integer.parseInt(s.trim());
            return (v >= min && v <= max) ? v : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static int indexOf(String[] values, String value, int def) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equalsIgnoreCase(value)) {
                return i;
            }
        }
        return def;
    }
}
