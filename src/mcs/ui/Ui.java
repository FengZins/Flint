package mcs.ui;

import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.ScrollPaneConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.text.JTextComponent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

public final class Ui {
    public static final Color CLEAR = new Color(0, 0, 0, 0);

    private Ui() {
    }

    // ---------- 按钮（自绘 + 悬停过渡动画） ----------

    public static JButton primary(String text) {
        return new SoftButton(text, Theme.INK, Theme.INK_HOVER, Theme.INK_PRESSED, Color.WHITE,
                Theme.BORDER, new Color(0xa1a1aa), null, null, null, 6, 16);
    }

    public static JButton ghost(String text) {
        return new SoftButton(text, CLEAR, Theme.HOVER, Theme.BORDER, Theme.TEXT,
                CLEAR, new Color(0xa1a1aa), null, null, null, 6, 12);
    }

    public static JButton outline(String text) {
        return new SoftButton(text, Theme.BG, new Color(0xfafafa), Theme.HOVER, Theme.TEXT,
                new Color(0xfafafa), new Color(0xa1a1aa), Theme.BORDER, new Color(0xd4d4d8), new Color(0xececef), 6, 14);
    }

    public static JButton danger(String text) {
        return new SoftButton(text, CLEAR, new Color(0xfef2f2), new Color(0xfee2e2), Theme.RED,
                CLEAR, new Color(0xd4d4d8), null, null, null, 6, 12);
    }

    public static JButton primary(String text, Icons.Kind icon) {
        JButton b = primary(text);
        setButtonIcon(b, icon, Color.WHITE, new Color(0xa1a1aa), 15);
        return b;
    }

    public static JButton ghost(String text, Icons.Kind icon) {
        JButton b = ghost(text);
        setButtonIcon(b, icon, Theme.TEXT, Theme.TEXT3, 15);
        return b;
    }

    public static JButton outline(String text, Icons.Kind icon) {
        JButton b = outline(text);
        setButtonIcon(b, icon, Theme.TEXT, Theme.TEXT3, 15);
        return b;
    }

    public static JButton danger(String text, Icons.Kind icon) {
        JButton b = danger(text);
        setButtonIcon(b, icon, Theme.RED, new Color(0xd4d4d8), 15);
        return b;
    }

    public static void setButtonIcon(JButton b, Icons.Kind kind, Color color, Color disabledColor) {
        setButtonIcon(b, kind, color, disabledColor, 15);
    }

    public static void setButtonIcon(JButton b, Icons.Kind kind, Color color, Color disabledColor, int size) {
        b.setIcon(Icons.of(kind, size, color));
        b.setDisabledIcon(Icons.of(kind, size, disabledColor));
        b.setIconTextGap(7);
    }

    // ---------- 输入控件 ----------

    public static void styleField(JTextComponent c) {
        c.putClientProperty(FlatClientProperties.STYLE, "arc: 8; borderWidth: 1; borderColor: #e4e4e7; focusedBorderColor: #0a0a0b;"
                + " disabledBorderColor: #ececef; focusWidth: 0; innerFocusWidth: 0; background: #ffffff; disabledBackground: #fafafa;"
                + " margin: 7,10,7,10; placeholderForeground: #9ca3af;");
        c.setFont(Theme.ui(13, Font.PLAIN));
        c.setForeground(Theme.TEXT);
        c.setCaretColor(Theme.INK);
        c.setDisabledTextColor(Theme.TEXT3);
        c.setSelectionColor(Theme.INK_HOVER);
        c.setSelectedTextColor(Color.WHITE);
    }

    public static void styleCombo(JComboBox<?> c) {
        c.putClientProperty(FlatClientProperties.STYLE, "arc: 8; borderWidth: 1; borderColor: #e4e4e7; focusedBorderColor: #0a0a0b;"
                + " disabledBorderColor: #ececef; focusWidth: 0; innerFocusWidth: 0; background: #ffffff; disabledBackground: #fafafa;"
                + " disabledForeground: #9ca3af; buttonBackground: #ffffff; buttonArrowColor: #6b7280; buttonDisabledArrowColor: #c4c4c8;"
                + " buttonHoverArrowColor: #18181b; buttonPressedArrowColor: #18181b; buttonSeparatorColor: #ffffff;"
                + " buttonDisabledSeparatorColor: #ffffff;");
        c.setFont(Theme.ui(13, Font.PLAIN));
        c.setForeground(Theme.TEXT);
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        c.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                setBorder(new EmptyBorder(5, 8, 5, 8));
                setFont(Theme.ui(13, Font.PLAIN));
                if (isSelected) {
                    setBackground(Theme.HOVER);
                    setForeground(Theme.TEXT);
                } else {
                    setBackground(Theme.BG);
                    setForeground(Theme.TEXT);
                }
                return this;
            }
        });
    }

    public static JCheckBox checkBox(String text) {
        JCheckBox c = new JCheckBox(text);
        c.setOpaque(false);
        c.setFocusPainted(false);
        c.setFont(Theme.ui(13, Font.PLAIN));
        c.setForeground(Theme.TEXT);
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return c;
    }

    public static JLabel label(String text, float size, int style, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(Theme.ui(size, style));
        l.setForeground(color);
        return l;
    }

    public static JPanel hairline() {
        JPanel p = new JPanel();
        p.setBackground(Theme.HAIRLINE);
        p.setPreferredSize(new Dimension(10, 1));
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        p.setMinimumSize(new Dimension(10, 1));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    /**
     * 圆角卡片容器（白底 + 细边框）。
     */
    public static class Card extends JPanel {
        private final int arc;

        public Card(java.awt.LayoutManager layout) {
            this(layout, 12);
        }

        public Card(java.awt.LayoutManager layout, int arc) {
            super(layout);
            this.arc = arc;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth();
            int h = getHeight();
            float d = arc * 2f;
            // 柔和底部投影，让卡片有轻微悬浮感
            g2.setColor(new Color(10, 12, 20, 13));
            g2.fill(new RoundRectangle2D.Float(2f, 3f, w - 4f, h - 3f, d, d));
            g2.setColor(new Color(10, 12, 20, 19));
            g2.fill(new RoundRectangle2D.Float(1f, 2f, w - 2f, h - 3f, d, d));
            g2.setColor(Theme.BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h - 2f, d, d));
            g2.setColor(Theme.BORDER);
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 3f, d, d));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * 圆角浅灰图标块：用于卡片/分组标题左侧。
     */
    public static class IconTile extends JComponent {
        private final Icons.Kind kind;
        private final int size;
        private final boolean dark;

        public IconTile(Icons.Kind kind, int size) {
            this(kind, size, false);
        }

        public IconTile(Icons.Kind kind, int size, boolean dark) {
            this.kind = kind;
            this.size = size;
            this.dark = dark;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int sz = Math.min(getWidth(), getHeight());
            g2.setColor(dark ? Theme.INK : new Color(0xf3f4f5));
            g2.fill(new RoundRectangle2D.Float(0, 0, sz, sz, sz * 0.34f, sz * 0.34f));
            int is = Math.round(sz * 0.56f);
            Icons.of(kind, is, dark ? Color.WHITE : new Color(0x3f3f46)).paintIcon(this, g2, (getWidth() - is) / 2, (getHeight() - is) / 2);
            g2.dispose();
        }
    }

    /**
     * 垂直滚动容器：内容随视口宽度自适应，无横向滚动条。
     */
    public static JScrollPane scroll(JPanel content, Insets padding) {
        ScrollWrap wrap = new ScrollWrap();
        wrap.setBackground(Theme.BG);
        wrap.setLayout(new java.awt.BorderLayout());
        wrap.setBorder(new EmptyBorder(padding));
        wrap.add(content, java.awt.BorderLayout.NORTH);
        JScrollPane sp = new JScrollPane(wrap);
        sp.setBorder(null);
        sp.setBackground(Theme.BG);
        sp.getViewport().setBackground(Theme.BG);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.getVerticalScrollBar().setUnitIncrement(20);
        smoothScroll(sp);
        return sp;
    }

    public static void smoothScroll(JScrollPane sp) {
        // 接管滚轮：禁用 JScrollPane 默认的滚轮滚动，避免与下面的动画滚动叠加
        sp.setWheelScrollingEnabled(false);
        javax.swing.JScrollBar bar = sp.getVerticalScrollBar();
        double[] target = {bar.getValue()};
        Anim.Animator[] running = {null};
        sp.addMouseWheelListener(e -> {
            int max = Math.max(0, bar.getMaximum() - bar.getVisibleAmount());
            if (max <= 0) {
                return;
            }
            double units = e.getUnitsToScroll();
            if (units == 0) {
                units = e.getPreciseWheelRotation() * 3;
            }
            double base = running[0] == null ? bar.getValue() : target[0];
            target[0] = Math.max(0, Math.min(max, base + units * Math.max(16, bar.getUnitIncrement())));
            if (!Anim.enabled) {
                bar.setValue((int) Math.round(target[0]));
                return;
            }
            if (running[0] != null) {
                running[0].cancel();
            }
            double from = bar.getValue();
            double to = target[0];
            running[0] = Anim.animate(260, Anim.EASE_OUT, p -> {
                bar.setValue((int) Math.round(from + (to - from) * p));
            }, () -> running[0] = null);
        });
        bar.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (running[0] != null) {
                    running[0].cancel();
                    running[0] = null;
                }
                target[0] = bar.getValue();
            }
        });
    }

    private static class ScrollWrap extends JPanel implements Scrollable {
        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 20;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Math.max(60, visibleRect.height - 60);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * 带图标、悬停变色的标签页按钮（下划线由外层 TabBar 绘制以便滑动）。
     */
    public static class TabButton extends JComponent {
        private String text;
        private final Icons.Kind iconKind;
        private final Runnable onClick;
        private boolean active;
        private boolean hover;
        private float activeA;
        private float hoverA;
        private Anim.Animator anim;

        public TabButton(String text, Icons.Kind iconKind, boolean active, Runnable onClick) {
            this.text = text;
            this.iconKind = iconKind;
            this.active = active;
            this.activeA = active ? 1f : 0f;
            this.onClick = onClick;
            setFont(Theme.ui(13, Font.PLAIN));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    TabButton.this.onClick.run();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    animateState();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    animateState();
                }
            });
        }

        private boolean hovered() {
            return hover;
        }

        private void animateState() {
            float targetActive = active ? 1f : 0f;
            float targetHover = hovered() ? 1f : 0f;
            if (anim != null) {
                anim.cancel();
            }
            float fromActive = activeA;
            float fromHover = hoverA;
            anim = Anim.animate(220, Anim.STANDARD, p -> {
                activeA = (float) (fromActive + (targetActive - fromActive) * p);
                hoverA = (float) (fromHover + (targetHover - fromHover) * p);
                repaint();
            });
        }

        public void setActive(boolean active) {
            if (this.active != active) {
                this.active = active;
                animateState();
            }
        }

        public void setText(String text) {
            if (!this.text.equals(text)) {
                this.text = text;
                revalidate();
                repaint();
            }
        }

        @Override
        public Dimension getPreferredSize() {
            int tw = getFontMetrics(getFont()).stringWidth(text);
            return new Dimension(16 + 7 + tw + 26, 38);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth();
            int h = getHeight();
            float wash = hoverA * (1f - activeA);
            if (wash > 0.005f) {
                g2.setColor(new Color(244, 244, 245, Math.round(wash * 210)));
                g2.fill(new RoundRectangle2D.Float(5, 3, w - 10, h - 7, 13, 13));
            }
            Color hoverColor = mix(Theme.TEXT2, Theme.TEXT, hoverA);
            Color fg = mix(hoverColor, Theme.INK, activeA);
            int tw = g2.getFontMetrics(getFont()).stringWidth(text);
            int contentW = 16 + 7 + tw;
            int x0 = (w - contentW) / 2;
            int iconY = (h - 16) / 2 - 1;
            Icons.of(iconKind, 16, fg).paintIcon(this, g2, x0, iconY);
            g2.setFont(getFont());
            g2.setColor(fg);
            java.awt.FontMetrics fm = g2.getFontMetrics();
            int ty = (h - fm.getHeight()) / 2 + fm.getAscent() - 1;
            g2.drawString(text, x0 + 16 + 7, ty);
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

    /**
     * 细边框分隔容器（圆角 8）。
     */
    public static JPanel bordered(java.awt.LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setOpaque(false);
        p.setBorder(BorderFactory.createLineBorder(Theme.BORDER, 1, true));
        return p;
    }

    /**
     * 顶栏导航文字标签（下划线由外层 NavBar 绘制以便滑动）。
     */
    public static class NavTab extends JComponent {
        private final String text;
        private final Runnable onClick;
        private boolean active;
        private boolean hover;
        private float hoverA;
        private float activeA;
        private Anim.Animator hoverAnim;

        public NavTab(String text, Runnable onClick) {
            this.text = text;
            this.onClick = onClick;
            setFont(Theme.ui(14, Font.PLAIN));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    NavTab.this.onClick.run();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    animateState();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    animateState();
                }
            });
        }

        private void animateState() {
            if (hoverAnim != null) {
                hoverAnim.cancel();
            }
            float fromHover = hoverA;
            float fromActive = activeA;
            float targetHover = hover ? 1f : 0f;
            float targetActive = active ? 1f : 0f;
            hoverAnim = Anim.animate(220, Anim.STANDARD, p -> {
                hoverA = (float) (fromHover + (targetHover - fromHover) * p);
                activeA = (float) (fromActive + (targetActive - fromActive) * p);
                repaint();
            });
        }

        public String getText() {
            return text;
        }

        public int textWidth() {
            return getFontMetrics(getFont()).stringWidth(text);
        }

        public void setActive(boolean active) {
            if (this.active != active) {
                this.active = active;
                animateState();
            }
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(textWidth() + 2, 54);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setFont(getFont());
            Color hoverColor = mix(Theme.TEXT2, Theme.INK, hoverA);
            g2.setColor(mix(hoverColor, Theme.INK, activeA));
            java.awt.FontMetrics fm = g2.getFontMetrics();
            String t = text;
            g2.drawString(t, (w - fm.stringWidth(t)) / 2, (h - fm.getHeight()) / 2 + fm.getAscent() - 1);
            g2.dispose();
        }
    }

    // ---------- 极简弹窗 ----------

    public static int option(Component parent, String title, String message, String[] options, int defaultIndex) {
        return Dialogs.option(parent, title, message, options, defaultIndex);
    }

    public static boolean confirm(Component parent, String title, String message, String yes, String no) {
        return Dialogs.confirm(parent, title, message, yes, no);
    }

    public static void message(Component parent, String title, String message) {
        Dialogs.message(parent, title, message);
    }
}
