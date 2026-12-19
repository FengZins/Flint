package mcs.ui;

import javax.swing.JProgressBar;

/**
 * 进度值变化带缓动的进度条。
 */
public class SmoothBar extends JProgressBar {
    private Anim.Animator anim;
    private double shown = 0;

    public SmoothBar() {
        super(0, 100);
        setBorder(null);
    }

    public void animateTo(int target) {
        double from = shown;
        if (anim != null) {
            anim.cancel();
        }
        anim = Anim.animate(180, Anim.EASE_OUT, p -> {
            shown = from + (target - from) * p;
            super.setValue((int) Math.round(shown));
        });
    }

    @Override
    public void setValue(int n) {
        if (anim != null) {
            anim.cancel();
        }
        shown = n;
        super.setValue(n);
    }
}
