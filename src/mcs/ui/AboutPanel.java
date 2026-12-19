package mcs.ui;

import mcs.App;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.net.URI;

/**
 * 关于页：关于软件、贡献者、赞助（爱发电）、依赖与组件。
 */
public class AboutPanel extends JPanel {
    private static final int MAXW = 640;

    private final MainFrame host;

    public AboutPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new GridBagLayout());

        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        HomePanel.BrandIcon icon = new HomePanel.BrandIcon(72);
        icon.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel name = Ui.label(App.NAME, 22, Font.BOLD, Theme.INK);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel ver = Ui.label("版本 " + App.VERSION, 12, Font.PLAIN, Theme.TEXT2);
        ver.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(icon);
        content.add(Box.createVerticalStrut(12));
        content.add(name);
        content.add(Box.createVerticalStrut(3));
        content.add(ver);
        content.add(Box.createVerticalStrut(18));

        // ---- 关于软件 ----
        content.add(card("关于软件", new String[][]{
                {"Flint 弗林特 © 2026 " + App.AUTHOR},
                {"一个极简的 Minecraft 开服器：8 种常用服务端核心、Java 自动管理、<br>插件与模组安装、存档备份与内网穿透。"},
                {"本软件与 Microsoft、Mojang Studios 无任何隶属关系；<br>用户使用本软件从事的任何行为均与开发者无关；本软件接入的第三方服务，其相关权利归第三方所有。", "note"},
                {"所有数据都保存在本机数据目录，不会上传任何服务器信息。", "note"},
        }));
        content.add(Box.createVerticalStrut(10));

        // ---- 贡献者 ----
        Ui.Card contrib = new Ui.Card(new BorderLayout(12, 0));
        contrib.setBorder(new EmptyBorder(14, 16, 14, 14));
        contrib.setAlignmentX(Component.LEFT_ALIGNMENT);
        contrib.setMaximumSize(new Dimension(MAXW, 82));
        contrib.add(new JLabel(new ImageIcon(Brand.scaledAfdianAvatar(44))), BorderLayout.WEST);
        JPanel cMid = new JPanel();
        cMid.setOpaque(false);
        cMid.setLayout(new BoxLayout(cMid, BoxLayout.Y_AXIS));
        JLabel cName = Ui.label(App.AUTHOR, 14, Font.BOLD, Theme.INK);
        cName.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel cRole = Ui.label("开发者 · 正在创作 视频及其他", 12, Font.PLAIN, Theme.TEXT2);
        cRole.setAlignmentX(Component.LEFT_ALIGNMENT);
        cMid.add(cName);
        cMid.add(Box.createVerticalStrut(4));
        cMid.add(cRole);
        contrib.add(cMid, BorderLayout.CENTER);
        JButton afBtn = Ui.ghost("爱发电主页", Icons.Kind.HEART);
        afBtn.addActionListener(e -> openAfdian());
        JPanel cRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        cRight.setOpaque(false);
        cRight.add(afBtn);
        contrib.add(cRight, BorderLayout.EAST);
        content.add(sectionLabel("贡献者"));
        content.add(contrib);
        content.add(Box.createVerticalStrut(10));

        // ---- 赞助 ----
        Ui.Card support = new Ui.Card(new BorderLayout(16, 0));
        support.setBorder(new EmptyBorder(14, 16, 14, 16));
        support.setAlignmentX(Component.LEFT_ALIGNMENT);
        support.setMaximumSize(new Dimension(MAXW, 196));
        JPanel sLeft = new JPanel();
        sLeft.setOpaque(false);
        sLeft.setLayout(new BoxLayout(sLeft, BoxLayout.Y_AXIS));
        JPanel who = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        who.setOpaque(false);
        who.setAlignmentX(Component.LEFT_ALIGNMENT);
        who.add(new JLabel(new ImageIcon(Brand.scaledAfdianAvatar(48))));
        JPanel whoTxt = new JPanel();
        whoTxt.setOpaque(false);
        whoTxt.setLayout(new BoxLayout(whoTxt, BoxLayout.Y_AXIS));
        whoTxt.setBorder(new EmptyBorder(0, 10, 0, 0));
        JLabel wName = Ui.label(App.AUTHOR, 15, Font.BOLD, Theme.INK);
        wName.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel wSub = Ui.label("正在创作 视频及其他", 12, Font.PLAIN, Theme.TEXT2);
        wSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        whoTxt.add(wName);
        whoTxt.add(Box.createVerticalStrut(3));
        whoTxt.add(wSub);
        who.add(whoTxt);
        sLeft.add(who);
        sLeft.add(Box.createVerticalStrut(12));
        JLabel sDesc = new JLabel("<html><body style='width:330px'>如果 Flint 帮到了你，欢迎在爱发电请作者喝杯咖啡，支持它继续更新下去。</body></html>");
        sDesc.setFont(Theme.ui(12, Font.PLAIN));
        sDesc.setForeground(Theme.TEXT2);
        sDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        sLeft.add(sDesc);
        sLeft.add(Box.createVerticalGlue());
        JLabel sLink = Ui.label("ifdian.net/a/fengzimiao", 12, Font.PLAIN, Theme.TEXT3);
        sLink.setAlignmentX(Component.LEFT_ALIGNMENT);
        sLeft.add(sLink);
        support.add(sLeft, BorderLayout.CENTER);

        JPanel sRight = new JPanel();
        sRight.setOpaque(false);
        sRight.setLayout(new BoxLayout(sRight, BoxLayout.Y_AXIS));
        JLabel qr = new JLabel(new ImageIcon(Brand.scaledAfdianQr(112)));
        qr.setAlignmentX(Component.CENTER_ALIGNMENT);
        qr.setBorder(javax.swing.BorderFactory.createLineBorder(Theme.BORDER, 1, true));
        JButton goBtn = Ui.primary("前往赞助", Icons.Kind.HEART);
        goBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        goBtn.addActionListener(e -> openAfdian());
        sRight.add(qr);
        sRight.add(Box.createVerticalStrut(8));
        sRight.add(goBtn);
        support.add(sRight, BorderLayout.EAST);
        content.add(sectionLabel("赞助"));
        content.add(support);
        content.add(Box.createVerticalStrut(10));

        // ---- 开源仓库 ----
        Ui.Card repo = new Ui.Card(new BorderLayout(12, 0));
        repo.setBorder(new EmptyBorder(14, 16, 14, 14));
        repo.setAlignmentX(Component.LEFT_ALIGNMENT);
        repo.setMaximumSize(new Dimension(MAXW, 82));
        JPanel rMid = new JPanel();
        rMid.setOpaque(false);
        rMid.setLayout(new BoxLayout(rMid, BoxLayout.Y_AXIS));
        JLabel rName = Ui.label("GitHub · FengZins/Flint", 14, Font.BOLD, Theme.INK);
        rName.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel rDesc = Ui.label("MIT 协议开源，欢迎 Star、提 Issue 和反馈问题。", 12, Font.PLAIN, Theme.TEXT2);
        rDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        rMid.add(rName);
        rMid.add(Box.createVerticalStrut(4));
        rMid.add(rDesc);
        repo.add(rMid, BorderLayout.CENTER);
        JButton repoBtn = Ui.ghost("打开仓库", Icons.Kind.WORLD);
        repoBtn.addActionListener(e -> openUrl(App.GITHUB_URL));
        JPanel rRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        rRight.setOpaque(false);
        rRight.add(repoBtn);
        repo.add(rRight, BorderLayout.EAST);
        content.add(sectionLabel("开源仓库"));
        content.add(repo);
        content.add(Box.createVerticalStrut(10));

        // ---- 依赖与组件（可展开） ----
        Ui.Card deps = new Ui.Card(new BorderLayout());
        deps.setBorder(new EmptyBorder(14, 16, 14, 16));
        deps.setAlignmentX(Component.LEFT_ALIGNMENT);
        deps.setMaximumSize(new Dimension(MAXW, 10000));
        JPanel depsHead = new JPanel(new BorderLayout());
        depsHead.setOpaque(false);
        depsHead.add(Ui.label("依赖与组件", 13, Font.BOLD, Theme.INK), BorderLayout.WEST);
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(new EmptyBorder(10, 0, 0, 0));
        String[][] items = {
                {"FlatLaf 3.8", "Apache-2.0", "界面主题（FormDev Software）"},
                {"Gson 2.15.0", "Apache-2.0", "JSON 解析（Google）"},
                {"Java 17 / 25", "GPLv2+CE", "程序与服务器的运行时"},
                {"Minecraft 贴图", "26.4.1", "服务端图标，取自 Mojang 官方客户端资源"},
                {"frp（可选下载）", "Apache-2.0", "内网穿透客户端（fatedier/frp）"},
                {"字体", "系统自带", "Microsoft YaHei UI、Cascadia Mono"},
                {"下载与数据源", "第三方", "BMCLAPI、PaperMC、Purpur、getbukkit、Fabric、Modrinth、Adoptium、清华镜像、微软"},
        };
        for (String[] it : items) {
            JPanel row = new JPanel(new BorderLayout(10, 0));
            row.setOpaque(false);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.setMaximumSize(new Dimension(MAXW - 32, 24));
            JLabel n = Ui.label(it[0], 12.5f, Font.PLAIN, Theme.TEXT);
            n.setPreferredSize(new Dimension(150, 20));
            row.add(n, BorderLayout.WEST);
            JLabel ver2 = Ui.label(it[1], 12, Font.PLAIN, Theme.TEXT2);
            ver2.setPreferredSize(new Dimension(92, 20));
            JPanel mid = new JPanel(new BorderLayout(10, 0));
            mid.setOpaque(false);
            mid.add(ver2, BorderLayout.WEST);
            mid.add(Ui.label(it[2], 12, Font.PLAIN, Theme.TEXT2), BorderLayout.CENTER);
            row.add(mid, BorderLayout.CENTER);
            body.add(row);
            body.add(Box.createVerticalStrut(5));
        }
        body.setVisible(false);
        JButton toggle = Ui.ghost("展开");
        toggle.addActionListener(e -> {
            body.setVisible(!body.isVisible());
            toggle.setText(body.isVisible() ? "收起" : "展开");
            deps.revalidate();
        });
        depsHead.add(toggle, BorderLayout.EAST);
        deps.add(depsHead, BorderLayout.NORTH);
        deps.add(body, BorderLayout.CENTER);
        content.add(deps);
        content.add(Box.createVerticalStrut(14));

        // ---- 快捷操作 ----
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        btns.setOpaque(false);
        btns.setAlignmentX(Component.LEFT_ALIGNMENT);
        btns.setMaximumSize(new Dimension(MAXW, 40));
        JButton dirBtn = Ui.ghost("打开数据目录", Icons.Kind.FOLDER);
        dirBtn.addActionListener(e -> host.openDataDir());
        JButton dlBtn = Ui.ghost("下载 Java", Icons.Kind.DOWNLOAD);
        dlBtn.addActionListener(e -> host.downloadJavaFlow(0, info -> {
        }));
        btns.add(dirBtn);
        btns.add(dlBtn);
        content.add(btns);

        add(content);
    }

    private static JLabel sectionLabel(String text) {
        JLabel l = Ui.label(text, 13, Font.BOLD, Theme.INK);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(new EmptyBorder(0, 2, 8, 0));
        l.setMaximumSize(new Dimension(MAXW, 30));
        return l;
    }

    private JPanel card(String title, String[][] rows) {
        Ui.Card c = new Ui.Card(new BorderLayout());
        c.setBorder(new EmptyBorder(14, 16, 14, 16));
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        c.setMaximumSize(new Dimension(MAXW, 10000));
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel t = Ui.label(title, 13, Font.BOLD, Theme.INK);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(t);
        box.add(Box.createVerticalStrut(8));
        for (String[] row : rows) {
            boolean note = row.length > 1 && "note".equals(row[1]);
            JLabel p = new JLabel("<html><body>" + row[0] + "</body></html>");
            p.setFont(Theme.ui(note ? 12 : 13, Font.PLAIN));
            p.setForeground(note ? Theme.TEXT3 : Theme.TEXT2);
            p.setAlignmentX(Component.LEFT_ALIGNMENT);
            box.add(p);
            box.add(Box.createVerticalStrut(6));
        }
        c.add(box, BorderLayout.CENTER);
        return c;
    }

    private void openAfdian() {
        String url = App.settings().afdianUrl;
        if (url == null || url.isBlank()) {
            url = App.AFDIAN_URL;
        }
        openUrl(url);
    }

    private void openUrl(String url) {
        try {
            Desktop.getDesktop().browse(new URI(url));
        } catch (Exception ex) {
            host.showError("无法打开链接：" + url);
        }
    }
}
