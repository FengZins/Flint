package mcs.ui;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

/**
 * 自绘按钮：圆角底、细描边可选，悬停/按下/禁用之间有平滑颜色过渡；实心按钮带柔和底影和按压位移。
 */
public class SoftButton extends JButton {
    private static final int RADIUS = 8;
    private static final Color CLEAR = new Color(0, 0, 0, 0);

    private final Color bg;
    private final Color hoverBg;
    private final Color pressBg;
    private final Color fg;
    private final Color disabledBg;
    private final Color disabledFg;
    private final Color border;
    private final Color hoverBorder;
    private final Color disabledBorder;
    private final boolean solid;

    private Color curBg;
    private Color curBorder;
    private Anim.Animator anim;

    public SoftButton(String text, Color bg, Color hoverBg, Color pressBg, Color fg,
                      Color disabledBg, Color disabledFg,
                      Color border, Color hoverBorder, Color disabledBorder,
                      int padV, int padH) {
        super(text);
        this.bg = bg;
        this.hoverBg = hoverBg;
        this.pressBg = pressBg;
        this.fg = fg;
        this.disabledBg = disabledBg;
        this.disabledFg = disabledFg;
        this.border = border;
        this.hoverBorder = hoverBorder;
        this.disabledBorder = disabledBorder;
        this.solid = border == null && bg.getAlpha() > 0;
        this.curBg = bg;
        this.curBorder = border;
        setUI(new BasicButtonUI());
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setFocusable(false);
        setRolloverEnabled(true);
        setBorder(new EmptyBorder(padV, padH, padV, solid ? padH : padH));
        setFont(Theme.ui(13, Font.PLAIN));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addChangeListener(e -> updateColors());
    }

    private Color targetBg() {
        if (!isEnabled()) {
            return disabledBg == null ? CLEAR : disabledBg;
        }
        if (getModel().isPressed() || getModel().isArmed() && getModel().isRollover()) {
            return pressBg;
        }
        if (getModel().isRollover()) {
            return hoverBg;
        }
        return bg;
    }

    private Color targetBorder() {
        if (border == null) {
            return null;
        }
        if (!isEnabled()) {
            return disabledBorder == null ? border : disabledBorder;
        }
        if (getModel().isRollover() || getModel().isPressed()) {
            return hoverBorder == null ? border : hoverBorder;
        }
        return border;
    }

    private void updateColors() {
        Color tb = targetBg() == null ? CLEAR : targetBg();
        Color tr = targetBorder();
        boolean sameBg = tb.equals(curBg);
        boolean sameBorder = (tr == null && curBorder == null) || (tr != null && tr.equals(curBorder));
        if (sameBg && sameBorder) {
            return;
        }
        if (anim != null) {
            anim.cancel();
        }
        Color fb = curBg == null ? CLEAR : curBg;
        Color fr = curBorder;
        Color tbg = tb;
        Color tbr = tr;
        anim = Anim.animate(170, Anim.EASE_OUT_QUINT, p -> {
            curBg = lerp(fb, tbg, p);
            if (fr != null || tbr != null) {
                curBorder = lerp(fr == null ? fb : fr, tbr == null ? (fr == null ? fb : fr) : tbr, p);
            }
            repaint();
        });
    }

    private static Color lerp(Color a, Color b, double t) {
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                (int) Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    @Override
    public Dimension getPreferredSize() {
        if (isPreferredSizeSet()) {
            return super.getPreferredSize();
        }
        FontMetrics fm = getFontMetrics(getFont());
        String t = getText();
        int tw = t == null || t.isEmpty() ? 0 : fm.stringWidth(t);
        Icon ic = currentIcon();
        int iw = ic == null ? 0 : ic.getIconWidth() + (tw > 0 ? 7 : 0);
        Insets in = getInsets();
        int contentH = Math.max(fm.getHeight(), ic == null ? 0 : ic.getIconHeight());
        return new Dimension(tw + iw + in.left + in.right, contentH + in.top + in.bottom + (solid ? 2 : 0));
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    private Icon currentIcon() {
        Icon ic = isEnabled() ? getIcon() : getDisabledIcon();
        if (ic == null) {
            ic = getIcon();
        }
        return ic;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        int w = getWidth();
        int h = getHeight();
        boolean pressed = isEnabled() && (getModel().isPressed() || (getModel().isArmed() && getModel().isRollover()));
        int off = pressed ? 1 : 0;
        int bh = solid ? h - 2 - off : h;

        if (solid && isEnabled() && !pressed) {
            g2.setColor(new Color(10, 10, 14, 26));
            g2.fill(new RoundRectangle2D.Float(2f, 3f, w - 4f, h - 3f, RADIUS * 2, RADIUS * 2));
            g2.setColor(new Color(10, 10, 14, 34));
            g2.fill(new RoundRectangle2D.Float(1f, 2f, w - 2f, h - 3f, RADIUS * 2, RADIUS * 2));
        }
        Color b = curBg == null ? CLEAR : curBg;
        if (b.getAlpha() > 0) {
            g2.setColor(b);
            g2.fill(new RoundRectangle2D.Float(0, off, w, bh, RADIUS * 2, RADIUS * 2));
        }
        Color bd = curBorder;
        if (bd != null && bd.getAlpha() > 0) {
            g2.setColor(bd);
            g2.draw(new RoundRectangle2D.Float(0.5f, off + 0.5f, w - 1f, bh - 1f, RADIUS * 2, RADIUS * 2));
        }
        Icon ic = currentIcon();
        String text = getText();
        FontMetrics fm = getFontMetrics(getFont());
        int tw = text == null || text.isEmpty() ? 0 : fm.stringWidth(text);
        int iw = ic == null ? 0 : ic.getIconWidth() + (tw > 0 ? 7 : 0);
        int contentW = tw + iw;
        int x = (w - contentW) / 2;
        if (ic != null) {
            ic.paintIcon(this, g2, x, off + (bh - ic.getIconHeight()) / 2);
            x += ic.getIconWidth() + 7;
        }
        if (tw > 0) {
            g2.setFont(getFont());
            g2.setColor(isEnabled() ? fg : disabledFg);
            int ty = off + (bh - fm.getHeight()) / 2 + fm.getAscent() - 1;
            g2.drawString(text, x, ty);
        }
        g2.dispose();
    }
}
