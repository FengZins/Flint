package mcs.ui;

import mcs.App;
import mcs.core.CoreInstaller;
import mcs.core.CoreType;
import mcs.core.Instance;
import mcs.core.JavaFinder;
import mcs.core.JavaInfo;
import mcs.core.JavaReq;
import mcs.core.ServerProperties;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 新建实例向导：① 选择核心 → ② 版本与目录 → ③ Java 与确认 → 安装。
 */
public class NewInstanceDialog extends JDialog {
    private static final int CONTENT_W = 672;

    private final MainFrame host;
    private final Consumer<Instance> onCreated;
    private List<JavaInfo> javas;

    private final Reveal reveal = new Reveal(new BorderLayout());
    private final Steps steps = new Steps();
    private final CardLayout deck = new CardLayout();
    private final JPanel deckPanel = new JPanel(deck);
    private final Reveal deckReveal = new Reveal(new BorderLayout());
    private final JLabel errorLabel = Ui.label(" ", 12, Font.PLAIN, Theme.RED);
    private final JButton prevBtn = Ui.ghost("上一步");
    private final JButton nextBtn = Ui.primary("下一步", Icons.Kind.PLAY);

    // 第 1 步
    private final JTextField nameField = new JTextField("我的服务器");
    private CoreType selectedCore = CoreType.PAPER;
    private final CoreGrid coreGrid = new CoreGrid(coreLabels(), coreIconImages(), 4, selectedCore.ordinal(), this::onCoreSelected);
    private final JLabel coreBlurb = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT3);

    // 第 2 步
    private final JComboBox<String> versionCombo = new JComboBox<>();
    private final JButton reloadVersionsBtn = Ui.ghost("刷新", Icons.Kind.RESTART);
    private final JTextField dirField = new JTextField();
    private final JButton browseBtn = Ui.outline("浏览…", Icons.Kind.FOLDER);

    // 第 3 步
    private final JComboBox<JavaInfo> javaCombo = new JComboBox<>();
    private final JButton downloadJavaBtn = Ui.ghost("下载 Java", Icons.Kind.DOWNLOAD);
    private final JLabel javaHint = Ui.label(" ", 12, Font.PLAIN, Theme.AMBER);
    private final JTextField memField = new JTextField(String.valueOf(App.settings().defaultMaxMemMb));
    private final JCheckBox eulaBox = Ui.checkBox("我已阅读并同意 Minecraft EULA");
    private final JLabel summaryIcon = new JLabel();
    private final JLabel summaryTitle = Ui.label(" ", 13, Font.PLAIN, Theme.INK);
    private final JLabel summarySub = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);

    // 第 4 步：安装进度
    private final JLabel statusLabel = Ui.label(" ", 13, Font.PLAIN, Theme.TEXT);
    private final SmoothBar progressBar = new SmoothBar();

    private int step = 1; // 1..3 对应 panel s0..s2，4 表示安装
    private boolean installing;
    private boolean installFailed;
    private Path pendingDir;

    private List<String> versions = List.of();
    private boolean updating;
    private boolean settingDir;
    private boolean dirTouched;
    private boolean loadingVersions;
    private int versionSeq;
    private String lastStatus = "";

    public NewInstanceDialog(MainFrame host, List<JavaInfo> javas, Consumer<Instance> onCreated) {
        super(host, "新建实例", true);
        this.host = host;
        this.javas = new ArrayList<>(javas == null ? List.of() : javas);
        this.onCreated = onCreated;

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setResizable(false);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                reveal.play(210, 0, 10);
            }

            @Override
            public void windowClosing(WindowEvent e) {
                if (!installing) {
                    dispose();
                }
            }
        });

        Ui.styleField(nameField);
        Ui.styleField(dirField);
        Ui.styleField(memField);
        Ui.styleCombo(versionCombo);
        Ui.styleCombo(javaCombo);
        nameField.setAlignmentX(Component.LEFT_ALIGNMENT);
        nameField.setMaximumSize(new Dimension(CONTENT_W, 36));
        nameField.setPreferredSize(new Dimension(CONTENT_W, 36));
        memField.setPreferredSize(new Dimension(160, 36));
        javaCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                setBorder(new EmptyBorder(5, 8, 5, 8));
                setFont(Theme.ui(13, Font.PLAIN));
                setText(value instanceof JavaInfo j ? j.label() : " ");
                setBackground(isSelected ? Theme.HOVER : Theme.BG);
                setForeground(Theme.TEXT);
                return this;
            }
        });

        // ---- 头部 ----
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(new EmptyBorder(18, 24, 10, 24));
        JLabel title = Ui.label("新建实例", 18, Font.BOLD, Theme.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        steps.setAlignmentX(Component.LEFT_ALIGNMENT);
        header.add(title);
        header.add(Box.createVerticalStrut(14));
        header.add(steps);

        // ---- 各步骤 ----
        deckPanel.setOpaque(false);
        deckPanel.setPreferredSize(new Dimension(CONTENT_W, 330));
        deckPanel.add(buildStep0(), "s0");
        deckPanel.add(buildStep1(), "s1");
        deckPanel.add(buildStep2(), "s2");
        deckPanel.add(buildStep3(), "s3");
        deckReveal.setBorder(new EmptyBorder(4, 24, 0, 24));
        deckReveal.add(deckPanel, BorderLayout.CENTER);

        // ---- 底部按钮 ----
        JPanel bottom = new JPanel();
        bottom.setOpaque(false);
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.setBorder(new EmptyBorder(6, 24, 18, 24));
        errorLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        bottom.add(errorLabel);
        bottom.add(Box.createVerticalStrut(8));
        JPanel navRow = new JPanel(new BorderLayout());
        navRow.setOpaque(false);
        navRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        navRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        navRow.add(prevBtn, BorderLayout.WEST);
        navRow.add(nextBtn, BorderLayout.EAST);
        bottom.add(navRow);

        reveal.add(header, BorderLayout.NORTH);
        reveal.add(deckReveal, BorderLayout.CENTER);
        reveal.add(bottom, BorderLayout.SOUTH);
        setContentPane(reveal);

        // ---- 监听 ----
        prevBtn.addActionListener(e -> onPrev());
        nextBtn.addActionListener(e -> onNext());
        attachListeners();

        dirField.setText(defaultDir(nameField.getText()));
        dirField.setCaretPosition(0);
        refreshJavaCombo(pickJava(JavaReq.required(latestVersionOrDefault())));
        loadVersions(selectedCore);
        goStep(0, false);

        pack();
        setLocationRelativeTo(host);
    }

    // ---------- 步骤面板 ----------

    private JPanel column() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        return p;
    }

    private JLabel label(String text) {
        JLabel l = Ui.label(text, 12, Font.PLAIN, Theme.TEXT2);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private JLabel hint(String text) {
        JLabel l = Ui.label(text, 12, Font.PLAIN, Theme.TEXT3);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private JPanel block(String labelText, Component field) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(CONTENT_W, 66));
        p.add(label(labelText), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    private JPanel buildStep0() {
        JPanel p = column();
        p.add(label("实例名称"));
        p.add(Box.createVerticalStrut(6));
        p.add(nameField);
        p.add(Box.createVerticalStrut(18));
        p.add(label("服务端类型"));
        p.add(Box.createVerticalStrut(6));
        coreGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        coreGrid.setMaximumSize(new Dimension(CONTENT_W, 88));
        p.add(coreGrid);
        p.add(Box.createVerticalStrut(8));
        coreBlurb.setAlignmentX(Component.LEFT_ALIGNMENT);
        coreBlurb.setText(selectedCore.blurb);
        p.add(coreBlurb);
        p.add(Box.createVerticalGlue());
        return p;
    }

    private JPanel buildStep1() {
        JPanel versionRow = new JPanel(new BorderLayout(8, 0));
        versionRow.setOpaque(false);
        versionRow.add(versionCombo, BorderLayout.CENTER);
        versionRow.add(reloadVersionsBtn, BorderLayout.EAST);

        JPanel dirRow = new JPanel(new BorderLayout(8, 0));
        dirRow.setOpaque(false);
        dirRow.add(dirField, BorderLayout.CENTER);
        dirRow.add(browseBtn, BorderLayout.EAST);

        JPanel p = column();
        p.add(block("游戏版本", versionRow));
        p.add(Box.createVerticalStrut(16));
        p.add(block("游戏目录", dirRow));
        p.add(Box.createVerticalStrut(8));
        p.add(hint("目录不存在时会自动创建；修改实例名称会同步更新目录。"));
        p.add(Box.createVerticalGlue());
        return p;
    }

    private JPanel buildStep2() {
        JPanel javaRow = new JPanel(new BorderLayout(8, 0));
        javaRow.setOpaque(false);
        javaRow.add(javaCombo, BorderLayout.CENTER);
        downloadJavaBtn.setVisible(false);
        javaRow.add(downloadJavaBtn, BorderLayout.EAST);

        JPanel memBlock = new JPanel(new BorderLayout(0, 6));
        memBlock.setOpaque(false);
        memBlock.setAlignmentX(Component.LEFT_ALIGNMENT);
        memBlock.setMaximumSize(new Dimension(170, 66));
        memBlock.add(label("最大内存 (MB)"), BorderLayout.NORTH);
        memBlock.add(memField, BorderLayout.CENTER);

        Ui.Card summary = new Ui.Card(new BorderLayout(12, 0));
        summary.setBorder(new EmptyBorder(10, 12, 10, 12));
        summary.setAlignmentX(Component.LEFT_ALIGNMENT);
        summary.setMaximumSize(new Dimension(CONTENT_W, 62));
        summary.add(summaryIcon, BorderLayout.WEST);
        JPanel st = new JPanel();
        st.setOpaque(false);
        st.setLayout(new BoxLayout(st, BoxLayout.Y_AXIS));
        summaryTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        summarySub.setAlignmentX(Component.LEFT_ALIGNMENT);
        st.add(summaryTitle);
        st.add(Box.createVerticalStrut(3));
        st.add(summarySub);
        summary.add(st, BorderLayout.CENTER);

        JPanel p = column();
        p.add(block("Java 运行时", javaRow));
        p.add(Box.createVerticalStrut(4));
        javaHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(javaHint);
        p.add(Box.createVerticalStrut(8));
        p.add(memBlock);
        p.add(Box.createVerticalStrut(10));
        eulaBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.add(eulaBox);
        p.add(Box.createVerticalStrut(12));
        p.add(summary);
        p.add(Box.createVerticalGlue());
        return p;
    }

    private JPanel buildStep3() {
        JPanel p = column();
        p.add(Box.createVerticalStrut(54));
        statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        statusLabel.setFont(Theme.ui(13, Font.PLAIN));
        p.add(statusLabel);
        p.add(Box.createVerticalStrut(14));
        progressBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        progressBar.setPreferredSize(new Dimension(CONTENT_W, 7));
        progressBar.setMaximumSize(new Dimension(CONTENT_W, 7));
        progressBar.setMinimumSize(new Dimension(CONTENT_W, 7));
        p.add(progressBar);
        p.add(Box.createVerticalStrut(12));
        p.add(hint("核心文件会下载到实例目录，完成后自动进入实例。"));
        p.add(Box.createVerticalGlue());
        return p;
    }

    // ---------- 步骤指示灯 ----------

    private static class Steps extends JComponent {
        private final String[] labels = {"选择核心", "版本与目录", "Java 与确认"};
        private int cur;
        private float position;
        private Anim.Animator anim;

        Steps() {
            setFont(Theme.ui(12, Font.PLAIN));
            setPreferredSize(new Dimension(CONTENT_W, 28));
            setMaximumSize(new Dimension(CONTENT_W, 28));
        }

        void setCurrent(int c) {
            if (cur == c) {
                return;
            }
            cur = c;
            if (anim != null) {
                anim.cancel();
            }
            float from = position;
            anim = Anim.animate(210, Anim.STANDARD, p -> {
                position = (float) (from + (c - from) * p);
                repaint();
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int cy = getHeight() / 2;
            int x = 0;
            int d = 20;
            for (int i = 0; i < labels.length; i++) {
                float active = (float) Math.max(0, 1 - Math.abs(position - i));
                float done = Math.max(0, Math.min(1, position - i));
                Color circle = mix(new Color(0xf4f4f5), new Color(0xe4e4e7), done);
                circle = mix(circle, Theme.INK, active);
                float size = d - 2f + active * 2f;
                g2.setColor(circle);
                g2.fill(new java.awt.geom.Ellipse2D.Float(x + (d - size) / 2f, cy - size / 2f, size, size));
                Color number = mix(Theme.TEXT3, Theme.TEXT, done);
                number = mix(number, Color.WHITE, active);
                g2.setColor(number);
                g2.setFont(Theme.ui(11, Font.PLAIN));
                FontMetrics nfm = g2.getFontMetrics();
                String num = String.valueOf(i + 1);
                g2.drawString(num, x + (d - nfm.stringWidth(num)) / 2f, cy + nfm.getAscent() / 2f - 1f);
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                Color label = mix(Theme.TEXT3, Theme.TEXT2, done);
                g2.setColor(mix(label, Theme.INK, active));
                int tx = x + d + 7;
                g2.drawString(labels[i], tx, cy + fm.getAscent() / 2f - 1f);
                int end = tx + fm.stringWidth(labels[i]);
                if (i < labels.length - 1) {
                    float fill = Math.max(0, Math.min(1, position - i));
                    int ls = end + 12;
                    int le = ls + 26;
                    g2.setStroke(new BasicStroke(1.2f));
                    g2.setColor(new Color(0xe4e4e7));
                    g2.drawLine(ls, cy, le, cy);
                    if (fill > 0) {
                        g2.setColor(Theme.INK);
                        g2.drawLine(ls, cy, Math.round(ls + (le - ls) * fill), cy);
                    }
                    x = le + 12;
                }
            }
            g2.dispose();
        }

        private static Color mix(Color a, Color b, float t) {
            float p = Math.max(0, Math.min(1, t));
            return new Color(
                    Math.round(a.getRed() + (b.getRed() - a.getRed()) * p),
                    Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * p),
                    Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * p));
        }
    }

    // ---------- 步骤切换与校验 ----------

    private void goStep(int target) {
        goStep(target, true);
    }

    private void goStep(int target, boolean animate) {
        int dir = target >= step ? 1 : -1;
        step = target + 1; // 1..3
        steps.setCurrent(target);
        deck.show(deckPanel, "s" + target);
        errorLabel.setText(" ");
        prevBtn.setText("上一步");
        prevBtn.setVisible(target > 0);
        prevBtn.setEnabled(true);
        nextBtn.setVisible(true);
        nextBtn.setEnabled(true);
        if (target == 2) {
            nextBtn.setText("创建并安装");
            Ui.setButtonIcon(nextBtn, Icons.Kind.PLUS, Color.WHITE, new Color(0xa1a1aa));
        } else {
            nextBtn.setText("下一步");
            Ui.setButtonIcon(nextBtn, Icons.Kind.PLAY, Color.WHITE, new Color(0xa1a1aa));
        }
        if (target == 1 && versions.isEmpty() && !loadingVersions) {
            loadVersions(selectedCore);
        }
        if (target == 2) {
            applyVersionToJava();
            renderSummary();
        }
        if (animate) {
            deckReveal.play(200, dir * 14, 0);
        }
    }

    private void onNext() {
        if (installing) {
            return;
        }
        errorLabel.setText(" ");
        if (step == 4) {
            if (installFailed) {
                startInstall();
            }
            return;
        }
        if (step == 1) {
            if (nameField.getText().trim().isEmpty()) {
                fail("给实例起个名字。");
                return;
            }
            goStep(1);
        } else if (step == 2) {
            String version = selectedVersion();
            if (version == null) {
                fail(loadingVersions ? "版本列表还在加载，稍等一下。"
                        : (versions.isEmpty() ? "版本列表获取失败，点「刷新」重试。" : "请选择游戏版本。"));
                return;
            }
            String dirText = dirField.getText().trim();
            if (dirText.isEmpty()) {
                fail("请选择游戏目录。");
                return;
            }
            try {
                pendingDir = Paths.get(dirText).toAbsolutePath().normalize();
            } catch (Exception ex) {
                fail("目录路径无效。");
                return;
            }
            if (Files.exists(pendingDir) && !Files.isDirectory(pendingDir)) {
                fail("目标路径不是目录：" + pendingDir);
                return;
            }
            goStep(2);
        } else if (step == 3) {
            if (installFailed) {
                startInstall();
                return;
            }
            Integer mem = null;
            try {
                mem = Integer.parseInt(memField.getText().trim());
            } catch (Exception ignored) {
            }
            if (mem == null || mem < 256 || mem > 131072) {
                fail("最大内存需要是 256–131072 的数字（MB）。");
                return;
            }
            if (!eulaBox.isSelected()) {
                fail("需要先同意 Minecraft EULA 才能开服。");
                return;
            }
            String version = selectedVersion();
            int req = version == null ? 21 : JavaReq.required(version);
            JavaInfo java = (JavaInfo) javaCombo.getSelectedItem();
            if (java == null || java.major() < req) {
                fail("此版本需要 Java " + req + " 或更高"
                        + (java == null ? "，请先点击右侧按钮下载。" : "，当前选择的是 Java " + java.major() + "。"));
                return;
            }
            startInstall();
        }
    }

    private void onPrev() {
        if (installing) {
            return;
        }
        if (step == 4) {
            installFailed = false;
            goStep(2);
            return;
        }
        if (step > 1) {
            goStep(step - 2);
        }
    }

    private void fail(String message) {
        errorLabel.setText(message);
    }

    // ---------- 表单监听 ----------

    private void attachListeners() {
        nameField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                syncDir();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                syncDir();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                syncDir();
            }

            private void syncDir() {
                if (!dirTouched && !settingDir) {
                    settingDir = true;
                    dirField.setText(defaultDir(nameField.getText()));
                    dirField.setCaretPosition(0);
                    settingDir = false;
                }
            }
        });
        dirField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                if (!settingDir) dirTouched = true;
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                if (!settingDir) dirTouched = true;
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        browseBtn.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            fc.setDialogTitle("选择服务器目录");
            Path cur = Paths.get(dirField.getText().trim().isEmpty() ? defaultDir(nameField.getText()) : dirField.getText().trim());
            if (Files.isDirectory(cur)) {
                fc.setCurrentDirectory(cur.toFile());
            }
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && fc.getSelectedFile() != null) {
                dirTouched = true;
                dirField.setText(fc.getSelectedFile().toPath().toAbsolutePath().toString());
                dirField.setCaretPosition(0);
            }
        });
        versionCombo.addActionListener(e -> {
            if (!updating && step == 3) {
                applyVersionToJava();
                renderSummary();
            }
        });
        reloadVersionsBtn.addActionListener(e -> {
            if (!installing) {
                loadVersions(selectedCore);
            }
        });
        javaCombo.addActionListener(e -> {
            if (!updating) {
                updateJavaHint(currentRequired());
                renderSummary();
            }
        });
        downloadJavaBtn.addActionListener(e -> downloadJava());
        eulaBox.addActionListener(e -> {
            if (eulaBox.isSelected()) {
                errorLabel.setText(" ");
            }
        });
    }

    private static String[] coreLabels() {
        CoreType[] types = CoreType.values();
        String[] labels = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            labels[i] = types[i].label;
        }
        return labels;
    }

    private static BufferedImage[] coreIconImages() {
        CoreType[] types = CoreType.values();
        BufferedImage[] out = new BufferedImage[types.length];
        for (int i = 0; i < types.length; i++) {
            out[i] = McIcons.image(types[i]);
        }
        return out;
    }

    private void onCoreSelected(int idx) {
        if (installing || step > 2) {
            return;
        }
        selectedCore = CoreType.values()[idx];
        coreBlurb.setText(selectedCore.blurb);
        loadVersions(selectedCore);
    }

    // ---------- 版本 ----------

    private String latestVersionOrDefault() {
        return versions.isEmpty() ? "26.4.1" : versions.get(0);
    }

    private void loadVersions(CoreType type) {
        int seq = ++versionSeq;
        loadingVersions = true;
        reloadVersionsBtn.setText("刷新");
        updating = true;
        versionCombo.removeAllItems();
        versionCombo.addItem("加载中…");
        versionCombo.setSelectedIndex(0);
        updating = false;
        versionCombo.setEnabled(false);
        if (step == 2) {
            errorLabel.setText(" ");
        }
        new Thread(() -> {
            try {
                List<String> v = CoreInstaller.fetchVersions(type);
                SwingUtilities.invokeLater(() -> {
                    if (seq != versionSeq) {
                        return;
                    }
                    loadingVersions = false;
                    versions = v;
                    updating = true;
                    versionCombo.removeAllItems();
                    for (String s : v) {
                        versionCombo.addItem(s);
                    }
                    if (!v.isEmpty()) {
                        versionCombo.setSelectedIndex(0);
                    }
                    updating = false;
                    versionCombo.setEnabled(!installing && !v.isEmpty());
                    reloadVersionsBtn.setText("刷新");
                    if (step == 3) {
                        applyVersionToJava();
                        renderSummary();
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    if (seq != versionSeq) {
                        return;
                    }
                    loadingVersions = false;
                    versions = List.of();
                    updating = true;
                    versionCombo.removeAllItems();
                    versionCombo.addItem("获取失败");
                    versionCombo.setSelectedIndex(0);
                    updating = false;
                    versionCombo.setEnabled(false);
                    reloadVersionsBtn.setText("重试");
                    if (step == 2) {
                        errorLabel.setText("获取 " + type.label + " 版本列表失败：" + MainFrame.friendly(ex));
                    }
                });
            }
        }, "mcs-versions").start();
    }

    private String selectedVersion() {
        Object o = versionCombo.getSelectedItem();
        String s = o == null ? null : o.toString();
        return versions.contains(s) ? s : null;
    }

    private int currentRequired() {
        String v = selectedVersion();
        return v == null ? JavaReq.required(latestVersionOrDefault()) : JavaReq.required(v);
    }

    private void applyVersionToJava() {
        int req = currentRequired();
        JavaInfo pick = pickJava(req);
        if (pick != null) {
            updating = true;
            javaCombo.setSelectedItem(pick);
            updating = false;
        }
        updateJavaHint(req);
    }

    // ---------- Java ----------

    private JavaInfo pickJava(int req) {
        JavaInfo best = null;
        for (JavaInfo j : javas) {
            if (j.major() >= req && (best == null || j.major() < best.major())) {
                best = j;
            }
        }
        if (best == null && !javas.isEmpty()) {
            best = javas.get(0);
        }
        return best;
    }

    private void refreshJavaCombo(JavaInfo select) {
        updating = true;
        javaCombo.removeAllItems();
        for (JavaInfo j : javas) {
            javaCombo.addItem(j);
        }
        if (select != null) {
            javaCombo.setSelectedItem(select);
        }
        updating = false;
    }

    private void updateJavaHint(int req) {
        JavaInfo sel = (JavaInfo) javaCombo.getSelectedItem();
        boolean ok = sel != null && sel.major() >= req;
        if (ok) {
            javaHint.setText(" ");
            downloadJavaBtn.setVisible(false);
        } else {
            javaHint.setText(sel == null
                    ? "未检测到 Java，需要 Java " + req + " 或更高。"
                    : "此版本需要 Java " + req + " 或更高，当前选择的是 Java " + sel.major() + "。");
            downloadJavaBtn.setText("下载 Java " + req);
            downloadJavaBtn.setVisible(true);
        }
        javaCombo.setEnabled(!installing && !javas.isEmpty());
    }

    private void renderSummary() {
        if (selectedCore == null) {
            return;
        }
        summaryIcon.setIcon(new javax.swing.ImageIcon(McIcons.scaled(selectedCore, 32)));
        String v = selectedVersion();
        JavaInfo j = (JavaInfo) javaCombo.getSelectedItem();
        summaryTitle.setText(selectedCore.label + " " + (v == null ? "…" : v) + (j == null ? "" : " · Java " + j.major()));
        String dir = pendingDir != null ? pendingDir.toString() : dirField.getText().trim();
        summarySub.setText("安装到 " + dir);
    }

    private void downloadJava() {
        int req = currentRequired();
        downloadJavaBtn.setEnabled(false);
        javaHint.setText("正在准备下载 Java " + req + "…");
        JavaInfo info = TaskDialog.run(this, "下载 Java " + req, "正在下载 Java " + req + "（约 200 MB）…",
                p -> JavaFinder.download(req, p));
        downloadJavaBtn.setEnabled(true);
        if (info == null) {
            updateJavaHint(req);
            return;
        }
        List<JavaInfo> merged = new ArrayList<>(javas);
        merged.removeIf(j -> JavaFinder.samePath(j.path(), info.path().toString()));
        merged.add(info);
        merged.sort((a, b) -> {
            if (a.major() != b.major()) return Integer.compare(b.major(), a.major());
            return a.label().compareToIgnoreCase(b.label());
        });
        javas = merged;
        host.setJavas(merged);
        refreshJavaCombo(info);
        updateJavaHint(currentRequired());
        renderSummary();
    }

    // ---------- 安装 ----------

    private void startInstall() {
        if (installing) {
            return;
        }
        final String version = selectedVersion();
        Integer mem = null;
        try {
            mem = Integer.parseInt(memField.getText().trim());
        } catch (Exception ignored) {
        }
        final JavaInfo java = (JavaInfo) javaCombo.getSelectedItem();
        if (version == null || mem == null || java == null || pendingDir == null) {
            goStep(2);
            return;
        }
        if (Files.isRegularFile(pendingDir.resolve("server.jar"))) {
            if (!Ui.confirm(this, "覆盖确认", "目录里已经有 server.jar，继续会覆盖它。\n" + pendingDir + "\n\n继续吗？", "继续", "取消")) {
                return;
            }
        }
        final int memMb = mem;
        final CoreType core = selectedCore;
        final Path dir = pendingDir;
        final String name = nameField.getText().trim();

        installing = true;
        installFailed = false;
        step = 4;
        steps.setCurrent(2);
        deck.show(deckPanel, "s3");
        errorLabel.setText(" ");
        prevBtn.setVisible(false);
        nextBtn.setVisible(false);
        pendingDir = dir;
        lastStatus = "准备中…";
        progressBar.setIndeterminate(true);
        progressBar.setValue(0);
        statusLabel.setForeground(Theme.TEXT);
        statusLabel.setText("准备中…");
        deckReveal.play(200, 14, 0);

        new Thread(() -> {
            try {
                CoreInstaller.install(core, version, dir, java.path(), (status, done, total) -> {
                    lastStatus = status == null ? lastStatus : status;
                    String s = lastStatus;
                    SwingUtilities.invokeLater(() -> {
                        if (installing) {
                            setProgress(s, done, total);
                        }
                    });
                });

                LinkedHashMap<String, String> defaults = new LinkedHashMap<>();
                defaults.put("motd", name);
                defaults.put("server-port", "25565");
                defaults.put("max-players", "20");
                defaults.put("online-mode", "true");
                ServerProperties.apply(dir.resolve("server.properties"), Map.of(), defaults);
                Files.writeString(dir.resolve("eula.txt"), "eula=true\n", StandardCharsets.UTF_8);

                Instance inst = new Instance();
                inst.id = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
                inst.name = name;
                inst.dir = dir.toString();
                inst.core = core.name();
                inst.mcVersion = version;
                inst.javaPath = java.path().toString();
                inst.minMemMb = Math.min(512, memMb);
                inst.maxMemMb = memMb;
                inst.jvmArgs = "";
                inst.autoRestart = App.settings().defaultAutoRestart;
                inst.createdAt = System.currentTimeMillis();

                SwingUtilities.invokeLater(() -> {
                    host.storeAdd(inst);
                    installing = false;
                    dispose();
                    onCreated.accept(inst);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    installing = false;
                    installFailed = true;
                    errorLabel.setText("安装失败：" + MainFrame.friendly(ex));
                    prevBtn.setText("上一步");
                    prevBtn.setVisible(true);
                    prevBtn.setEnabled(true);
                    nextBtn.setText("重试");
                    Ui.setButtonIcon(nextBtn, Icons.Kind.RESTART, Color.WHITE, new Color(0xa1a1aa));
                    nextBtn.setVisible(true);
                    nextBtn.setEnabled(true);
                });
            }
        }, "mcs-install").start();
    }

    private void setProgress(String status, long done, long total) {
        String text = status == null ? "" : status;
        if (text.length() > 44) {
            text = text.substring(0, 44) + "…";
        }
        if (total > 0) {
            int pct = (int) Math.min(100, done * 100 / total);
            if (progressBar.isIndeterminate()) {
                progressBar.setIndeterminate(false);
                progressBar.setValue(0);
            }
            progressBar.animateTo(pct);
            statusLabel.setText(text + "  " + pct + "%");
        } else {
            if (!progressBar.isIndeterminate()) {
                progressBar.setIndeterminate(true);
            }
            statusLabel.setText(text);
        }
    }

    private static String defaultDir(String name) {
        String safe = name == null ? "" : name.trim().replaceAll("[\\\\/:*?\"<>|]", "");
        if (safe.isEmpty()) {
            safe = "server";
        }
        if (safe.length() > 40) {
            safe = safe.substring(0, 40);
        }
        return App.serversDir().resolve(safe).toAbsolutePath().toString();
    }
}
