package mcs.ui;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** 真实透明度的内容入场，带短距离方向位移与轻微缩放。 */
public class Reveal extends JPanel {
    private float progress = 1f;
    private float dx;
    private float dy = 8f;
    private BufferedImage snapshot;
    private boolean revealing;
    private Anim.Animator anim;

    public Reveal() {
        this(new BorderLayout());
    }

    public Reveal(LayoutManager layout) {
        super(layout);
        setOpaque(true);
        setBackground(Theme.BG);
    }

    public void play() {
        play(300, 0, 10);
    }

    public void play(int durationMs, int dy) {
        play(durationMs, 0, dy);
    }

    public void play(int durationMs, int dx, int dy) {
        if (anim != null) {
            anim.cancel();
        }
        revealing = false;
        validate();
        snapshot = snapshot();
        if (snapshot == null) {
            progress = 1f;
            return;
        }
        this.dx = dx;
        this.dy = dy;
        progress = 0f;
        revealing = true;
        anim = Anim.animate(durationMs, Anim.STANDARD, p -> {
            progress = (float) p;
            repaint();
        }, () -> {
            revealing = false;
            snapshot = null;
            progress = 1f;
            anim = null;
            repaint();
        });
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

    @Override
    protected void paintChildren(Graphics g) {
        if (!revealing || snapshot == null || progress >= 0.9999f) {
            super.paintChildren(g);
            return;
        }
        float p = Math.max(0f, Math.min(1f, progress));
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setComposite(AlphaComposite.SrcOver.derive(p));
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double cx = getWidth() / 2.0;
        double cy = getHeight() / 2.0;
        double scale = 0.988 + 0.012 * p;
        g2.translate(dx * (1 - p) + cx, dy * (1 - p) + cy);
        g2.scale(scale, scale);
        g2.drawImage(snapshot, (int) Math.round(-cx), (int) Math.round(-cy), null);
        g2.dispose();
    }
}
