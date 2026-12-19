import mcs.ui.MainFrame;
import mcs.ui.Theme;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class UiHarness {
    static MainFrame frame;
    static Path outDir;
    static Path fakeDir;
    static int failures = 0;
    static boolean online = Boolean.getBoolean("flint.online");

    public static void main(String[] args) throws Exception {
        outDir = Paths.get(args[0]);
        fakeDir = Paths.get(args[1]);
        Files.createDirectories(outDir);
        Theme.install();
        SwingUtilities.invokeAndWait(() -> {
            frame = new MainFrame();
            frame.setLocation(-4000, -4000);
            frame.setVisible(true);
        });
        Thread.sleep(2600);
        shotWindow("ui-01-home", frame);
        check("starts on home page", hasLabel(frame, "快捷操作") && findByClass(frame, "InstanceRow") != null);
        check("home is clean (no core showcase)", !hasLabel(frame, "支持的核心"));
        check("home lists 3 instances", findRows().size() == 3);
        JComponent row = findByClass(frame, "InstanceRow");
        check("home has instance rows", row != null);
        if (row != null) {
            SwingUtilities.invokeAndWait(() -> clickComponent(row));
            Thread.sleep(500);
            JButton enter = findButton(frame, "进入实例");
            check("home preview has 进入实例 button", enter != null);
            if (enter != null) {
                SwingUtilities.invokeLater(enter::doClick);
                Thread.sleep(800);
            }
        }
        check("clicking row opens instance", hasLabel(frame, "生存服"));

        // 回主页选第 3 个（小游戏服，假服务端）再进入
        clickNav("主页");
        Thread.sleep(800);
        List<JComponent> rows = findRows();
        if (rows.size() >= 3) {
            JComponent r3 = rows.get(2);
            SwingUtilities.invokeAndWait(() -> clickComponent(r3));
            Thread.sleep(500);
            JButton enter3 = findButton(frame, "进入实例");
            if (enter3 != null) {
                SwingUtilities.invokeLater(enter3::doClick);
            }
            Thread.sleep(800);
        }
        check("title switched to 小游戏服", hasLabel(frame, "小游戏服"));
        check("5 tabs exist", findTab(frame, "控制台") != null && findTab(frame, "配置") != null
                && findTab(frame, "备份") != null && findTab(frame, "插件") != null && findTab(frame, "穿透") != null);
        shotWindow("ui-02-console", frame);

        // 启动 → EULA → 运行中
        JButton start = findButton(frame, "启动");
        check("start button exists", start != null);
        SwingUtilities.invokeLater(start::doClick);
        JDialog eula = waitDialog(frame, 4000);
        check("eula dialog shown", eula != null);
        if (eula != null) {
            shotWindow("ui-03-dialog", eula);
            JButton agree = findButtonIn(eula, "同意并启动");
            check("eula agree button exists", agree != null);
            if (agree != null) {
                SwingUtilities.invokeLater(agree::doClick);
            }
        }
        Thread.sleep(4200);
        shotWindow("ui-04-running", frame);
        JButton stop = findButton(frame, "停止");
        check("running: 停止 button visible", stop != null && stop.isShowing());
        JButton restart = findButton(frame, "重启");
        check("running: 重启 button visible", restart != null && restart.isShowing());

        // 配置页（运行中锁定）
        clickTab("配置");
        Thread.sleep(650);
        shotWindow("ui-05-settings-locked", frame);
        boolean anyEnabled = false;
        for (JTextField f : findAll(frame, JTextField.class)) {
            if (f.isShowing() && f.isEnabled()) {
                anyEnabled = true;
                break;
            }
        }
        check("settings locked while running", !anyEnabled);

        // 备份页：运行中创建备份
        clickTab("备份");
        Thread.sleep(650);
        JButton backupBtn = findButton(frame, "立即备份");
        check("backup button exists", backupBtn != null);
        if (backupBtn != null) {
            SwingUtilities.invokeLater(backupBtn::doClick);
        }
        Thread.sleep(1800);
        shotWindow("ui-06-backup", frame);
        check("backup zip created", countZips(fakeDir.resolve("backups")) == 1);
        JButton restoreBtn = findButton(frame, "恢复");
        check("restore disabled while running", restoreBtn != null && !restoreBtn.isEnabled());

        // 插件页：搜索并安装
        clickTab("插件");
        Thread.sleep(650);
        shotWindow("ui-07-content-initial", frame);
        JButton chip = findButton(frame, "LuckPerms");
        check("plugin suggestion chip exists", chip != null);
        if (chip != null) {
            SwingUtilities.invokeLater(chip::doClick);
        }
        Thread.sleep(3500);
        shotWindow("ui-08-content-results", frame);
        JButton install = findButton(frame, "安装");
        check("plugin search returned install button", install != null);
        if (install != null) {
            SwingUtilities.invokeLater(install::doClick);
            JDialog task = waitDialog(frame, 12000);
            long deadline = System.currentTimeMillis() + 90000;
            while (task != null && task.isVisible() && System.currentTimeMillis() < deadline) {
                Thread.sleep(300);
            }
            if (task != null && task.isVisible()) {
                JDialog stuck = task;
                SwingUtilities.invokeAndWait(stuck::dispose);
            }
            Thread.sleep(600);
            check("plugin installed into plugins/", countJars(fakeDir.resolve("plugins")) >= 1);
            shotWindow("ui-09-content-installed", frame);
        }

        // 回到控制台并停止
        clickTab("控制台");
        Thread.sleep(500);
        JButton stop2 = findButton(frame, "停止");
        if (stop2 != null) {
            SwingUtilities.invokeLater(stop2::doClick);
        }
        Thread.sleep(2600);
        shotWindow("ui-10-stopped", frame);
        JButton startAgain = findButton(frame, "启动");
        check("stopped: 启动 button visible", startAgain != null && startAgain.isShowing());

        // 备份恢复
        clickTab("备份");
        Thread.sleep(500);
        Path worldFile = fakeDir.resolve("world").resolve("level.dat");
        Files.deleteIfExists(worldFile);
        JButton restore = findButton(frame, "恢复");
        check("restore enabled after stop", restore != null && restore.isEnabled());
        if (restore != null) {
            SwingUtilities.invokeLater(restore::doClick);
            JDialog confirm = waitDialog(frame, 4000);
            check("restore confirm dialog shown", confirm != null);
            if (confirm != null) {
                shotWindow("ui-10b-restore-confirm", confirm);
                JButton yes = findButtonIn(confirm, "恢复");
                if (yes != null) {
                    SwingUtilities.invokeLater(yes::doClick);
                }
            }
            Thread.sleep(2000);
            check("restore brought world back", Files.isRegularFile(worldFile));
        }
        shotWindow("ui-11-backup-restored", frame);

        // 配置页（未锁定）
        clickTab("配置");
        Thread.sleep(600);
        shotWindow("ui-12-settings", frame);

        // 穿透页：UPnP + FRP 控件
        clickTab("穿透");
        Thread.sleep(700);
        shotWindow("ui-19-tunnel", frame);
        check("tunnel has upnp & frp controls", findButton(frame, "添加映射") != null && findButton(frame, "移除映射") != null
                && findButton(frame, "启动穿透") != null && findButton(frame, "检测公网 IP") != null);
        JButton mapBtn = findButton(frame, "添加映射");
        if (mapBtn != null) {
            SwingUtilities.invokeLater(mapBtn::doClick);
            Thread.sleep(4500);
            shotWindow("ui-19b-tunnel-upnp", frame);
        }

        // 顶栏导航：设置 / 关于 / 主页
        Component navSettings = findNav("设置");
        Component navAbout = findNav("关于");
        Component navHome = findNav("主页");
        check("top nav has 主页/设置/关于", navSettings != null && navAbout != null && navHome != null);
        if (navSettings != null) {
            SwingUtilities.invokeAndWait(() -> clickComponent(navSettings));
            Thread.sleep(750);
            check("global settings page shown", findButton(frame, "保存设置") != null);
            check("settings has no sponsor field", !hasLabel(frame, "赞助") && !hasLabel(frame, "爱发电主页链接"));
            shotWindow("ui-13-global-settings", frame);
            // 下载 Java 选择框：点 X 应能关闭
            JButton dl = findButton(frame, "下载 Java…");
            check("download java button on settings", dl != null);
            if (dl != null) {
                JButton dlb = dl;
                SwingUtilities.invokeLater(dlb::doClick);
                JDialog choice = waitDialog(frame, 4000);
                check("java choice dialog shown", choice != null);
                if (choice != null) {
                    shotWindow("ui-13b-java-choice", choice);
                    SwingUtilities.invokeAndWait(() -> choice.dispatchEvent(new WindowEvent(choice, WindowEvent.WINDOW_CLOSING)));
                    Thread.sleep(500);
                    check("java choice dialog closes via X", !choice.isVisible());
                }
            }
            JButton save = findButton(frame, "保存设置");
            if (save != null) {
                SwingUtilities.invokeLater(save::doClick);
            }
            Thread.sleep(600);
            check("settings file saved", Files.isRegularFile(Paths.get(System.getProperty("mcs.home"), "settings.properties")));
        }
        if (navAbout != null) {
            SwingUtilities.invokeAndWait(() -> clickComponent(navAbout));
            Thread.sleep(700);
            check("about page shown", hasLabel(frame, "版本 " + mcs.App.VERSION));
            check("about shows contributors & sponsor", hasLabel(frame, "贡献者") && hasLabel(frame, "赞助")
                    && hasLabel(frame, "依赖与组件") && findButton(frame, "前往赞助") != null && findButton(frame, "爱发电主页") != null);
            shotWindow("ui-14-about", frame);
            JButton expand = findButton(frame, "展开");
            check("about deps collapsed by default", expand != null);
            if (expand != null) {
                SwingUtilities.invokeLater(expand::doClick);
                Thread.sleep(500);
                check("deps expanded", findButton(frame, "收起") != null && hasLabel(frame, "FlatLaf 3.8"));
                shotWindow("ui-14b-about-deps", frame);
            }
        }
        if (navHome != null) {
            SwingUtilities.invokeAndWait(() -> clickComponent(navHome));
            Thread.sleep(800);
            check("home nav returns home", findByClass(frame, "InstanceRow") != null && hasLabel(frame, "快捷操作"));
        }

        // 新建实例向导：步骤 1 → 2 → 3 → 安装 Folia
        JButton newBtn = findButton(frame, "新建实例");
        check("new instance button exists", newBtn != null);
        if (newBtn != null) {
            JButton nb = newBtn;
            SwingUtilities.invokeLater(nb::doClick);
            JDialog nd = waitDialog(frame, 4000);
            check("wizard dialog shown", nd != null);
            if (nd != null) {
                Thread.sleep(900);
                shotWindow("ui-15-wizard-1", nd);
                javax.swing.JTextField nf = null;
                for (JTextField f : findAll(nd, JTextField.class)) {
                    if ("我的服务器".equals(f.getText())) {
                        nf = f;
                        break;
                    }
                }
                check("wizard has name field", nf != null);
                if (nf != null) {
                    JTextField field = nf;
                    SwingUtilities.invokeAndWait(() -> field.setText("测试Folia服"));
                }
                JComponent grid = findByClass(nd, "CoreGrid");
                check("core grid exists", grid != null);
                if (grid != null) {
                    SwingUtilities.invokeAndWait(() -> clickCell(grid, 3));
                }
                Thread.sleep(2200);
                shotWindow("ui-15b-wizard-1-folia", nd);
                System.out.println("DBG-wizard nd=" + nd.getTitle() + " vis=" + nd.isVisible() + " showing=" + nd.isShowing() + " size=" + nd.getSize() + " loc=" + nd.getLocation());
                StringBuilder dbgB = new StringBuilder();
                for (JButton b : findAll(nd, JButton.class)) if (b.isShowing()) dbgB.append('[').append(b.getText()).append(']');
                System.out.println("DBG-wizard buttons=" + dbgB);
                for (Window w : Window.getWindows()) if (w.isVisible()) System.out.println("DBG-win " + w.getClass().getSimpleName() + " " + (w instanceof JDialog dd ? dd.getTitle() : ""));
                JButton next = findButtonIn(nd, "下一步");
                check("wizard next button exists", next != null);
                if (next != null) {
                    JButton n1 = next;
                    SwingUtilities.invokeLater(n1::doClick);
                }
                Thread.sleep(800);
                shotWindow("ui-16-wizard-2", nd);
                JButton next2 = findButtonIn(nd, "下一步");
                if (next2 != null) {
                    JButton n2 = next2;
                    SwingUtilities.invokeLater(n2::doClick);
                }
                Thread.sleep(800);
                shotWindow("ui-17-wizard-3", nd);
                JButton create = findButtonIn(nd, "创建并安装");
                check("wizard create button exists", create != null);
                if (create != null) {
                    JButton c1 = create;
                    SwingUtilities.invokeLater(c1::doClick);
                    Thread.sleep(500);
                    check("wizard blocks without EULA", hasLabel(nd, "需要先同意 Minecraft EULA 才能开服。"));
                    if (!online) {
                        // 默认跳过真实下载安装（大文件且最新核心需高版本 Java），用 -Dflint.online=true 开启完整在线回归
                        System.out.println("SKIP wizard online install (enable with -Dflint.online=true)");
                        SwingUtilities.invokeAndWait(nd::dispose);
                    } else {
                    javax.swing.JCheckBox eulaBox = null;
                    for (javax.swing.JCheckBox cb : findAll(nd, javax.swing.JCheckBox.class)) {
                        if (cb.getText() != null && cb.getText().contains("Minecraft EULA")) {
                            eulaBox = cb;
                            break;
                        }
                    }
                    if (eulaBox != null) {
                        javax.swing.JCheckBox eb = eulaBox;
                        SwingUtilities.invokeAndWait(eb::doClick);
                    }
                    JButton create2 = findButtonIn(nd, "创建并安装");
                    if (create2 != null) {
                        JButton c2 = create2;
                        SwingUtilities.invokeLater(c2::doClick);
                    }
                    long deadline = System.currentTimeMillis() + 90000;
                    while (System.currentTimeMillis() < deadline && !hasLabel(frame, "测试Folia服")) {
                        Thread.sleep(400);
                    }
                    check("wizard installed folia instance", hasLabel(frame, "测试Folia服"));
                    shotWindow("ui-18-wizard-installed", frame);
                    check("instances.properties updated", new String(Files.readAllBytes(Paths.get(System.getProperty("mcs.home"), "instances.properties")), java.nio.charset.StandardCharsets.UTF_8).contains("测试Folia服"));
                    }
                }
            }
        }
        Thread.sleep(400);
        System.out.println(failures == 0 ? "UI HARNESS PASS" : ("UI HARNESS FAILURES=" + failures));
        System.exit(failures == 0 ? 0 : 1);
    }

    static Component findNav(String text) {
        for (JComponent c : findAll(frame, JComponent.class)) {
            if (c.getClass().getSimpleName().equals("NavTab")) {
                try {
                    Field f = c.getClass().getDeclaredField("text");
                    f.setAccessible(true);
                    if (text.equals(f.get(c))) {
                        return c;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    static void clickNav(String text) throws Exception {
        Component c = findNav(text);
        if (c != null) {
            SwingUtilities.invokeAndWait(() -> clickComponent(c));
        }
    }

    static List<JComponent> findRows() {
        List<JComponent> out = new ArrayList<>();
        for (JComponent c : findAll(frame, JComponent.class)) {
            if (c.getClass().getSimpleName().equals("InstanceRow") && c.isShowing()) {
                out.add(c);
            }
        }
        return out;
    }

    static long countZips(Path dir) throws Exception {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (java.util.stream.Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".zip")).count();
        }
    }

    static long countJars(Path dir) throws Exception {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (java.util.stream.Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".jar")).count();
        }
    }

    static void clickCell(JComponent grid, int idx) {
        int cols = 4;
        double cw = (grid.getWidth() - 8 * 3) / 4.0;
        int r = idx / cols;
        int c = idx % cols;
        int x = (int) (c * (cw + 8) + cw / 2);
        int y = r * (40 + 8) + 20;
        grid.dispatchEvent(new MouseEvent(grid, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1));
        grid.dispatchEvent(new MouseEvent(grid, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, x, y, 1, false, MouseEvent.BUTTON1));
    }

    static void clickTab(String text) throws Exception {
        JComponent tab = findTab(frame, text);
        if (tab != null) {
            SwingUtilities.invokeAndWait(() -> clickComponent(tab));
        }
    }

    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + name);
        if (!ok) {
            failures++;
        }
    }

    static void shotWindow(String name, Window w) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                int width = w.getWidth();
                int height = w.getHeight();
                BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, width, height);
                w.paintAll(g);
                g.dispose();
                ImageIO.write(img, "png", new File(outDir.toFile(), name + ".png"));
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    static JDialog waitDialog(Window owner, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (Window w : Window.getWindows()) {
                if (w != owner && w instanceof JDialog d && d.isVisible()) {
                    // 等弹窗自带的滑入动画结束，再把弹窗移出屏幕，避免被外部误操作
                    Thread.sleep(650);
                    SwingUtilities.invokeAndWait(() -> d.setLocation(-5000, -5000));
                    Thread.sleep(120);
                    return d;
                }
            }
            Thread.sleep(100);
        }
        return null;
    }

    static void clickComponent(Component c) {
        c.dispatchEvent(new MouseEvent(c, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false, MouseEvent.BUTTON1));
    }

    static <T extends Component> T find(Container root, Class<T> type) {
        List<T> all = findAll(root, type);
        return all.isEmpty() ? null : all.get(0);
    }

    static <T extends Component> List<T> findAll(Component root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out;
    }

    static <T extends Component> void collect(Component c, Class<T> type, List<T> out) {
        if (type.isInstance(c)) {
            out.add(type.cast(c));
        }
        if (c instanceof Container ct) {
            for (Component ch : ct.getComponents()) {
                collect(ch, type, out);
            }
        }
    }

    static JButton findButton(Component root, String text) {
        for (JButton b : findAll(root, JButton.class)) {
            if (text.equals(b.getText()) && b.isShowing()) {
                return b;
            }
        }
        return null;
    }

    static JButton findButtonIn(JDialog w, String text) {
        return findButton(w.getContentPane(), text);
    }

    static boolean hasLabel(Component root, String text) {
        for (JLabel l : findAll(root, JLabel.class)) {
            if (text.equals(l.getText()) && l.isShowing()) {
                return true;
            }
        }
        return false;
    }

    static JComponent findByClass(Component root, String simpleName) {
        for (Component c : findAll(root, JComponent.class)) {
            if (c.getClass().getSimpleName().equals(simpleName) && c.isShowing()) {
                return (JComponent) c;
            }
        }
        return null;
    }

    static JComponent findTab(Component root, String text) {
        for (Component c : findAll(root, JComponent.class)) {
            if (c.getClass().getName().endsWith("TabButton")) {
                try {
                    Field f = c.getClass().getDeclaredField("text");
                    f.setAccessible(true);
                    if (text.equals(f.get(c))) {
                        return (JComponent) c;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }
}
