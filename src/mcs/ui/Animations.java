package mcs.ui;

import java.awt.Window;

/**
 * 窗口级动画：打开时从下方滑入。
 */
public final class Animations {
    private Animations() {
    }

    public static void slideIn(Window w, int dy, int durationMs) {
        java.awt.Point target = w.getLocation();
        Anim.animate(durationMs, Anim.EASE_OUT_QUINT, p -> {
            if (w.isVisible()) {
                w.setLocation(target.x, target.y + (int) Math.round(dy * (1 - p)));
            }
        });
    }
}
