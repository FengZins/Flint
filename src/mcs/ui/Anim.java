package mcs.ui;

import javax.swing.Timer;
import java.util.function.DoubleConsumer;

public final class Anim {
    public interface Easing {
        double ease(double t);
    }

    public static final Easing EASE_OUT = t -> 1 - Math.pow(1 - t, 3);
    public static final Easing EASE_OUT_QUINT = t -> 1 - Math.pow(1 - t, 5);
    public static final Easing EASE_IN_OUT = t -> t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
    /** 平滑的 ease-in-out（两段导数在 t=0.5 处连续，避免中段骤快骤慢）。 */
    public static final Easing STANDARD = EASE_IN_OUT;
    /** 轻微回弹，过冲约 3%，并保证 t=1 精确收敛到 1。 */
    public static final Easing SPRING = t -> t >= 1 ? 1 : 1 - Math.exp(-7 * t) * Math.cos(5.5 * t);

    private Anim() {
    }

    /** 关闭后所有动画直接跳到终态（设置里的「减少动效」）。 */
    public static volatile boolean enabled = true;

    public static Animator animate(long durationMs, Easing easing, DoubleConsumer onUpdate) {
        return animate(durationMs, easing, onUpdate, null);
    }

    public static Animator animate(long durationMs, Easing easing, DoubleConsumer onUpdate, Runnable onDone) {
        if (!enabled || durationMs <= 0) {
            onUpdate.accept(1.0);
            if (onDone != null) {
                onDone.run();
            }
            return new Animator();
        }
        return new Animator(durationMs, easing, onUpdate, onDone);
    }

    /** 固定 16ms（约 60fps）：Swing Timer 精度有限，更小的间隔只会压满 EDT 造成掉帧与卡顿。 */
    public static int frameInterval() {
        return 16;
    }

    public static final class Animator {
        private final Timer timer;
        private boolean cancelled;

        private Animator() {
            this.timer = null;
        }

        private Animator(long durationMs, Easing easing, DoubleConsumer onUpdate, Runnable onDone) {
            long dur = Math.max(1, durationMs);
            long start = System.nanoTime();
            timer = new Timer(frameInterval(), e -> {
                if (cancelled) {
                    ((Timer) e.getSource()).stop();
                    return;
                }
                double t = Math.min(1.0, (System.nanoTime() - start) / 1_000_000.0 / dur);
                onUpdate.accept(easing.ease(t));
                if (t >= 1.0) {
                    ((Timer) e.getSource()).stop();
                    if (onDone != null) {
                        onDone.run();
                    }
                }
            });
            timer.setCoalesce(true);
            timer.setInitialDelay(0);
            timer.start();
        }

        public void cancel() {
            cancelled = true;
            if (timer != null) {
                timer.stop();
            }
        }
    }
}
