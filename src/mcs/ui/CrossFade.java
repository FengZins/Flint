package mcs.ui;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.image.BufferedImage;

/**
 * 卡片容器：切换卡片前先 capture() 冻结当前画面，切换后 fade() 让旧画面淡出，
 * 新内容在下方直接显现，形成真正的交叉淡入淡出（没有白幕闪烁）。
 */
public class CrossFade extends JPanel {
    private BufferedImage ghost;
    private float ghostAlpha;
    private Anim.Animator anim;

    public CrossFade() {
        this(new CardLayout());
    }

    public CrossFade(LayoutManager layout) {
        super(layout);
        setOpaque(true);
        setBackground(Theme.BG);
    }

    /**
     * 在切换内容之前调用：把当前画面截成快照。
     */
    public void capture() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            ghost = null;
            ghostAlpha = 0f;
            return;
        }
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Theme.BG);
        g.fillRect(0, 0, w, h);
        BufferedImage keepGhost = ghost;
        float keepAlpha = ghostAlpha;
        ghost = null;
        ghostAlpha = 0f;
        paint(g);
        g.dispose();
        ghost = img;
        ghostAlpha = 1f;
        if (keepGhost != null && keepAlpha > 0f) {
            repaint();
        }
    }

    /**
     * 切换内容之后调用：旧快照在 durationMs 内淡出。
     */
    public void fade(int durationMs) {
        if (ghost == null) {
            return;
        }
        if (anim != null) {
            anim.cancel();
        }
        final float start = Math.max(0.05f, ghostAlpha);
        ghostAlpha = start;
        anim = Anim.animate(durationMs, Anim.EASE_OUT_QUINT, p -> {
            ghostAlpha = (float) (start * (1 - p));
            repaint();
        }, () -> {
            ghost = null;
            ghostAlpha = 0f;
            repaint();
        });
    }

    @Override
    protected void paintChildren(Graphics g) {
        super.paintChildren(g);
        BufferedImage img = ghost;
        float a = ghostAlpha;
        if (img != null && a > 0.004f) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, a)));
            g2.drawImage(img, 0, 0, null);
            g2.dispose();
        }
    }
}
