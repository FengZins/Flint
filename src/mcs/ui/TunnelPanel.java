package mcs.ui;

import mcs.core.FrpTunnel;
import mcs.core.Instance;
import mcs.core.ServerProperties;
import mcs.core.Upnp;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 穿透页：UPnP 自动端口映射 + FRP 客户端。
 */
public class TunnelPanel extends JPanel {
    private static final int MAXW = 720;

    private final MainFrame host;
    private Instance inst;

    private final JLabel localLabel = Ui.label(" ", 14, Font.BOLD, Theme.INK);
    private final JLabel publicIpLabel = Ui.label("未检测", 13, Font.PLAIN, Theme.TEXT2);
    private final JButton detectIpBtn = Ui.ghost("检测公网 IP", Icons.Kind.RESTART);
    private final JButton mapBtn = Ui.primary("添加映射", Icons.Kind.WORLD);
    private final JButton unmapBtn = Ui.outline("移除映射");
    private final JLabel upnpStatus = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);

    private final JTextField serverField = new JTextField();
    private final JTextField serverPortField = new JTextField("7000");
    private final JTextField remotePortField = new JTextField();
    private final JTextField tokenField = new JTextField();
    private final JButton startBtn = Ui.primary("启动穿透", Icons.Kind.WORLD);
    private final JButton stopBtn = Ui.outline("停止穿透", Icons.Kind.STOP);
    private final JLabel frpStatus = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);

    private final JTextField nodeAddrField = new JTextField();
    private final JTextField nodePortField = new JTextField("7000");
    private final JTextField nodeTokenField = new JTextField();
    private final JTextField nodeRemoteField = new JTextField();
    private final JButton nodeStartBtn = Ui.primary("一键连接", Icons.Kind.WORLD);
    private final JButton nodeStopBtn = Ui.outline("停止连接", Icons.Kind.STOP);
    private final JButton genDeployBtn = Ui.ghost("生成服务端部署包", Icons.Kind.BACKUP);
    private final JLabel nodeStatus = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private String activeSource = "";
    private final JTextPane logPane = new JTextPane();
    private final StyledDocument logDoc;
    private final SimpleAttributeSet styleNormal;
    private final SimpleAttributeSet styleSystem;
    private final SimpleAttributeSet styleOk;
    private final SimpleAttributeSet styleErr;

    private final FrpTunnel frp = new FrpTunnel();
    private boolean frpStarting;
    private int logLines;
    private String runningAddr = "";

    public TunnelPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());

        Ui.styleField(nodeAddrField);
        Ui.styleField(nodePortField);
        Ui.styleField(nodeTokenField);
        Ui.styleField(nodeRemoteField);
        nodeAddrField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "frps 所在服务器的公网 IP 或域名");
        nodeTokenField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "部署 frps 时设置的 auth.token");
        Ui.styleField(serverField);
        Ui.styleField(serverPortField);
        Ui.styleField(remotePortField);
        Ui.styleField(tokenField);
        tokenField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "没有可留空");
        serverField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "例如 frps.example.com 或 IP");

        styleNormal = style(new Color(0x3f3f46));
        styleSystem = style(Theme.TEXT3);
        styleOk = style(Theme.GREEN);
        styleErr = style(Theme.RED);
        logPane.setEditable(false);
        logPane.setBackground(Theme.BG);
        logPane.setFont(Theme.mono(11.5f, Font.PLAIN));
        logPane.setBorder(new EmptyBorder(8, 10, 8, 10));
        logDoc = logPane.getStyledDocument();

        JPanel content = new JPanel();
        content.setBackground(Theme.BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel pageTitle = Ui.label("内网穿透", 20, Font.BOLD, Theme.INK);
        pageTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel pageSub = Ui.label("让外网的朋友也能连进你的服务器：免费隧道、UPnP 或自建 FRP 任选其一。", 12, Font.PLAIN, Theme.TEXT2);
        pageSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(pageTitle);
        content.add(Box.createVerticalStrut(6));
        content.add(pageSub);
        content.add(Box.createVerticalStrut(18));

        // ---- Flint 节点（自建 FlintFrp 服务端） ----
        content.add(section("Flint 节点（自建 FRP 服务端）",
                "用你自己的云服务器搭一个专属节点：先点「生成服务端部署包」并在服务器上运行，再把节点地址和密码填到这里一键连接。如服务器位于中国大陆，请按当地法规要求自行完成实名 / 备案等合规事项。"));
        JPanel nodeGrid = new JPanel(new GridLayout(2, 2, 12, 10));
        nodeGrid.setOpaque(false);
        nodeGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        nodeGrid.setMaximumSize(new Dimension(MAXW, 140));
        nodeGrid.setPreferredSize(new Dimension(MAXW, 140));
        nodeGrid.add(fieldBlock("节点地址（公网 IP / 域名）", nodeAddrField));
        nodeGrid.add(fieldBlock("节点端口", nodePortField));
        nodeGrid.add(fieldBlock("节点密码（Token）", nodeTokenField));
        nodeGrid.add(fieldBlock("远程端口（外网玩家连接用）", nodeRemoteField));
        content.add(nodeGrid);
        content.add(Box.createVerticalStrut(10));
        JPanel nodeBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        nodeBtns.setOpaque(false);
        nodeBtns.setAlignmentX(Component.LEFT_ALIGNMENT);
        nodeBtns.setMaximumSize(new Dimension(MAXW, 40));
        nodeBtns.add(nodeStartBtn);
        nodeBtns.add(nodeStopBtn);
        nodeBtns.add(genDeployBtn);
        content.add(nodeBtns);
        content.add(Box.createVerticalStrut(6));
        nodeStatus.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(nodeStatus);
        content.add(Box.createVerticalStrut(8));

        content.add(gap());

        // ---- 免费隧道 ----
        content.add(section("免费隧道（不用自己买服务器）",
                "下面几家提供免费 FRP 隧道，注册 + 每日签到就能领流量。领取后创建一条 TCP 隧道指向 127.0.0.1:本机端口，再用服务商的客户端（或把标准 frps 地址 / 端口 / token 填到下面的 FRP 区块）启动。"));
        JPanel freeGrid = new JPanel(new GridLayout(1, 3, 10, 10));
        freeGrid.setOpaque(false);
        freeGrid.setAlignmentX(Component.LEFT_ALIGNMENT);
        freeGrid.setMaximumSize(new Dimension(MAXW, 122));
        freeGrid.setPreferredSize(new Dimension(MAXW, 122));
        freeGrid.add(freeProvider("OpenFrp 开放映射", "免费 2 条隧道 · 约 12 Mbps · 每日签到领流量", "https://www.openfrp.net/"));
        freeGrid.add(freeProvider("SakuraFRP 樱花内网穿透", "免费 2 条隧道 · 10 Mbps · 每月 5GB，签到送流量（需 1 元实名）", "https://www.natfrp.com/"));
        freeGrid.add(freeProvider("ChmlFrp", "免费 4 条隧道 · 国内 8 Mbps / 国外 32 Mbps · 签到领流量", "https://www.chmlfrp.net/"));
        content.add(freeGrid);
        content.add(Box.createVerticalStrut(14));

        content.add(gap());

        // ---- 分享地址 ----
        content.add(section("分享地址", "把本机地址发给朋友只能在局域网内连接；外网联机请用上面的免费隧道、下面的 UPnP 或 FRP。"));
        JPanel localRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        localRow.setOpaque(false);
        localRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        localRow.setMaximumSize(new Dimension(MAXW, 34));
        localRow.add(Ui.label("本机地址", 12, Font.PLAIN, Theme.TEXT2));
        localRow.add(localLabel);
        content.add(localRow);
        JPanel ipRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        ipRow.setOpaque(false);
        ipRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        ipRow.setMaximumSize(new Dimension(MAXW, 38));
        ipRow.add(Ui.label("公网 IP", 12, Font.PLAIN, Theme.TEXT2));
        ipRow.add(publicIpLabel);
        ipRow.add(detectIpBtn);
        content.add(ipRow);
        content.add(Box.createVerticalStrut(8));

        content.add(gap());

        // ---- UPnP ----
        content.add(section("UPnP 自动端口映射", "路由器开启 UPnP 时，一键把服务器端口映射到公网，不需要任何账号；适合家庭宽带。"));
        JPanel upnpRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        upnpRow.setOpaque(false);
        upnpRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        upnpRow.setMaximumSize(new Dimension(MAXW, 40));
        upnpRow.add(mapBtn);
        upnpRow.add(unmapBtn);
        content.add(upnpRow);
        content.add(Box.createVerticalStrut(6));
        upnpStatus.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(upnpStatus);

        content.add(gap());

        // ---- FRP ----
        content.add(section("FRP 穿透（frps）", "需要一台有公网 IP 的服务器运行 frps，或使用免费 FRP 服务商（如 SakuraFRP、OpenFRP）提供的地址、端口和 token。首次启动会自动下载 frpc。"));
        JPanel grid = new JPanel(new GridLayout(2, 2, 12, 10));
        grid.setOpaque(false);
        grid.setAlignmentX(Component.LEFT_ALIGNMENT);
        grid.setMaximumSize(new Dimension(MAXW, 140));
        grid.setPreferredSize(new Dimension(MAXW, 140));
        grid.add(fieldBlock("FRP 服务器地址", serverField));
        grid.add(fieldBlock("服务器端口", serverPortField));
        grid.add(fieldBlock("远程端口（外网玩家连接用）", remotePortField));
        grid.add(fieldBlock("认证 Token（可选）", tokenField));
        content.add(grid);
        content.add(Box.createVerticalStrut(10));
        JPanel frpRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        frpRow.setOpaque(false);
        frpRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        frpRow.setMaximumSize(new Dimension(MAXW, 40));
        frpRow.add(startBtn);
        frpRow.add(stopBtn);
        content.add(frpRow);
        content.add(Box.createVerticalStrut(6));
        frpStatus.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(frpStatus);
        content.add(Box.createVerticalStrut(10));

        JScrollPane logScroll = new JScrollPane(logPane);
        logScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        logScroll.setPreferredSize(new Dimension(MAXW, 150));
        logScroll.setMaximumSize(new Dimension(MAXW, 150));
        logScroll.setBorder(javax.swing.BorderFactory.createLineBorder(Theme.BORDER, 1, true));
        logScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        logScroll.getVerticalScrollBar().setUnitIncrement(14);
        content.add(logScroll);
        content.add(Box.createVerticalStrut(10));

        add(Ui.scroll(content, new Insets(20, 40, 24, 40)), BorderLayout.CENTER);

        nodeStartBtn.addActionListener(e -> startNode());
        nodeStopBtn.addActionListener(e -> stopFrp());
        genDeployBtn.addActionListener(e -> generateDeploy());
        detectIpBtn.addActionListener(e -> detectPublicIp());
        mapBtn.addActionListener(e -> addUpnpMapping());
        unmapBtn.addActionListener(e -> removeUpnpMapping());
        startBtn.addActionListener(e -> startFrp());
        stopBtn.addActionListener(e -> stopFrp());
        unmapBtn.setEnabled(false);
        stopBtn.setEnabled(false);
    }

    private static SimpleAttributeSet style(Color c) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setFontFamily(a, Theme.monoFamily());
        StyleConstants.setFontSize(a, 11);
        StyleConstants.setForeground(a, c);
        return a;
    }

    private static JLabel section(String title, String caption) {
        JLabel l = new JLabel("<html><body style='width:640px'><b>" + title + "</b><br><span style='color:#6b7280'>" + caption + "</span></body></html>");
        l.setFont(Theme.ui(13, Font.PLAIN));
        l.setForeground(Theme.INK);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(new EmptyBorder(0, 0, 10, 0));
        l.setMaximumSize(new Dimension(MAXW, 66));
        return l;
    }

    private static JPanel gap() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(MAXW, 33));
        p.setPreferredSize(new Dimension(100, 33));
        p.setBorder(new EmptyBorder(14, 0, 14, 0));
        p.add(Ui.hairline(), BorderLayout.CENTER);
        return p;
    }

    private JPanel freeProvider(String name, String desc, String url) {
        Ui.Card c = new Ui.Card(new BorderLayout());
        c.setBorder(new EmptyBorder(10, 12, 10, 12));
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel n = Ui.label(name, 13, Font.BOLD, Theme.INK);
        n.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel d = new JLabel("<html><body>" + desc + "</body></html>");
        d.setFont(Theme.ui(11.5f, Font.PLAIN));
        d.setForeground(Theme.TEXT2);
        d.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton go = Ui.outline("去领取");
        go.setAlignmentX(Component.LEFT_ALIGNMENT);
        go.addActionListener(e -> openUrl(url));
        box.add(n);
        box.add(Box.createVerticalStrut(4));
        box.add(d);
        box.add(Box.createVerticalGlue());
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        btnRow.setOpaque(false);
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnRow.add(go);
        box.add(btnRow);
        c.add(box, BorderLayout.CENTER);
        return c;
    }

    private void openUrl(String url) {
        try {
            java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
        } catch (Exception ex) {
            host.showError("无法打开链接：" + url);
        }
    }

    private static JPanel fieldBlock(String label, Component field) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        JLabel l = Ui.label(label, 12, Font.PLAIN, Theme.TEXT2);
        p.add(l, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    // ---------- 数据 ----------

    private int serverPort() {
        if (inst == null) {
            return 25565;
        }
        try {
            String v = ServerProperties.load(Paths.get(inst.dir).resolve("server.properties")).getOrDefault("server-port", "25565");
            return Integer.parseInt(v.trim());
        } catch (Exception e) {
            return 25565;
        }
    }

    void load(Instance inst) {
        this.inst = inst;
        int port = serverPort();
        localLabel.setText(Upnp.localIp() + ":" + port);
        publicIpLabel.setText("未检测");
        upnpStatus.setForeground(Theme.TEXT2);
        upnpStatus.setText(" ");
        if (inst != null) {
            serverField.setText(inst.frpServer == null ? "" : inst.frpServer);
            serverPortField.setText(String.valueOf(inst.frpServerPort <= 0 ? 7000 : inst.frpServerPort));
            remotePortField.setText(String.valueOf(inst.frpRemotePort <= 0 ? port : inst.frpRemotePort));
            tokenField.setText(inst.frpToken == null ? "" : inst.frpToken);
        }
        mcs.core.AppSettings appSettings = mcs.App.settings();
        nodeAddrField.setText(appSettings.flintNodeAddr == null ? "" : appSettings.flintNodeAddr);
        nodePortField.setText(String.valueOf(appSettings.flintNodePort <= 0 ? 7000 : appSettings.flintNodePort));
        nodeTokenField.setText(appSettings.flintNodeToken == null ? "" : appSettings.flintNodeToken);
        nodeRemoteField.setText(String.valueOf(port));
        nodeStatus.setForeground(Theme.TEXT2);
        nodeStatus.setText(" ");
        if (logLines == 0) {
            clearLog();
            appendLog("frpc 运行日志会显示在这里。", styleSystem);
        }
        if (frp.isRunning()) {
            JLabel st = "node".equals(activeSource) ? nodeStatus : frpStatus;
            setStatus(st, "穿透运行中" + (runningAddr.isEmpty() ? "" : "，公网地址：" + runningAddr), Theme.GREEN);
        }
        updateFrpButtons();
    }

    private void updateFrpButtons() {
        boolean busy = frp.isRunning() || frpStarting;
        startBtn.setEnabled(!busy);
        nodeStartBtn.setEnabled(!busy);
        stopBtn.setEnabled(busy);
        stopBtn.setVisible(busy);
        nodeStopBtn.setEnabled(busy);
        nodeStopBtn.setVisible(busy);
    }

    private void setStatus(JLabel label, String text, Color color) {
        label.setForeground(color);
        label.setText(text);
    }

    // ---------- 公网 IP / UPnP ----------

    private void detectPublicIp() {
        detectIpBtn.setEnabled(false);
        publicIpLabel.setText("检测中…");
        new Thread(() -> {
            try {
                String ip = Upnp.publicIp();
                SwingUtilities.invokeLater(() -> {
                    publicIpLabel.setText(ip);
                    detectIpBtn.setEnabled(true);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    publicIpLabel.setText("检测失败");
                    detectIpBtn.setEnabled(true);
                });
            }
        }, "flint-ip").start();
    }

    private void addUpnpMapping() {
        if (inst == null) {
            return;
        }
        final int port = serverPort();
        final String local = Upnp.localIp();
        mapBtn.setEnabled(false);
        setStatus(upnpStatus, "正在向路由器添加映射…", Theme.TEXT2);
        new Thread(() -> {
            try {
                Upnp.Mapping m = Upnp.addPortMapping(port, local, port, "Flint");
                SwingUtilities.invokeLater(() -> {
                    mapBtn.setEnabled(true);
                    unmapBtn.setEnabled(true);
                    String ext = m.externalIp();
                    setStatus(upnpStatus, "已添加映射：外网 " + ext + ":" + m.externalPort() + " → 本机 " + local + ":" + port, Theme.GREEN);
                    if (ext.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
                        publicIpLabel.setText(ext);
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    mapBtn.setEnabled(true);
                    setStatus(upnpStatus, MainFrame.friendly(ex), Theme.RED);
                });
            }
        }, "flint-upnp-add").start();
    }

    private void removeUpnpMapping() {
        if (inst == null) {
            return;
        }
        final int port = serverPort();
        unmapBtn.setEnabled(false);
        new Thread(() -> {
            try {
                Upnp.deletePortMapping(port);
                SwingUtilities.invokeLater(() -> {
                    mapBtn.setEnabled(true);
                    setStatus(upnpStatus, "已移除端口映射", Theme.TEXT2);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    unmapBtn.setEnabled(true);
                    setStatus(upnpStatus, MainFrame.friendly(ex), Theme.RED);
                });
            }
        }, "flint-upnp-del").start();
    }

    // ---------- FRP ----------

    private static Integer parsePort(JTextField f) {
        try {
            int v = Integer.parseInt(f.getText().trim());
            return (v >= 1 && v <= 65535) ? v : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void startFrp() {
        if (inst == null || frp.isRunning() || frpStarting) {
            return;
        }
        String server = serverField.getText().trim();
        Integer sp = parsePort(serverPortField);
        Integer rp = parsePort(remotePortField);
        if (server.isEmpty()) {
            setStatus(frpStatus, "请填写 FRP 服务器地址（frps 所在服务器）", Theme.RED);
            return;
        }
        if (sp == null) {
            setStatus(frpStatus, "服务器端口需要是 1–65535 的数字", Theme.RED);
            return;
        }
        if (rp == null) {
            setStatus(frpStatus, "远程端口需要是 1–65535 的数字", Theme.RED);
            return;
        }
        inst.frpServer = server;
        inst.frpServerPort = sp;
        inst.frpRemotePort = rp;
        inst.frpToken = tokenField.getText().trim();
        host.saveInstance(inst);
        doStartFrp(server, sp, inst.frpToken, rp, "frp");
    }

    private void startNode() {
        if (inst == null || frp.isRunning() || frpStarting) {
            return;
        }
        String server = nodeAddrField.getText().trim();
        Integer sp = parsePort(nodePortField);
        Integer rp = parsePort(nodeRemoteField);
        if (server.isEmpty()) {
            setStatus(nodeStatus, "请填写 Flint 节点地址（部署 frps 的服务器公网 IP 或域名）", Theme.RED);
            return;
        }
        if (sp == null) {
            setStatus(nodeStatus, "节点端口需要是 1–65535 的数字", Theme.RED);
            return;
        }
        if (rp == null) {
            setStatus(nodeStatus, "远程端口需要是 1–65535 的数字", Theme.RED);
            return;
        }
        String token = nodeTokenField.getText().trim();
        if (token.isEmpty()) {
            setStatus(nodeStatus, "请填写节点密码（部署 frps 时设置的 auth.token）", Theme.RED);
            return;
        }
        mcs.core.AppSettings appSettings = mcs.App.settings();
        appSettings.flintNodeAddr = server;
        appSettings.flintNodePort = sp;
        appSettings.flintNodeToken = token;
        try {
            appSettings.save();
        } catch (Exception ignored) {
        }
        doStartFrp(server, sp, token, rp, "node");
    }

    private void doStartFrp(String server, int serverPort, String token, int remotePort, String source) {
        final JLabel statusLabel = "node".equals(source) ? nodeStatus : frpStatus;
        activeSource = source;
        final int localPort = serverPort();
        final String addr = server + ":" + remotePort;
        frpStarting = true;
        updateFrpButtons();
        clearLog();
        appendLog("> 正在准备 frpc 客户端…", styleSystem);
        setStatus(statusLabel, "正在准备 frpc…", Theme.TEXT2);
        new Thread(() -> {
            try {
                Path exe = FrpTunnel.ensureDownloaded((status, done, total) -> {
                    if (status != null) {
                        String text = status + (total > 0 ? "  " + (done * 100 / total) + "%" : "");
                        SwingUtilities.invokeLater(() -> setStatus(statusLabel, text, Theme.TEXT2));
                    }
                });
                SwingUtilities.invokeLater(() -> {
                    try {
                        frp.start(exe, server, serverPort, token, inst.id, localPort, remotePort,
                                line -> SwingUtilities.invokeLater(() -> handleFrpLine(line, addr, statusLabel)),
                                () -> SwingUtilities.invokeLater(() -> onFrpExit(statusLabel)));
                        frpStarting = false;
                        runningAddr = addr;
                        appendLog("> frpc 已启动：本机 127.0.0.1:" + localPort + " → 公网 " + addr, styleSystem);
                        setStatus(statusLabel, "已启动，公网地址：" + addr, Theme.GREEN);
                        updateFrpButtons();
                    } catch (Exception ex) {
                        frpStarting = false;
                        appendLog("> 启动 frpc 失败：" + MainFrame.friendly(ex), styleErr);
                        setStatus(statusLabel, "启动 frpc 失败：" + MainFrame.friendly(ex), Theme.RED);
                        updateFrpButtons();
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    frpStarting = false;
                    appendLog("> frpc 准备失败：" + MainFrame.friendly(ex), styleErr);
                    setStatus(statusLabel, "frpc 准备失败：" + MainFrame.friendly(ex), Theme.RED);
                    updateFrpButtons();
                });
            }
        }, "flint-frp-prepare").start();
    }

    private void stopFrp() {
        JLabel statusLabel = "node".equals(activeSource) ? nodeStatus : frpStatus;
        frp.stop();
        appendLog("> 已停止穿透", styleSystem);
        setStatus(statusLabel, "穿透已停止", Theme.TEXT2);
        runningAddr = "";
        activeSource = "";
        updateFrpButtons();
    }

    private void onFrpExit(JLabel statusLabel) {
        frpStarting = false;
        runningAddr = "";
        activeSource = "";
        appendLog("> frpc 进程已结束", styleSystem);
        if (statusLabel.getForeground() != Theme.RED) {
            setStatus(statusLabel, "frpc 已停止", Theme.TEXT2);
        }
        updateFrpButtons();
    }

    private void handleFrpLine(String line, String addr, JLabel statusLabel) {
        line = line.replaceAll("\\u001B\\[[;\\d]*m", "").replaceAll("\\[[;\\d]*m", "");
        if (line.contains("start proxy success")) {
            appendLog(line, styleOk);
            setStatus(statusLabel, "穿透成功，公网地址：" + addr, Theme.GREEN);
        } else if (line.toLowerCase().contains("error") || line.toLowerCase().contains("failed")) {
            appendLog(line, styleErr);
        } else {
            appendLog(line, styleNormal);
        }
    }

    private void generateDeploy() {
        String portStr = Dialogs.input(this, "生成 FlintFrp 服务端部署包", "frps 监听端口（客户端通过这个端口连接节点，默认 7000）：", "7000");
        if (portStr == null) {
            return;
        }
        int bindPort;
        try {
            bindPort = Integer.parseInt(portStr.trim());
        } catch (Exception e) {
            bindPort = 7000;
        }
        if (bindPort < 1 || bindPort > 60000) {
            setStatus(nodeStatus, "端口无效（1–60000）", Theme.RED);
            return;
        }
        String defToken = mcs.core.FlintFrpDeploy.randomToken();
        String token = Dialogs.input(this, "节点密码（Token）", "客户端连接节点用的密码，已随机生成，可自行修改：", defToken);
        if (token == null) {
            return;
        }
        token = token.trim();
        if (token.isEmpty()) {
            token = defToken;
        }
        String defDash = mcs.core.FlintFrpDeploy.randomToken(12);
        String dash = Dialogs.input(this, "frps 管理面板密码", "管理员 admin 的密码（面板地址 http://服务器IP:" + (bindPort + 500) + "）：", defDash);
        if (dash == null) {
            return;
        }
        dash = dash.trim();
        if (dash.isEmpty()) {
            dash = defDash;
        }
        try {
            Path dir = mcs.core.FlintFrpDeploy.generate(mcs.App.dataDir().resolve("flintfrp-server"), bindPort, token, dash);
            Path winFrps = FrpTunnel.frpDir().resolve("frps.exe");
            if (java.nio.file.Files.isRegularFile(winFrps)) {
                try {
                    java.nio.file.Files.copy(winFrps, dir.resolve("frps.exe"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                } catch (Exception ignored) {
                }
            }
            nodePortField.setText(String.valueOf(bindPort));
            nodeTokenField.setText(token);
            setStatus(nodeStatus, "部署包已生成：" + dir, Theme.GREEN);
            try {
                java.awt.Desktop.getDesktop().open(dir.toFile());
            } catch (Exception ignored) {
            }
            Dialogs.message(this, "部署包已生成",
                    "文件位置：\n" + dir + "\n\n1. 把整个文件夹上传到你的云服务器（有公网 IP）\n"
                            + "2. Linux 执行：sudo bash install-linux.sh（自动下载 frps 并注册系统服务）\n"
                            + "3. Windows：双击 install-windows.bat（需 frps.exe）\n"
                            + "4. 安全组放行 " + bindPort + "/tcp 和 " + (bindPort + 500) + "/tcp\n"
                            + "5. 回到这里填节点地址（服务器公网 IP）和节点密码（已自动填入），点「一键连接」");
        } catch (Exception ex) {
            setStatus(nodeStatus, "生成失败：" + MainFrame.friendly(ex), Theme.RED);
        }
    }

    // ---------- 日志 ----------

    private void clearLog() {
        try {
            logDoc.remove(0, logDoc.getLength());
        } catch (BadLocationException ignored) {
        }
        logLines = 0;
    }

    private void appendLog(String text, SimpleAttributeSet style) {
        try {
            if (logLines > 300) {
                int end = logDoc.getText(0, Math.min(4000, logDoc.getLength())).indexOf('\n');
                if (end > 0) {
                    logDoc.remove(0, end + 1);
                    logLines--;
                }
            }
            logDoc.insertString(logDoc.getLength(), text + "\n", style);
            logLines++;
            logPane.setCaretPosition(logDoc.getLength());
        } catch (BadLocationException ignored) {
        }
    }
}
