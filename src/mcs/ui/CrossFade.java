package mcs.ui;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.CardLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.image.BufferedImage;

/** 双快照交叉过渡：旧内容退出与新内容进入同时进行，切换期间不影响布局尺寸。 */
public class CrossFade extends JPanel {
    private BufferedImage oldImage;
    private BufferedImage newImage;
    private float progress = 1f;
    private int enterX;
    private int enterY;
    private boolean transitioning;
    private Anim.Animator anim;

    public CrossFade() {
        this(new CardLayout());
    }

    public CrossFade(LayoutManager layout) {
        super(layout);
        setOpaque(true);
        setBackground(Theme.BG);
    }

    /** 在替换子组件前冻结当前画面；若上一段尚未结束，会接续当前帧。 */
    public void capture() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
        oldImage = snapshot();
        newImage = null;
        transitioning = false;
        progress = 1f;
    }

    public void fade(int durationMs) {
        transition(durationMs, 0, 0);
    }

    /** 在替换子组件后调用，方向参数同时决定新页入场与旧页退出的方向。 */
    public void transition(int durationMs, int dx, int dy) {
        if (oldImage == null || getWidth() <= 0 || getHeight() <= 0) {
            clearTransition();
            return;
        }
        if (anim != null) {
            anim.cancel();
        }
        enterX = dx;
        enterY = dy;
        transitioning = false;
        validate();
        newImage = snapshot();
        transitioning = true;
        progress = 0f;
        anim = Anim.animate(durationMs, Anim.STANDARD, p -> {
            progress = (float) p;
            repaint();
        }, this::clearTransition);
    }

    private BufferedImage snapshot() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return null;
        }
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(getBackground());
        g.fillRect(0, 0, w, h);
        paint(g);
        g.dispose();
        return img;
    }

    private void clearTransition() {
        transitioning = false;
        oldImage = null;
        newImage = null;
        progress = 1f;
        anim = null;
        repaint();
    }

    @Override
    protected void paintChildren(Graphics g) {
        if (!transitioning || oldImage == null || newImage == null) {
            super.paintChildren(g);
            return;
        }
        float p = Math.max(0f, Math.min(1f, progress));
        Graphics2D g2 = (Graphics2D) g.create();
        drawFrame(g2, oldImage, 1f - p, -enterX * 0.3f * p, -enterY * 0.3f * p);
        drawFrame(g2, newImage, p, enterX * (1f - p), enterY * (1f - p));
        g2.dispose();
    }

    /** 只做透明度 + 整数平移，不做逐帧缩放（缩放需要双线性插值，代价高会掉帧）。 */
    private void drawFrame(Graphics2D g, BufferedImage img, float alpha, float x, float y) {
        if (alpha <= 0.002f) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setComposite(AlphaComposite.SrcOver.derive(Math.min(1f, alpha)));
        g2.drawImage(img, Math.round(x), Math.round(y), null);
        g2.dispose();
    }
}
