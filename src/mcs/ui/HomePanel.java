package mcs.ui;

import mcs.core.Instance;
import mcs.core.ServerProcess;
import mcs.core.ServerProperties;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * 主页：左侧列表 + 右侧展示面板（参考宇树官网的产品页版式）。
 */
public class HomePanel extends JPanel {
    private final MainFrame host;
    private final JPanel leftBox = new JPanel();
    private final PreviewPanel preview = new PreviewPanel();
    private String selectedId;

    public HomePanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout(30, 0));
        setBorder(new EmptyBorder(24, 40, 26, 40));

        JPanel left = new JPanel(new BorderLayout());
        left.setOpaque(false);
        left.setPreferredSize(new Dimension(276, 0));
        leftBox.setOpaque(false);
        leftBox.setLayout(new BoxLayout(leftBox, BoxLayout.Y_AXIS));
        leftBox.setBorder(new EmptyBorder(2, 0, 2, 0));
        JScrollPane ls = new JScrollPane(leftBox);
        ls.setBorder(null);
        ls.setOpaque(false);
        ls.getViewport().setOpaque(false);
        ls.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        ls.getVerticalScrollBar().setUnitIncrement(16);
        Ui.smoothScroll(ls);
        left.add(ls, BorderLayout.CENTER);
        add(left, BorderLayout.WEST);

        preview.setOpaque(false);
        add(preview, BorderLayout.CENTER);

        refresh();
    }

    public void refresh() {
        List<Instance> all = host.instances();
        boolean exists = false;
        for (Instance i : all) {
            if (i.id.equals(selectedId)) {
                exists = true;
                break;
            }
        }
        if (!exists) {
            selectedId = all.isEmpty() ? null : all.get(0).id;
        }
        leftBox.removeAll();

        List<Instance> active = new ArrayList<>();
        List<Instance> rest = new ArrayList<>();
        for (Instance i : all) {
            if (host.stateOf(i) != ServerProcess.State.STOPPED) {
                active.add(i);
            } else {
                rest.add(i);
            }
        }
        if (all.isEmpty()) {
            leftBox.add(section("实例"));
            JLabel hint = Ui.label("还没有实例", 13, Font.PLAIN, Theme.TEXT3);
            hint.setAlignmentX(Component.LEFT_ALIGNMENT);
            hint.setBorder(new EmptyBorder(4, 10, 4, 8));
            leftBox.add(hint);
        } else {
            if (!active.isEmpty()) {
                leftBox.add(section("运行中"));
                for (Instance i : active) {
                    leftBox.add(new InstanceRow(i));
                }
                leftBox.add(Box.createVerticalStrut(12));
            }
            if (!rest.isEmpty()) {
                leftBox.add(section(active.isEmpty() ? "实例" : "已停止"));
                for (Instance i : rest) {
                    leftBox.add(new InstanceRow(i));
                }
            }
        }

        leftBox.add(Box.createVerticalStrut(22));
        leftBox.add(section("快捷操作"));
        leftBox.add(new LinkRow("新建实例", Icons.Kind.PLUS, host::openNewInstance));
        leftBox.add(new LinkRow("导入整合包", Icons.Kind.BACKUP, host::importModpack));
        leftBox.add(new LinkRow("下载 Java", Icons.Kind.DOWNLOAD, () -> host.downloadJavaFlow(0, info -> {
        })));
        leftBox.add(new LinkRow("打开数据目录", Icons.Kind.FOLDER, host::openDataDir));

        leftBox.revalidate();
        leftBox.repaint();

        Instance sel = null;
        for (Instance i : all) {
            if (i.id.equals(selectedId)) {
                sel = i;
                break;
            }
        }
        preview.setInstance(sel);
    }

    private JLabel section(String text) {
        JLabel l = Ui.label(text, 12, Font.PLAIN, Theme.TEXT3);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(new EmptyBorder(8, 10, 6, 8));
        l.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        return l;
    }

    private void select(String id) {
        if (!id.equals(selectedId)) {
            selectedId = id;
            for (Component c : leftBox.getComponents()) {
                if (c instanceof InstanceRow r) {
                    r.animateSelection(r.inst.id.equals(selectedId));
                }
            }
            Instance sel = null;
            for (Instance i : host.instances()) {
                if (i.id.equals(selectedId)) {
                    sel = i;
                    break;
                }
            }
            preview.setInstance(sel);
        }
    }

    private String statusText(ServerProcess.State st) {
        switch (st) {
            case STARTING:
                return "启动中…";
            case RUNNING:
                return "运行中";
            case STOPPING:
                return "正在停止…";
            default:
                return "未启动";
        }
    }

    private class InstanceRow extends JComponent {
        final Instance inst;
        private final java.awt.image.BufferedImage icon;
        private final boolean hasIcon;
        private float hoverA = 0f;
        private float selA;
        private Anim.Animator hoverAnim;
        private Anim.Animator selAnim;

        InstanceRow(Instance inst) {
            this.inst = inst;
            this.hasIcon = InstanceIcons.hasCustomIcon(inst);
            this.icon = hasIcon ? InstanceIcons.load(inst, 26) : null;
            this.selA = inst.id.equals(selectedId) ? 1f : 0f;
            setPreferredSize(new Dimension(260, 48));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    select(inst.id);
                    if (e.getClickCount() >= 2) {
                        host.openInstanceInUi(inst);
                    }
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    animateHover(1f);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    animateHover(0f);
                }
            });
        }

        private void animateHover(float target) {
            if (hoverAnim != null) {
                hoverAnim.cancel();
            }
            float from = hoverA;
            hoverAnim = Anim.animate(130, Anim.EASE_OUT, p -> {
                hoverA = (float) (from + (target - from) * p);
                repaint();
            });
        }

        void animateSelection(boolean selected) {
            float target = selected ? 1f : 0f;
            if (Math.abs(selA - target) < 0.01f) {
                return;
            }
            if (selAnim != null) {
                selAnim.cancel();
            }
            float from = selA;
            selAnim = Anim.animate(180, Anim.STANDARD, p -> {
                selA = (float) (from + (target - from) * p);
                repaint();
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth();
            int h = getHeight();
            float hv = hoverA * (1f - selA);
            if (hv > 0.01f) {
                g2.setColor(new Color(247, 247, 249, Math.round(hv * 255)));
                g2.fill(new RoundRectangle2D.Float(10, 2, w - 10, h - 4, 18, 18));
            }
            if (selA > 0.01f) {
                g2.setColor(new Color(238, 240, 244, Math.round(selA * 255)));
                g2.fill(new RoundRectangle2D.Float(10, 2, w - 10, h - 4, 18, 18));
                g2.setColor(new Color(10, 10, 11, Math.round(selA * 255)));
                float barH = 7f + 11f * selA;
                g2.fill(new RoundRectangle2D.Float(2, (h - barH) / 2f, 3f, barH, 3f, 3f));
            }
            int textX = Math.round(22 + selA * 2f);
            if (hasIcon && icon != null) {
                g2.drawImage(icon, Math.round(19 + selA * 2f), (h - 26) / 2, null);
                textX = Math.round(53 + selA * 2f);
            }
            g2.setFont(Theme.ui(14, Font.PLAIN));
            g2.setColor(mix(new Color(0x3f3f46), Theme.INK, selA));
            java.awt.FontMetrics fm = g2.getFontMetrics();
            g2.drawString(ellipsize(inst.name, fm, w - textX - 30), textX, (h - fm.getHeight()) / 2 + fm.getAscent() - 1);
            ServerProcess.State st = host.stateOf(inst);
            Color dot;
            switch (st) {
                case RUNNING -> dot = Theme.GREEN;
                case STARTING, STOPPING -> dot = Theme.AMBER;
                default -> dot = new Color(0xd4d4d8);
            }
            g2.setColor(dot);
            g2.fillOval(w - 22, (h - 7) / 2, 7, 7);
            g2.dispose();
        }
    }

    private class LinkRow extends JComponent {
        private final String text;
        private final Icons.Kind icon;
        private final Runnable onClick;
        private float hoverA;
        private Anim.Animator hoverAnim;

        LinkRow(String text, Icons.Kind icon, Runnable onClick) {
            this.text = text;
            this.icon = icon;
            this.onClick = onClick;
            setPreferredSize(new Dimension(260, 38));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            setAlignmentX(Component.LEFT_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    LinkRow.this.onClick.run();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    animateHover(1f);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    animateHover(0f);
                }
            });
        }

        private void animateHover(float target) {
            if (hoverAnim != null) {
                hoverAnim.cancel();
            }
            float from = hoverA;
            hoverAnim = Anim.animate(130, Anim.EASE_OUT, p -> {
                hoverA = (float) (from + (target - from) * p);
                repaint();
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth();
            int h = getHeight();
            if (hoverA > 0.005f) {
                g2.setColor(new Color(247, 247, 248, Math.round(hoverA * 255)));
                g2.fill(new RoundRectangle2D.Float(0, 1, w, h - 2, 14, 14));
            }
            Color fg = mix(Theme.TEXT2, Theme.INK, hoverA);
            int shift = Math.round(hoverA * 2f);
            Icons.of(icon, 16, fg).paintIcon(this, g2, 10 + shift, (h - 16) / 2);
            g2.setFont(Theme.ui(13, Font.PLAIN));
            g2.setColor(fg);
            java.awt.FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, 36 + shift, (h - fm.getHeight()) / 2 + fm.getAscent() - 1);
            g2.dispose();
        }
    }

    private static Color mix(Color a, Color b, float t) {
        float p = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * p),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * p),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * p));
    }

    private static String ellipsize(String s, java.awt.FontMetrics fm, int max) {
        if (s == null) {
            return "";
        }
        if (fm.stringWidth(s) <= max) {
            return s;
        }
        String t = s;
        while (t.length() > 1 && fm.stringWidth(t + "…") > max) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "…";
    }

    /**
     * 右侧展示面板：浅灰圆角大面板，居中展示选中实例的信息与操作。
     */
    private class PreviewPanel extends CrossFade {
        private String shownId;
        private boolean initialized;

        PreviewPanel() {
            super(new GridBagLayout());
        }

        void setInstance(Instance inst) {
            String nextId = inst == null ? null : inst.id;
            boolean changed = !java.util.Objects.equals(shownId, nextId);
            if (initialized && changed) {
                capture();
            }
            removeAll();
            JPanel box = new JPanel();
            box.setOpaque(false);
            box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

            if (inst == null) {
                BrandIcon brand = new BrandIcon(78);
                brand.setAlignmentX(Component.CENTER_ALIGNMENT);
                JLabel t = Ui.label("还没有实例", 17, Font.BOLD, Theme.INK);
                t.setAlignmentX(Component.CENTER_ALIGNMENT);
                JLabel s = Ui.label("选好核心和版本，新建一个实例就能开服。", 13, Font.PLAIN, Theme.TEXT2);
                s.setAlignmentX(Component.CENTER_ALIGNMENT);
                JButton b = Ui.primary("新建实例", Icons.Kind.PLUS);
                b.setAlignmentX(Component.CENTER_ALIGNMENT);
                b.addActionListener(e -> host.openNewInstance());
                box.add(brand);
                box.add(Box.createVerticalStrut(16));
                box.add(t);
                box.add(Box.createVerticalStrut(8));
                box.add(s);
                box.add(Box.createVerticalStrut(22));
                box.add(b);
            } else {
                JLabel ic = null;
                if (InstanceIcons.hasCustomIcon(inst)) {
                    ic = new JLabel(new ImageIcon(InstanceIcons.load(inst, 52)));
                    ic.setAlignmentX(Component.CENTER_ALIGNMENT);
                }
                JLabel name = Ui.label(inst.name, 22, Font.BOLD, Theme.INK);
                name.setAlignmentX(Component.CENTER_ALIGNMENT);
                String port = "25565";
                try {
                    port = ServerProperties.load(Paths.get(inst.dir).resolve("server.properties")).getOrDefault("server-port", "25565");
                } catch (Exception ignored) {
                }
                JLabel meta = Ui.label(inst.coreType().label + " " + inst.mcVersion + " · 端口 " + port + " · " + host.javaSummary(inst),
                        13, Font.PLAIN, Theme.TEXT2);
                meta.setAlignmentX(Component.CENTER_ALIGNMENT);
                ServerProcess.State st = host.stateOf(inst);
                Color sc;
                switch (st) {
                    case RUNNING -> sc = Theme.GREEN;
                    case STARTING, STOPPING -> sc = Theme.AMBER;
                    default -> sc = Theme.TEXT3;
                }
                JLabel status = Ui.label(statusText(st), 12, Font.PLAIN, sc);
                status.setAlignmentX(Component.CENTER_ALIGNMENT);

                JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
                btns.setOpaque(false);
                btns.setAlignmentX(Component.CENTER_ALIGNMENT);
                JButton enter = Ui.primary("进入实例", Icons.Kind.TERMINAL);
                enter.addActionListener(e -> host.openInstanceInUi(inst));
                JButton toggle;
                if (st == ServerProcess.State.STOPPED) {
                    toggle = Ui.outline("启动", Icons.Kind.PLAY);
                    toggle.addActionListener(e -> host.startInstance(inst));
                } else if (st == ServerProcess.State.STOPPING) {
                    toggle = Ui.outline("停止中…");
                    toggle.setEnabled(false);
                } else {
                    toggle = Ui.outline("停止", Icons.Kind.STOP);
                    toggle.addActionListener(e -> host.stopInstance(inst));
                }
                btns.add(enter);
                btns.add(toggle);

                if (ic != null) {
                    box.add(ic);
                    box.add(Box.createVerticalStrut(14));
                }
                box.add(name);
                box.add(Box.createVerticalStrut(7));
                box.add(meta);
                box.add(Box.createVerticalStrut(10));
                box.add(status);
                box.add(Box.createVerticalStrut(22));
                box.add(btns);
            }
            add(box);
            shownId = nextId;
            revalidate();
            if (initialized && changed) {
                transition(200, 0, 8);
            }
            initialized = true;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0xf5f6f7));
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 32, 32));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * 应用图标（圆角白底 + 细边框，白底页面上也能看清轮廓）。
     */
    public static class BrandIcon extends JComponent {
        private final int size;

        public BrandIcon(int size) {
            this.size = size;
            setPreferredSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.drawImage(Brand.scaledIcon(size), 0, 0, null);
            g2.setColor(new Color(0xe4e4e7));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, size - 1f, size - 1f, size * 0.42f, size * 0.42f));
            g2.dispose();
        }
    }
}
