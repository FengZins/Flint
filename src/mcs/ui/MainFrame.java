package mcs.ui;

import mcs.App;
import mcs.core.Instance;
import mcs.core.InstanceStore;
import mcs.core.JavaFinder;
import mcs.core.JavaInfo;
import mcs.core.BackupService;
import mcs.core.JavaReq;
import mcs.core.ModpackInstaller;
import mcs.core.ServerProcess;
import mcs.core.ServerProperties;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class MainFrame extends JFrame {
    private final InstanceStore store = App.store();
    private final Map<String, ServerProcess> sessions = new HashMap<>();
    private final Set<String> restartPending = new HashSet<>();
    private final Set<String> userStopping = new HashSet<>();
    private final Map<String, Deque<Long>> autoRestartTimes = new HashMap<>();
    private final Map<String, String> lastDailyRestart = new HashMap<>();
    private final Map<String, Long> lastAutoBackup = new HashMap<>();
    private volatile List<JavaInfo> javas = List.of();

    private final CardLayout rootCards = new CardLayout();
    private final CrossFade root = new CrossFade(rootCards);
    private final HomePanel homePanel = new HomePanel(this);
    private final Reveal homeReveal = new Reveal(new BorderLayout());
    private final Reveal mainReveal = new Reveal(new BorderLayout());
    private final GlobalSettingsPanel globalSettingsPanel = new GlobalSettingsPanel(this);
    private final AboutPanel aboutPanel = new AboutPanel(this);
    private final Reveal settingsReveal = new Reveal(new BorderLayout());
    private final Reveal aboutReveal = new Reveal(new BorderLayout());

    // 顶栏
    private final Ui.NavTab navHomeTab = new Ui.NavTab("主页", () -> showView("home"));
    private final Ui.NavTab navSettingsTab = new Ui.NavTab("设置", () -> showView("settings"));
    private final Ui.NavTab navAboutTab = new Ui.NavTab("关于", () -> showView("about"));
    private final NavBar navBar = new NavBar();

    // 实例页头部
    private final JLabel backLink = new JLabel("← 主页");
    private final JLabel titleLabel = new JLabel(" ");
    private final JLabel metaLabel = new JLabel(" ");
    private final StatusPill statusPill = new StatusPill();
    private final JButton openDirBtn = Ui.ghost("打开目录", Icons.Kind.FOLDER);
    private final JButton restartBtn = Ui.outline("重启", Icons.Kind.RESTART);
    private final JButton mainBtn = Ui.primary("启动", Icons.Kind.PLAY);
    private JPanel headerRight;

    private final Ui.TabButton consoleTab = new Ui.TabButton("控制台", Icons.Kind.TERMINAL, true, () -> switchTab(0));
    private final Ui.TabButton playersTab = new Ui.TabButton("玩家", Icons.Kind.USER, false, () -> switchTab(1));
    private final Ui.TabButton settingsTab = new Ui.TabButton("配置", Icons.Kind.SLIDERS, false, () -> switchTab(2));
    private final Ui.TabButton backupTab = new Ui.TabButton("备份", Icons.Kind.BACKUP, false, () -> switchTab(3));
    private final Ui.TabButton contentTab = new Ui.TabButton("插件", Icons.Kind.PLUG, false, () -> switchTab(4));
    private final Ui.TabButton tunnelTab = new Ui.TabButton("穿透", Icons.Kind.WORLD, false, () -> switchTab(5));
    private final Ui.TabButton[] tabs = {consoleTab, playersTab, settingsTab, backupTab, contentTab, tunnelTab};
    private final TabBar tabBar = new TabBar();
    private final CardLayout tabCards = new CardLayout();
    private final CrossFade tabPanel = new CrossFade(tabCards);
    private final ConsolePanel consolePanel = new ConsolePanel(this::sendFromConsole);
    private final PlayersPanel playersPanel = new PlayersPanel(this);
    private final SettingsPanel settingsPanel = new SettingsPanel(this);
    private final BackupPanel backupPanel = new BackupPanel(this);
    private final ContentPanel contentPanel = new ContentPanel(this);
    private final TunnelPanel tunnelPanel = new TunnelPanel(this);

    private String view = "home";
    private Instance current;
    private int activeTab = 0;

    public MainFrame() {
        super(App.NAME);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1000, 640));
        setSize(1180, 750);
        setLocationRelativeTo(null);
        setIconImage(Brand.scaledIcon(128));

        // ---------- 顶栏 ----------
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(Theme.BG);
        topBar.setBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.HAIRLINE));

        JPanel logoWrap = new JPanel(new GridBagLayout());
        logoWrap.setBackground(Theme.BG);
        logoWrap.setBorder(new EmptyBorder(0, 36, 0, 34));
        JLabel logo = new JLabel(new ImageIcon(Brand.scaledLogo(26)));
        logo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        logo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                showView("home");
            }
        });
        logoWrap.add(logo);
        topBar.add(logoWrap, BorderLayout.WEST);
        topBar.add(navBar, BorderLayout.CENTER);

        JPanel topRight = new JPanel(new GridBagLayout());
        topRight.setBackground(Theme.BG);
        topRight.setBorder(new EmptyBorder(0, 16, 0, 36));
        JButton topNewBtn = Ui.primary("新建实例", Icons.Kind.PLUS);
        topNewBtn.addActionListener(e -> openNewInstance());
        topRight.add(topNewBtn);
        topBar.add(topRight, BorderLayout.EAST);

        // ---------- 实例页 ----------
        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(Theme.BG);
        content.add(buildHeader(), BorderLayout.NORTH);
        tabPanel.setBackground(Theme.BG);
        tabPanel.add(consolePanel, "console");
        tabPanel.add(playersPanel, "players");
        tabPanel.add(settingsPanel, "settings");
        tabPanel.add(backupPanel, "backup");
        tabPanel.add(contentPanel, "content");
        tabPanel.add(tunnelPanel, "tunnel");
        mainReveal.add(tabPanel, BorderLayout.CENTER);
        content.add(mainReveal, BorderLayout.CENTER);

        // ---------- 根视图 ----------
        homeReveal.add(homePanel, BorderLayout.CENTER);
        settingsReveal.add(globalSettingsPanel, BorderLayout.CENTER);
        aboutReveal.add(aboutPanel, BorderLayout.CENTER);
        root.add(homeReveal, "home");
        root.add(content, "main");
        root.add(settingsReveal, "settings");
        root.add(aboutReveal, "about");

        JPanel all = new JPanel(new BorderLayout());
        all.setBackground(Theme.BG);
        all.add(topBar, BorderLayout.NORTH);
        all.add(root, BorderLayout.CENTER);
        setContentPane(all);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                homeReveal.play(240, 0, 10);
            }

            @Override
            public void windowClosing(WindowEvent e) {
                exitApp();
            }
        });

        Timer ticker = new Timer(1000, e -> {
            if (current != null) {
                ServerProcess proc = sessions.get(current.id);
                if (proc != null && proc.state() == ServerProcess.State.RUNNING) {
                    statusPill.update(proc.state(), proc);
                }
            }
        });
        ticker.start();

        Timer pulse = new Timer(Anim.frameInterval(), e -> {
            if (current == null) {
                return;
            }
            ServerProcess proc = sessions.get(current.id);
            if (proc != null && proc.state() != ServerProcess.State.STOPPED) {
                statusPill.repaint();
            }
        });
        pulse.setCoalesce(true);
        pulse.start();

        Timer scheduleTimer = new Timer(20_000, e -> checkSchedules());
        scheduleTimer.setInitialDelay(8_000);
        scheduleTimer.start();

        navBar.moveTo(0, false);
        refreshJavaListAsync();
    }

    // ---------- 实例页头部 ----------

    private JComponent buildHeader() {
        JPanel top = new JPanel();
        top.setBackground(Theme.BG);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel head = new JPanel(new BorderLayout(16, 0));
        head.setOpaque(false);
        head.setBorder(new EmptyBorder(20, 40, 12, 40));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));

        backLink.setFont(Theme.ui(12, Font.PLAIN));
        backLink.setForeground(Theme.TEXT2);
        backLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        backLink.setAlignmentX(Component.LEFT_ALIGNMENT);
        backLink.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                showView("home");
            }

            @Override
            public void mouseEntered(MouseEvent e) {
                backLink.setForeground(Theme.INK);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                backLink.setForeground(Theme.TEXT2);
            }
        });

        titleLabel.setFont(Theme.ui(20, Font.BOLD));
        titleLabel.setForeground(Theme.INK);
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        metaLabel.setFont(Theme.ui(12, Font.PLAIN));
        metaLabel.setForeground(Theme.TEXT2);
        statusPill.setFont(Theme.ui(12, Font.PLAIN));

        JPanel metaRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        metaRow.setOpaque(false);
        metaRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        metaRow.add(metaLabel);
        metaRow.add(Box.createHorizontalStrut(20));
        metaRow.add(statusPill);

        left.add(backLink);
        left.add(Box.createVerticalStrut(10));
        left.add(titleLabel);
        left.add(Box.createVerticalStrut(7));
        left.add(metaRow);
        head.add(left, BorderLayout.CENTER);

        openDirBtn.addActionListener(e -> {
            if (current != null) openDir(current);
        });
        restartBtn.addActionListener(e -> onRestart());
        mainBtn.addActionListener(e -> onMainButton());
        restartBtn.setVisible(false);

        headerRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        headerRight.setOpaque(false);
        headerRight.add(openDirBtn);
        headerRight.add(restartBtn);
        headerRight.add(mainBtn);
        JPanel rightWrap = new JPanel(new GridBagLayout());
        rightWrap.setOpaque(false);
        rightWrap.add(headerRight);
        head.add(rightWrap, BorderLayout.EAST);

        JPanel tabWrap = new JPanel(new BorderLayout());
        tabWrap.setOpaque(false);
        tabWrap.setBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.HAIRLINE));
        tabWrap.add(tabBar, BorderLayout.CENTER);

        top.add(head);
        top.add(tabWrap);
        return top;
    }

    // ---------- 视图切换 ----------

    private void showView(String v) {
        if (v.equals(view)) {
            if ("home".equals(v)) {
                homePanel.refresh();
            } else if ("settings".equals(v)) {
                globalSettingsPanel.load();
            }
            return;
        }
        root.capture();
        int direction = "home".equals(v) ? -1 : 1;
        view = v;
        current = null;
        rootCards.show(root, v);
        navBar.moveTo("settings".equals(v) ? 1 : ("about".equals(v) ? 2 : 0), true);
        if ("home".equals(v)) {
            homePanel.refresh();
        } else if ("settings".equals(v)) {
            globalSettingsPanel.load();
        }
        root.transition(210, direction * 14, 0);
    }

    private void selectInstance(Instance inst) {
        if (inst == null) {
            showView("home");
            return;
        }
        Instance prev = current;
        boolean switching = !"instance".equals(view) || prev == null || !prev.id.equals(inst.id);
        if (switching) {
            root.capture();
        }
        current = inst;
        view = "instance";
        rootCards.show(root, "main");
        navBar.moveTo(0, true);
        ServerProcess proc = session(inst);
        consolePanel.setInstance(proc);
        playersPanel.load(inst);
        settingsPanel.load(inst);
        backupPanel.load(inst);
        contentPanel.setInstance(inst);
        tunnelPanel.load(inst);
        contentTab.setText(inst.coreType().supportsMods() ? "模组" : "插件");
        refreshHeader();
        updateTabs();
        tabCards.show(tabPanel, tabName(activeTab));
        if (switching) {
            root.transition(210, 14, 0);
        }
        SwingUtilities.invokeLater(() -> tabBar.moveTo(activeTab, false));
    }

    private String tabName(int idx) {
        switch (idx) {
            case 1:
                return "players";
            case 2:
                return "settings";
            case 3:
                return "backup";
            case 4:
                return "content";
            case 5:
                return "tunnel";
            default:
                return "console";
        }
    }

    private void switchTab(int idx) {
        if (idx == activeTab || current == null) {
            return;
        }
        tabPanel.capture();
        int previous = activeTab;
        activeTab = idx;
        updateTabs();
        tabCards.show(tabPanel, tabName(idx));
        if (idx == 2) {
            settingsPanel.load(current);
        }
        if (idx == 1) {
            ServerProcess p = sessions.get(current.id);
            playersPanel.setActive(p != null && p.isActive());
        }
        tabBar.moveTo(idx, true);
        tabPanel.transition(190, idx > previous ? 12 : -12, 0);
    }

    private void updateTabs() {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setActive(i == activeTab);
        }
    }

    private void refreshHeader() {
        Instance inst = current;
        if (inst == null) {
            return;
        }
        ServerProcess proc = sessions.get(inst.id);
        ServerProcess.State st = proc == null ? ServerProcess.State.STOPPED : proc.state();
        titleLabel.setText(inst.name);
        String port = "25565";
        try {
            port = ServerProperties.load(Paths.get(inst.dir).resolve("server.properties")).getOrDefault("server-port", "25565");
        } catch (Exception ignored) {
        }
        metaLabel.setText(inst.coreType().label + " " + inst.mcVersion + " · 端口 " + port + " · " + javaSummary(inst));
        statusPill.update(st, proc);
        String btnText = switch (st) {
            case STOPPED -> "启动";
            case STOPPING -> "停止中…";
            default -> "停止";
        };
        if (!btnText.equals(mainBtn.getText())) {
            mainBtn.setText(btnText);
            Icons.Kind kind = st == ServerProcess.State.STOPPED ? Icons.Kind.PLAY : Icons.Kind.STOP;
            Ui.setButtonIcon(mainBtn, kind, Color.WHITE, new Color(0xa1a1aa));
        }
        mainBtn.setEnabled(st != ServerProcess.State.STOPPING);
        boolean canRestart = st == ServerProcess.State.STARTING || st == ServerProcess.State.RUNNING;
        restartBtn.setVisible(canRestart);
        restartBtn.setEnabled(canRestart);
        consolePanel.setActive(proc != null && proc.isActive());
        playersPanel.setActive(proc != null && proc.isActive());
        settingsPanel.setLocked(st != ServerProcess.State.STOPPED);
        backupPanel.setLocked(st != ServerProcess.State.STOPPED);
        headerRight.revalidate();
    }

    String javaSummary(Instance inst) {
        if (inst.javaPath != null && !inst.javaPath.isEmpty()) {
            for (JavaInfo j : javas) {
                if (JavaFinder.samePath(j.path(), inst.javaPath)) {
                    return "Java " + j.major();
                }
            }
            return "Java 待检测";
        }
        return "Java 自动";
    }

    // ---------- 进程 ----------

    private ServerProcess session(Instance inst) {
        return sessions.computeIfAbsent(inst.id, id -> {
            ServerProcess p = new ServerProcess();
            p.addListener(new ServerProcess.Listener() {
                @Override
                public void onLine(ServerProcess.LogLine line) {
                    SwingUtilities.invokeLater(() -> {
                        if (current != null && current.id.equals(id)) {
                            consolePanel.append(line);
                        }
                    });
                }

                @Override
                public void onState(ServerProcess.State state, int exitCode) {
                    SwingUtilities.invokeLater(() -> onProcessState(id, state, exitCode));
                }
            });
            return p;
        });
    }

    private void onProcessState(String id, ServerProcess.State state, int exitCode) {
        if (current != null && current.id.equals(id)) {
            refreshHeader();
        }
        if ("home".equals(view)) {
            homePanel.refresh();
        }
        if (state != ServerProcess.State.STOPPED) {
            return;
        }
        if (restartPending.remove(id)) {
            Instance inst = store.get(id);
            if (inst != null) {
                startInstance(inst);
            }
            return;
        }
        if (userStopping.remove(id)) {
            return;
        }
        Instance inst = store.get(id);
        if (inst == null || !inst.autoRestart) {
            return;
        }
        ServerProcess proc = sessions.get(id);
        Deque<Long> times = autoRestartTimes.computeIfAbsent(id, k -> new ArrayDeque<>());
        long now = System.currentTimeMillis();
        while (!times.isEmpty() && now - times.peekFirst() > 5 * 60 * 1000L) {
            times.pollFirst();
        }
        if (times.size() < 3) {
            times.addLast(now);
            if (proc != null) {
                proc.system("服务器意外退出，3 秒后自动重启…");
            }
            Timer t = new Timer(3000, e -> {
                Instance again = store.get(id);
                if (again != null) {
                    startInstance(again);
                }
            });
            t.setRepeats(false);
            t.start();
        } else if (proc != null) {
            proc.system("5 分钟内已自动重启 3 次，先不再自动重启，请查看日志。");
        }
    }

    private void onMainButton() {
        if (current == null) {
            return;
        }
        ServerProcess proc = session(current);
        if (proc.state() == ServerProcess.State.STOPPED) {
            startInstance(current);
        } else {
            stopInstance(current);
        }
    }

    private void onRestart() {
        if (current == null) {
            return;
        }
        ServerProcess proc = session(current);
        if (proc.isActive()) {
            userStopping.remove(current.id);
            restartPending.add(current.id);
            proc.stop();
        } else {
            startInstance(current);
        }
    }

    void stopInstance(Instance inst) {
        ServerProcess proc = session(inst);
        if (proc.isActive()) {
            restartPending.remove(inst.id);
            userStopping.add(inst.id);
            proc.stop();
        }
    }

    void startInstance(Instance inst) {
        ServerProcess proc = session(inst);
        if (proc.state() != ServerProcess.State.STOPPED) {
            return;
        }
        Path dir = Paths.get(inst.dir);
        if (!Files.isRegularFile(dir.resolve("server.jar"))) {
            showError("找不到 server.jar，请确认实例目录完整：\n" + inst.dir);
            return;
        }
        int req = JavaReq.required(inst.mcVersion);
        JavaInfo java = resolveJava(inst);
        if (java == null) {
            boolean go = Ui.confirm(this, "缺少 Java",
                    "未检测到可用的 Java。这个版本需要 Java " + req + " 或更高，要先下载吗？",
                    "下载 Java " + req, "取消");
            if (go) {
                if (current == null || !current.id.equals(inst.id)) {
                    openInstanceInUi(inst);
                }
                switchTab(1);
                downloadJavaFlow(req, info -> {
                });
            }
            return;
        }
        if (java.major() < req) {
            int r = Ui.option(this, "Java 版本偏低",
                    "「" + inst.coreType().label + " " + inst.mcVersion + "」需要 Java " + req + " 或更高，当前是 Java " + java.major()
                            + "，可能无法正常启动。",
                    new String[]{"仍然启动", "取消"}, 1);
            if (r != 0) {
                return;
            }
        }
        Path eula = dir.resolve("eula.txt");
        boolean agreed = false;
        try {
            agreed = Files.isRegularFile(eula) && Files.readString(eula, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT).contains("eula=true");
        } catch (IOException ignored) {
        }
        if (!agreed) {
            int r = Ui.option(this, "Minecraft EULA",
                    "启动服务器需要同意 Minecraft EULA（https://aka.ms/MinecraftEULA）。同意并启动吗？",
                    new String[]{"同意并启动", "取消"}, 0);
            if (r != 0) {
                return;
            }
            try {
                Files.writeString(eula, "eula=true\n", StandardCharsets.UTF_8);
            } catch (IOException ex) {
                showError("写入 eula.txt 失败：" + ex.getMessage());
                return;
            }
        }
        try {
            userStopping.remove(inst.id);
            proc.start(java.launchExe(), dir, inst.minMemMb, inst.maxMemMb, inst.jvmArgs);
        } catch (Exception ex) {
            showError("启动失败：" + friendly(ex));
        }
    }

    private JavaInfo resolveJava(Instance inst) {
        List<JavaInfo> list = javas;
        if (inst.javaPath != null && !inst.javaPath.isEmpty()) {
            for (JavaInfo j : list) {
                if (JavaFinder.samePath(j.path(), inst.javaPath)) {
                    return j;
                }
            }
            JavaInfo probed = JavaFinder.probe(Paths.get(inst.javaPath));
            if (probed != null) {
                return probed;
            }
        }
        if (list.isEmpty()) {
            list = JavaFinder.detect();
            javas = list;
            settingsPanel.setJavas(list);
        }
        int req = JavaReq.required(inst.mcVersion);
        JavaInfo best = null;
        for (JavaInfo j : list) {
            if (j.major() >= req && (best == null || j.major() < best.major())) {
                best = j;
            }
        }
        if (best != null) {
            return best;
        }
        return list.isEmpty() ? null : list.get(0);
    }

    boolean sendToInstance(Instance inst, String cmd) {
        ServerProcess proc = sessions.get(inst.id);
        return proc != null && proc.isActive() && proc.sendCommand(cmd);
    }

    void openConsoleFor(Instance inst) {
        if (current != null && current.id.equals(inst.id) && activeTab != 0) {
            switchTab(0);
        }
    }

    /**
     * 定时任务：每日定时重启、按间隔自动备份并清理旧备份。
     */
    private void checkSchedules() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        String hm = String.format("%02d:%02d", now.getHour(), now.getMinute());
        String todayKey = now.toLocalDate() + " " + hm;
        for (Instance inst : store.all()) {
            ServerProcess proc = sessions.get(inst.id);
            if (inst.dailyRestartEnabled && inst.dailyRestartTime != null && hm.equals(inst.dailyRestartTime.trim())) {
                if (!todayKey.equals(lastDailyRestart.get(inst.id))) {
                    lastDailyRestart.put(inst.id, todayKey);
                    if (proc != null && proc.state() == ServerProcess.State.RUNNING) {
                        proc.system("到达每日定时重启时间（" + hm + "），正在重启…");
                        userStopping.remove(inst.id);
                        restartPending.add(inst.id);
                        proc.stop();
                    }
                }
            }
            if (inst.backupIntervalHours > 0) {
                long nowMs = System.currentTimeMillis();
                Long last = lastAutoBackup.get(inst.id);
                if (last == null) {
                    lastAutoBackup.put(inst.id, nowMs);
                } else if (nowMs - last >= inst.backupIntervalHours * 3600_000L) {
                    lastAutoBackup.put(inst.id, nowMs);
                    Thread t = new Thread(() -> {
                        try {
                            Path zip = BackupService.createBackup(inst);
                            int removed = BackupService.prune(inst, inst.backupKeep);
                            ServerProcess sp = sessions.get(inst.id);
                            if (sp != null) {
                                sp.system("已创建定时备份 " + zip.getFileName() + (removed > 0 ? "，清理了 " + removed + " 份旧备份" : ""));
                            }
                            SwingUtilities.invokeLater(() -> {
                                if (current != null && current.id.equals(inst.id)) {
                                    backupPanel.load(current);
                                }
                            });
                        } catch (Exception ex) {
                            ServerProcess sp = sessions.get(inst.id);
                            if (sp != null) {
                                sp.system("定时备份失败：" + friendly(ex));
                            }
                        }
                    }, "flint-auto-backup");
                    t.setDaemon(true);
                    t.start();
                }
            } else {
                lastAutoBackup.remove(inst.id);
            }
        }
    }

    void importModpack() {
        javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
        fc.setDialogTitle("选择 Modrinth 整合包（.mrpack）");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Modrinth 整合包（.mrpack）", "mrpack"));
        if (fc.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION || fc.getSelectedFile() == null) {
            return;
        }
        Path pack = fc.getSelectedFile().toPath();
        ModpackInstaller.PackInfo info;
        try {
            info = ModpackInstaller.read(pack);
        } catch (Exception ex) {
            showError("无法读取整合包：" + friendly(ex));
            return;
        }
        String safe = info.name().trim().replaceAll("[\\\\/:*?\"<>|]", "");
        if (safe.isEmpty()) {
            safe = "modpack";
        }
        if (safe.length() > 32) {
            safe = safe.substring(0, 32);
        }
        Path dir = App.serversDir().resolve(safe).toAbsolutePath();
        if (Files.exists(dir)) {
            if (!Ui.confirm(this, "导入整合包", "目标目录已存在：\n" + dir + "\n\n继续会覆盖同名文件，是否继续？", "继续", "取消")) {
                return;
            }
        }
        Instance inst = TaskDialog.run(this, "导入整合包", "正在准备导入「" + info.name() + "」…",
                p -> ModpackInstaller.install(pack, dir, p));
        if (inst == null) {
            return;
        }
        storeAdd(inst);
        selectInstance(inst);
    }

    private void sendFromConsole(String cmd) {
        if (current == null) {
            return;
        }
        ServerProcess proc = sessions.get(current.id);
        if (proc != null) {
            proc.sendCommand(cmd);
        }
    }

    // ---------- 供面板调用 ----------

    List<Instance> instances() {
        return store.all();
    }

    ServerProcess.State stateOf(Instance inst) {
        ServerProcess p = sessions.get(inst.id);
        return p == null ? ServerProcess.State.STOPPED : p.state();
    }

    List<JavaInfo> javas() {
        return javas;
    }

    void openInstanceInUi(Instance inst) {
        if ("instance".equals(view) && current == inst) {
            return;
        }
        selectInstance(inst);
    }

    void openDataDir() {
        try {
            Path dir = App.dataDir();
            Files.createDirectories(dir);
            Desktop.getDesktop().open(dir.toFile());
        } catch (Exception ex) {
            showError("无法打开数据目录：" + friendly(ex));
        }
    }

    void openNewInstance() {
        NewInstanceDialog dlg = new NewInstanceDialog(this, javas, this::selectInstance);
        dlg.setIconImage(getIconImage());
        dlg.setVisible(true);
    }

    void storeAdd(Instance inst) {
        store.add(inst);
        homePanel.refresh();
    }

    void saveInstance(Instance inst) {
        store.save();
        refreshHeader();
        homePanel.refresh();
    }

    void deleteInstance(Instance inst) {
        ServerProcess proc = sessions.get(inst.id);
        if (proc != null && proc.state() != ServerProcess.State.STOPPED) {
            showError("服务器正在运行，停止后才能删除实例。");
            return;
        }
        if (!Ui.confirm(this, "删除实例",
                "删除实例「" + inst.name + "」？\n只会移除列表记录，不会删除目录里的文件。",
                "删除", "取消")) {
            return;
        }
        store.remove(inst.id);
        sessions.remove(inst.id);
        if (current == inst) {
            current = null;
        }
        showView("home");
    }

    void openDir(Instance inst) {
        Path dir = Paths.get(inst.dir);
        if (!Files.isDirectory(dir)) {
            showError("目录不存在：\n" + dir);
            return;
        }
        try {
            Desktop.getDesktop().open(dir.toFile());
        } catch (Exception ex) {
            showError("无法打开目录：" + friendly(ex));
        }
    }

    void setJavas(List<JavaInfo> list) {
        javas = list == null ? List.of() : list;
        settingsPanel.setJavas(javas);
        refreshHeader();
        globalSettingsPanel.refreshJavaInfo();
        if ("home".equals(view)) {
            homePanel.refresh();
        }
    }

    void applySettingsChanged() {
        Anim.enabled = !App.settings().reduceMotion;
        consolePanel.applyFontSize(App.settings().consoleFontSize);
    }

    void downloadJavaFlow(int suggest, Consumer<JavaInfo> onDone) {
        String[] options = {"Java 25", "Java 21", "Java 17", "Java 8"};
        String initial = "Java " + (suggest <= 0 ? 25 : suggest);
        if (!java.util.Arrays.asList(options).contains(initial)) {
            initial = "Java 25";
        }
        String choice = Dialogs.choice(this, "下载 Java", "选择要下载的 Java 版本（约 200 MB，优先走清华镜像）：", options, initial);
        if (choice == null) {
            return;
        }
        int feature;
        try {
            feature = Integer.parseInt(choice.replace("Java ", "").trim());
        } catch (Exception e) {
            return;
        }
        JavaInfo info = TaskDialog.run(this, "下载 Java " + feature, "正在下载 Java " + feature + "（约 200 MB）…",
                p -> JavaFinder.download(feature, p));
        if (info == null) {
            return;
        }
        javas = JavaFinder.detect();
        settingsPanel.setJavas(javas);
        refreshHeader();
        globalSettingsPanel.refreshJavaInfo();
        if ("home".equals(view)) {
            homePanel.refresh();
        }
        onDone.accept(info);
    }

    private void refreshJavaListAsync() {
        Thread t = new Thread(() -> {
            List<JavaInfo> found = JavaFinder.detect();
            SwingUtilities.invokeLater(() -> setJavas(found));
        }, "mcs-java-detect");
        t.setDaemon(true);
        t.start();
    }

    // ---------- 其他 ----------

    private void exitApp() {
        List<ServerProcess> active = new ArrayList<>();
        for (ServerProcess p : sessions.values()) {
            if (p.state() != ServerProcess.State.STOPPED) {
                active.add(p);
            }
        }
        if (!active.isEmpty() && App.settings().confirmOnExit) {
            if (!Ui.confirm(this, "退出",
                    "还有 " + active.size() + " 个服务器在运行，退出会先停止它们。确定退出吗？",
                    "停止并退出", "取消")) {
                return;
            }
        }
        for (ServerProcess p : active) {
            p.stop();
        }
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            boolean any = false;
            for (ServerProcess p : active) {
                if (p.state() != ServerProcess.State.STOPPED) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                break;
            }
            try {
                Thread.sleep(150);
            } catch (InterruptedException ie) {
                break;
            }
        }
        dispose();
        System.exit(0);
    }

    void showError(String message) {
        Ui.message(this, App.NAME, message);
    }

    public static String friendly(Throwable ex) {
        Throwable t = ex;
        while (t != null && (t instanceof ExecutionException || t instanceof java.io.UncheckedIOException) && t.getCause() != null) {
            t = t.getCause();
        }
        if (t == null) {
            return "操作失败";
        }
        if (t instanceof HttpTimeoutException || t instanceof SocketTimeoutException || t instanceof ConnectException
                || t instanceof UnknownHostException) {
            return "网络连接失败，请检查网络后重试。";
        }
        if (t instanceof InterruptedException) {
            return "操作已取消。";
        }
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) {
            return "操作失败（" + t.getClass().getSimpleName() + "）";
        }
        return msg;
    }

    // ---------- 内部组件 ----------

    private class StatusPill extends JComponent {
        private String text = "未启动";
        private Color dot = Theme.TEXT3;
        private ServerProcess.State state = ServerProcess.State.STOPPED;
        private int lastWidth = -1;

        StatusPill() {
            setFont(Theme.ui(12, Font.PLAIN));
        }

        void update(ServerProcess.State st, ServerProcess proc) {
            state = st;
            Color c;
            String t;
            switch (st) {
                case STARTING -> {
                    t = "启动中…";
                    c = Theme.AMBER;
                }
                case RUNNING -> {
                    t = "运行中 · " + uptime(proc);
                    c = Theme.GREEN;
                }
                case STOPPING -> {
                    t = "正在停止…";
                    c = Theme.AMBER;
                }
                default -> {
                    t = "未启动";
                    c = Theme.TEXT3;
                }
            }
            boolean textChanged = !t.equals(text);
            text = t;
            dot = c;
            int w = getFontMetrics(getFont()).stringWidth(t) + 34;
            if (w > lastWidth || textChanged) {
                lastWidth = w;
                revalidate();
            }
            repaint();
        }

        private String uptime(ServerProcess p) {
            long s = (p == null || p.startedAt() <= 0) ? 0 : Math.max(0, (System.currentTimeMillis() - p.startedAt()) / 1000);
            return String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(getFontMetrics(getFont()).stringWidth(text) + 34, 24);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(Theme.SIDEBAR);
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, h, h));
            g2.setColor(Theme.HAIRLINE);
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, h, h));

            double cx = 13;
            double cy = h / 2.0;
            long now = System.currentTimeMillis();
            if (Anim.enabled && (state == ServerProcess.State.STARTING || state == ServerProcess.State.STOPPING)) {
                double ph = (now % 1100) / 1100.0;
                double r = 3 + ph * 6;
                g2.setColor(new Color(dot.getRed(), dot.getGreen(), dot.getBlue(), (int) ((1 - ph) * 85)));
                g2.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
            } else if (Anim.enabled && state == ServerProcess.State.RUNNING) {
                double ph = (now % 2600) / 2600.0;
                if (ph < 0.5) {
                    double pr = ph / 0.5;
                    double r = 3 + pr * 6;
                    g2.setColor(new Color(dot.getRed(), dot.getGreen(), dot.getBlue(), (int) ((1 - pr) * 80)));
                    g2.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
                }
            }
            g2.setColor(dot);
            g2.fill(new Ellipse2D.Double(cx - 3, cy - 3, 6, 6));

            g2.setFont(getFont());
            g2.setColor(Theme.TEXT2);
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, 24, (h - fm.getHeight()) / 2 + fm.getAscent() - 1);
            g2.dispose();
        }
    }

    /**
     * 顶栏导航：下划线在 主页/设置/关于 之间滑动。
     */
    private class NavBar extends JPanel {
        private float ux = -1;
        private float uw = 10;
        private int active = 0;
        private Anim.Animator anim;

        NavBar() {
            super(new FlowLayout(FlowLayout.LEFT, 28, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(0, 0, 2, 0));
            add(navHomeTab);
            add(navSettingsTab);
            add(navAboutTab);
        }

        private Ui.NavTab tabAt(int idx) {
            return idx == 0 ? navHomeTab : (idx == 1 ? navSettingsTab : navAboutTab);
        }

        void moveTo(int idx, boolean animate) {
            active = idx;
            navHomeTab.setActive(idx == 0);
            navSettingsTab.setActive(idx == 1);
            navAboutTab.setActive(idx == 2);
            Ui.NavTab t = tabAt(idx);
            if (t.getWidth() <= 0) {
                return;
            }
            float tw = t.textWidth();
            float tx = t.getX() + (t.getWidth() - tw) / 2f - 2;
            float tW = tw + 4;
            if (!animate || ux < 0) {
                ux = tx;
                uw = tW;
                repaint();
                return;
            }
            float sx = ux;
            float sw = uw;
            if (anim != null) {
                anim.cancel();
            }
            anim = Anim.animate(190, Anim.STANDARD, p -> {
                ux = (float) (sx + (tx - sx) * p);
                uw = (float) (sw + (tW - sw) * p);
                repaint();
            });
        }

        @Override
        protected void paintChildren(Graphics g) {
            Ui.NavTab t = tabAt(active);
            if (ux < 0 && t.getWidth() > 0) {
                float tw = t.textWidth();
                ux = t.getX() + (t.getWidth() - tw) / 2f - 2;
                uw = tw + 4;
            }
            super.paintChildren(g);
            if (ux >= 0) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Theme.INK);
                g2.fill(new RoundRectangle2D.Float(ux, getHeight() - 2f, uw, 2f, 2f, 2f));
                g2.dispose();
            }
        }
    }

    /**
     * 实例页标签栏：下划线在标签之间滑动。
     */
    private class TabBar extends JPanel {
        private float ux = -1;
        private float uw = 10;
        private int target = 0;
        private Anim.Animator anim;

        TabBar() {
            super(new FlowLayout(FlowLayout.LEFT, 2, 0));
            setOpaque(false);
            setBorder(new EmptyBorder(2, 27, 0, 40));
            for (Ui.TabButton t : tabs) {
                add(t);
            }
        }

        void moveTo(int idx, boolean animate) {
            target = idx;
            Ui.TabButton b = tabs[idx];
            if (b.getWidth() <= 0) {
                return;
            }
            float tx = b.getX() + 13;
            float tw = b.getWidth() - 26;
            if (!animate || ux < 0) {
                ux = tx;
                uw = tw;
                repaint();
                return;
            }
            float sx = ux;
            float sw = uw;
            if (anim != null) {
                anim.cancel();
            }
            anim = Anim.animate(190, Anim.STANDARD, p -> {
                ux = (float) (sx + (tx - sx) * p);
                uw = (float) (sw + (tw - sw) * p);
                repaint();
            });
        }

        @Override
        protected void paintChildren(Graphics g) {
            Ui.TabButton b = tabs[target];
            if (ux < 0 && b.getWidth() > 0) {
                ux = b.getX() + 13;
                uw = b.getWidth() - 26;
            }
            super.paintChildren(g);
            if (ux >= 0) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Theme.INK);
                g2.fill(new RoundRectangle2D.Float(ux, getHeight() - 3f, uw, 2f, 2f, 2f));
                g2.dispose();
            }
        }
    }
}
