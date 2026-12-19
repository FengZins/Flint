package mcs.ui;

import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;

/**
 * 内容淡入 + 方向性滑入的过渡容器。play() 时内容从偏移位置滑入并淡出白色蒙层。
 */
public class Reveal extends JPanel {
    private float progress = 1f;
    private float dx = 0f;
    private float dy = 8f;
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
        this.dx = dx;
        this.dy = dy;
        progress = 0f;
        anim = Anim.animate(durationMs, Anim.EASE_OUT_QUINT, p -> {
            progress = (float) p;
            repaint();
        });
    }

    @Override
    protected void paintChildren(Graphics g) {
        if (progress >= 0.999f) {
            super.paintChildren(g);
            return;
        }
        float eased = progress;
        Graphics2D g2 = (Graphics2D) g.create();
        int offX = Math.round(dx * (1 - eased));
        int offY = Math.round(dy * (1 - eased));
        g2.translate(offX, offY);
        super.paintChildren(g2);
        g2.dispose();

        Graphics2D veil = (Graphics2D) g.create();
        int alpha = Math.round((1 - eased) * 150);
        veil.setColor(new Color(255, 255, 255, Math.max(0, Math.min(255, alpha))));
        veil.fillRect(0, 0, getWidth(), getHeight());
        veil.dispose();
    }
}
