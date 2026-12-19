package mcs.ui;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.function.IntConsumer;

/**
 * 网格状核心选择器：原版贴图图标 + 名称，选中块带滑动动画。
 */
public class CoreGrid extends JComponent {
    private static final int CELL_H = 40;
    private static final int GAP = 8;

    private final String[] options;
    private final BufferedImage[] icons;
    private final int cols;
    private final IntConsumer onChange;
    private int selected;
    private double ix, iy, iw, ih;
    private boolean indicatorInit;
    private int lastWidth = -1;
    private Anim.Animator anim;
    private Anim.Animator hoverAnim;
    private int hoverIndex = -1;
    private final float[] hoverA;

    public CoreGrid(String[] options, BufferedImage[] icons, int cols, int initial, IntConsumer onChange) {
        this.options = options;
        this.hoverA = new float[options.length];
        this.icons = icons;
        this.cols = cols;
        this.selected = initial;
        this.onChange = onChange;
        setFont(Theme.ui(13, Font.PLAIN));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (!isEnabled()) {
                    return;
                }
                int idx = indexAt(e.getX(), e.getY());
                if (idx >= 0 && idx != selected) {
                    select(idx, true);
                    if (CoreGrid.this.onChange != null) {
                        CoreGrid.this.onChange.accept(idx);
                    }
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                setHover(-1);
            }
        });
        addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int idx = isEnabled() ? indexAt(e.getX(), e.getY()) : -1;
                if (idx != hoverIndex) {
                    setHover(idx);
                }
            }
        });
    }

    public int getSelected() {
        return selected;
    }

    private void setHover(int idx) {
        hoverIndex = idx;
        if (hoverAnim != null) {
            hoverAnim.cancel();
        }
        float[] from = hoverA.clone();
        hoverAnim = Anim.animate(130, Anim.EASE_OUT, p -> {
            for (int i = 0; i < hoverA.length; i++) {
                float target = i == hoverIndex && isEnabled() ? 1f : 0f;
                hoverA[i] = (float) (from[i] + (target - from[i]) * p);
            }
            repaint();
        });
    }

    private int rows() {
        return (options.length + cols - 1) / cols;
    }

    private double cellW() {
        return (getWidth() - GAP * (cols - 1)) / (double) cols;
    }

    private Rectangle2D cellRect(int idx) {
        int r = idx / cols;
        int c = idx % cols;
        double cw = cellW();
        return new Rectangle2D.Double(c * (cw + GAP), r * (CELL_H + GAP), cw, CELL_H);
    }

    private int indexAt(int x, int y) {
        if (getWidth() <= 0) {
            return -1;
        }
        for (int i = 0; i < options.length; i++) {
            if (cellRect(i).contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private void snapIndicator() {
        Rectangle2D r = cellRect(selected);
        ix = r.getX();
        iy = r.getY();
        iw = r.getWidth();
        ih = r.getHeight();
        indicatorInit = true;
        lastWidth = getWidth();
    }

    public void select(int idx, boolean animate) {
        if (idx < 0 || idx >= options.length) {
            return;
        }
        selected = idx;
        if (!indicatorInit || lastWidth != getWidth()) {
            snapIndicator();
            repaint();
            return;
        }
        if (anim != null) {
            anim.cancel();
        }
        Rectangle2D r = cellRect(idx);
        if (!animate || !isShowing()) {
            ix = r.getX();
            iy = r.getY();
            iw = r.getWidth();
            ih = r.getHeight();
            repaint();
            return;
        }
        double sx = ix, sy = iy, sw = iw, sh = ih;
        anim = Anim.animate(240, Anim.SPRING, p -> {
            ix = sx + (r.getX() - sx) * p;
            iy = sy + (r.getY() - sy) * p;
            iw = sw + (r.getWidth() - sw) * p;
            ih = sh + (r.getHeight() - sh) * p;
            repaint();
        });
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        setCursor(Cursor.getPredefinedCursor(enabled ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
        if (!enabled) {
            hoverIndex = -1;
        }
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(cols * 126, rows() * CELL_H + (rows() - 1) * GAP);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (getWidth() <= 0) {
            g2.dispose();
            return;
        }
        if (!indicatorInit || lastWidth != getWidth()) {
            snapIndicator();
        }
        int n = options.length;
        for (int i = 0; i < n; i++) {
            Rectangle2D r = cellRect(i);
            Color bg;
            if (!isEnabled()) {
                bg = new Color(0xf7f7f8);
            } else {
                bg = lerp(new Color(0xf4f4f5), new Color(0xe9e9ec), hoverA[i]);
            }
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), 18, 18));
        }
        g2.setColor(isEnabled() ? Theme.INK : new Color(0xb4b4bb));
        g2.fill(new RoundRectangle2D.Double(ix, iy, iw, ih, 18, 18));

        g2.setFont(getFont());
        FontMetrics fm = g2.getFontMetrics();
        for (int i = 0; i < n; i++) {
            Rectangle2D r = cellRect(i);
            double ox = Math.max(0, Math.min(ix + iw, r.getMaxX()) - Math.max(ix, r.getMinX()));
            double oy = Math.max(0, Math.min(iy + ih, r.getMaxY()) - Math.max(iy, r.getMinY()));
            double coverage = Math.max(0, Math.min(1, (ox * oy) / (r.getWidth() * r.getHeight())));
            Color c = lerp(new Color(0x52525b), Color.WHITE, coverage);
            if (coverage < 0.5 && isEnabled()) {
                c = lerp(c, Theme.INK, hoverA[i]);
            }
            boolean hasIcon = icons != null && i < icons.length && icons[i] != null;
            double iconW = hasIcon ? 16 + 6 : 0;
            double contentW = iconW + fm.stringWidth(options[i]);
            double sx = r.getX() + (r.getWidth() - contentW) / 2.0;
            if (hasIcon) {
                g2.drawImage(icons[i], (int) Math.round(sx), (int) Math.round(r.getY() + (CELL_H - 16) / 2.0), null);
            }
            g2.setColor(c);
            int ty = (int) Math.round(r.getY() + (CELL_H - fm.getHeight()) / 2.0 + fm.getAscent() - 1);
            g2.drawString(options[i], (float) (sx + iconW), ty);
        }
        g2.dispose();
    }

    private static Color lerp(Color a, Color b, double t) {
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
}
