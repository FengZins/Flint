package mcs.ui;

import mcs.core.CoreType;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 手绘线性矢量图标（24 网格），统一描边风格。
 */
public final class Icons {
    public enum Kind {
        PLAY, STOP, RESTART, FOLDER, PLUS, TERMINAL, SLIDERS, DOWNLOAD, TRASH, SEND, SERVER,
        HOME, BACKUP, PLUG, SEARCH, INFO, HEART, WORLD, IMAGE, USER, SHIELD,
        CORE_VANILLA, CORE_PAPER, CORE_PURPUR, CORE_FABRIC, LOGO
    }

    private Icons() {
    }

    public static Icon of(Kind kind, int size, Color color) {
        return new VecIcon(kind, size, color);
    }

    public static Color[] coreColors(CoreType type) {
        switch (type) {
            case PAPER:
                return new Color[]{new Color(0xeef4ff), new Color(0x1d4ed8)};
            case PURPUR:
                return new Color[]{new Color(0xf3f0ff), new Color(0x6d28d9)};
            case FABRIC:
                return new Color[]{new Color(0xfff3e6), new Color(0xb45309)};
            case VANILLA:
            default:
                return new Color[]{new Color(0xeaf6ee), new Color(0x1a7f37)};
        }
    }

    /**
     * 在指定位置画一个圆角方形核心徽标（带淡色底和核心图形）。
     */
    public static void paintCoreBadge(Graphics2D g, CoreType type, int x, int y, int size) {
        Color[] colors = coreColors(type);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setColor(colors[0]);
        double arc = size * 0.34;
        g2.fill(new RoundRectangle2D.Double(x, y, size, size, arc, arc));
        g2.translate(x + size * 0.22, y + size * 0.22);
        double scale = (size * 0.56) / 24.0;
        g2.scale(scale, scale);
        g2.setColor(colors[1]);
        Kind kind;
        switch (type) {
            case PAPER -> kind = Kind.CORE_PAPER;
            case PURPUR -> kind = Kind.CORE_PURPUR;
            case FABRIC -> kind = Kind.CORE_FABRIC;
            default -> kind = Kind.CORE_VANILLA;
        }
        paint(g2, kind, colors[1]);
        g2.dispose();
    }

    private static BasicStroke stroke(double width) {
        return new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    private static void paint(Graphics2D g, Kind kind, Color color) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(color);
        switch (kind) {
            case PLAY -> {
                Path2D p = new Path2D.Double();
                p.moveTo(8, 5);
                p.lineTo(19, 12);
                p.lineTo(8, 19);
                p.closePath();
                g.setStroke(stroke(3.4));
                g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(p);
                g.fill(p);
            }
            case STOP -> g.fill(new RoundRectangle2D.Double(6.2, 6.2, 11.6, 11.6, 3.6, 3.6));
            case RESTART -> {
                g.setStroke(stroke(2.1));
                g.draw(new Arc2D.Double(5.2, 5.2, 13.6, 13.6, 80, 280, Arc2D.OPEN));
                Path2D head = new Path2D.Double();
                head.moveTo(15.0, 10.4);
                head.lineTo(18.4, 9.8);
                head.lineTo(17.8, 6.4);
                g.draw(head);
            }
            case FOLDER -> {
                Path2D p = new Path2D.Double();
                p.moveTo(3.6, 18.6);
                p.lineTo(3.6, 7.4);
                p.quadTo(3.6, 5.8, 5.2, 5.8);
                p.lineTo(9.2, 5.8);
                p.lineTo(11.4, 8.2);
                p.lineTo(18.8, 8.2);
                p.quadTo(20.4, 8.2, 20.4, 9.8);
                p.lineTo(20.4, 18.6);
                p.quadTo(20.4, 20.2, 18.8, 20.2);
                p.lineTo(5.2, 20.2);
                p.quadTo(3.6, 20.2, 3.6, 18.6);
                p.closePath();
                g.setStroke(stroke(1.9));
                g.draw(p);
            }
            case PLUS -> {
                g.setStroke(stroke(2.1));
                g.draw(new Line2D.Double(12, 5.2, 12, 18.8));
                g.draw(new Line2D.Double(5.2, 12, 18.8, 12));
            }
            case TERMINAL -> {
                g.setStroke(stroke(1.9));
                g.draw(new RoundRectangle2D.Double(3.4, 4.8, 17.2, 14.4, 3.4, 3.4));
                Path2D chevron = new Path2D.Double();
                chevron.moveTo(7.2, 9.8);
                chevron.lineTo(10.0, 12.2);
                chevron.lineTo(7.2, 14.6);
                g.draw(chevron);
                g.draw(new Line2D.Double(12.6, 15.0, 16.6, 15.0));
            }
            case SLIDERS -> {
                g.setStroke(stroke(1.9));
                double[] ys = {7.0, 12.0, 17.0};
                double[] knobs = {9.0, 15.0, 8.0};
                for (int i = 0; i < 3; i++) {
                    double y = ys[i];
                    double k = knobs[i];
                    g.draw(new Line2D.Double(4.0, y, k - 3.4, y));
                    g.draw(new Line2D.Double(k + 3.4, y, 20.0, y));
                    g.draw(new Ellipse2D.Double(k - 2.6, y - 2.6, 5.2, 5.2));
                }
            }
            case DOWNLOAD -> {
                g.setStroke(stroke(2.0));
                g.draw(new Line2D.Double(12, 4.2, 12, 14.6));
                Path2D head = new Path2D.Double();
                head.moveTo(7.6, 10.4);
                head.lineTo(12, 14.8);
                head.lineTo(16.4, 10.4);
                g.draw(head);
                Path2D tray = new Path2D.Double();
                tray.moveTo(4.8, 15.8);
                tray.lineTo(4.8, 18.2);
                tray.quadTo(4.8, 19.8, 6.4, 19.8);
                tray.lineTo(17.6, 19.8);
                tray.quadTo(19.2, 19.8, 19.2, 18.2);
                tray.lineTo(19.2, 15.8);
                g.draw(tray);
            }
            case TRASH -> {
                g.setStroke(stroke(1.9));
                g.draw(new Line2D.Double(4.6, 7.0, 19.4, 7.0));
                Path2D handle = new Path2D.Double();
                handle.moveTo(9.4, 7.0);
                handle.lineTo(9.4, 5.6);
                handle.quadTo(9.4, 4.2, 10.8, 4.2);
                handle.lineTo(13.2, 4.2);
                handle.quadTo(14.6, 4.2, 14.6, 5.6);
                handle.lineTo(14.6, 7.0);
                g.draw(handle);
                Path2D body = new Path2D.Double();
                body.moveTo(6.4, 7.0);
                body.lineTo(7.2, 18.8);
                body.quadTo(7.3, 20.2, 8.7, 20.2);
                body.lineTo(15.3, 20.2);
                body.quadTo(16.7, 20.2, 16.8, 18.8);
                body.lineTo(17.6, 7.0);
                g.draw(body);
                g.draw(new Line2D.Double(10.3, 10.4, 10.5, 16.8));
                g.draw(new Line2D.Double(13.7, 10.4, 13.5, 16.8));
            }
            case SEND -> {
                g.setStroke(stroke(1.8));
                Path2D p = new Path2D.Double();
                p.moveTo(20.4, 3.8);
                p.lineTo(3.6, 10.8);
                p.lineTo(10.4, 13.6);
                p.lineTo(13.2, 20.4);
                p.closePath();
                g.draw(p);
                g.draw(new Line2D.Double(20.4, 3.8, 10.4, 13.6));
            }
            case SERVER -> {
                g.setStroke(stroke(1.8));
                g.draw(new RoundRectangle2D.Double(4.0, 4.4, 16.0, 6.0, 2.6, 2.6));
                g.draw(new RoundRectangle2D.Double(4.0, 13.6, 16.0, 6.0, 2.6, 2.6));
                g.fill(new Ellipse2D.Double(6.6, 6.5, 1.9, 1.9));
                g.fill(new Ellipse2D.Double(6.6, 15.7, 1.9, 1.9));
                g.draw(new Line2D.Double(11.5, 7.4, 16.4, 7.4));
                g.draw(new Line2D.Double(11.5, 16.6, 16.4, 16.6));
            }
            case CORE_VANILLA -> {
                g.setStroke(stroke(1.8));
                Path2D p = new Path2D.Double();
                p.moveTo(12, 3.2);
                p.lineTo(19.4, 7.4);
                p.lineTo(19.4, 16.4);
                p.lineTo(12, 20.8);
                p.lineTo(4.6, 16.4);
                p.lineTo(4.6, 7.4);
                p.closePath();
                g.draw(p);
                g.draw(new Line2D.Double(4.6, 7.4, 12, 11.7));
                g.draw(new Line2D.Double(19.4, 7.4, 12, 11.7));
                g.draw(new Line2D.Double(12, 11.7, 12, 20.8));
            }
            case CORE_PAPER -> {
                g.setStroke(stroke(1.8));
                Path2D p = new Path2D.Double();
                p.moveTo(6.2, 3.8);
                p.lineTo(14.0, 3.8);
                p.lineTo(18.8, 8.6);
                p.lineTo(18.8, 20.2);
                p.lineTo(6.2, 20.2);
                p.closePath();
                g.draw(p);
                Path2D fold = new Path2D.Double();
                fold.moveTo(14.0, 3.8);
                fold.lineTo(14.0, 8.6);
                fold.lineTo(18.8, 8.6);
                g.draw(fold);
                g.draw(new Line2D.Double(9.2, 12.6, 15.8, 12.6));
                g.draw(new Line2D.Double(9.2, 16.2, 13.8, 16.2));
            }
            case CORE_PURPUR -> {
                star4(g, 10.6, 13.2, 8.2);
                star4(g, 18.4, 6.0, 3.6);
            }
            case CORE_FABRIC -> {
                g.setStroke(stroke(1.8));
                Path2D top = new Path2D.Double();
                top.moveTo(12, 3.6);
                top.lineTo(19.6, 7.8);
                top.lineTo(12, 12.0);
                top.lineTo(4.4, 7.8);
                top.closePath();
                g.draw(top);
                Path2D mid = new Path2D.Double();
                mid.moveTo(4.4, 12.0);
                mid.lineTo(12, 16.2);
                mid.lineTo(19.6, 12.0);
                g.draw(mid);
                Path2D low = new Path2D.Double();
                low.moveTo(4.4, 16.2);
                low.lineTo(12, 20.4);
                low.lineTo(19.6, 16.2);
                g.draw(low);
            }
            case HOME -> {
                g.setStroke(stroke(1.9));
                Path2D roof = new Path2D.Double();
                roof.moveTo(3.6, 11.2);
                roof.lineTo(12, 3.9);
                roof.lineTo(20.4, 11.2);
                g.draw(roof);
                Path2D body = new Path2D.Double();
                body.moveTo(5.8, 9.6);
                body.lineTo(5.8, 19.4);
                body.lineTo(18.2, 19.4);
                body.lineTo(18.2, 9.6);
                g.draw(body);
                Path2D door = new Path2D.Double();
                door.moveTo(10.0, 19.4);
                door.lineTo(10.0, 14.2);
                door.lineTo(14.0, 14.2);
                door.lineTo(14.0, 19.4);
                g.draw(door);
            }
            case BACKUP -> {
                g.setStroke(stroke(1.8));
                g.draw(new Line2D.Double(4.6, 8.0, 19.4, 8.0));
                Path2D box = new Path2D.Double();
                box.moveTo(6.0, 8.0);
                box.lineTo(6.0, 17.6);
                box.quadTo(6.0, 19.8, 8.2, 19.8);
                box.lineTo(15.8, 19.8);
                box.quadTo(18.0, 19.8, 18.0, 17.6);
                box.lineTo(18.0, 8.0);
                g.draw(box);
                Path2D handle = new Path2D.Double();
                handle.moveTo(9.4, 8.0);
                handle.lineTo(9.4, 4.4);
                handle.lineTo(14.6, 4.4);
                handle.lineTo(14.6, 8.0);
                g.draw(handle);
                g.draw(new Line2D.Double(12, 11.2, 12, 16.2));
                Path2D arrow = new Path2D.Double();
                arrow.moveTo(10.0, 14.2);
                arrow.lineTo(12, 16.3);
                arrow.lineTo(14.0, 14.2);
                g.draw(arrow);
            }
            case PLUG -> {
                g.setStroke(stroke(1.9));
                g.draw(new Line2D.Double(9.2, 3.6, 9.2, 7.0));
                g.draw(new Line2D.Double(14.8, 3.6, 14.8, 7.0));
                g.draw(new RoundRectangle2D.Double(6.6, 7.0, 10.8, 7.6, 3.6, 3.6));
                g.draw(new Line2D.Double(12, 14.6, 12, 20.2));
            }
            case SEARCH -> {
                g.setStroke(stroke(2.0));
                g.draw(new Ellipse2D.Double(4.2, 4.2, 11.2, 11.2));
                g.draw(new Line2D.Double(16.6, 16.6, 20.0, 20.0));
            }
            case INFO -> {
                g.setStroke(stroke(1.9));
                g.draw(new Ellipse2D.Double(3.8, 3.8, 16.4, 16.4));
                g.draw(new Line2D.Double(12, 11.2, 12, 16.6));
                g.fill(new Ellipse2D.Double(11.0, 7.2, 2.0, 2.0));
            }
            case HEART -> {
                g.setStroke(stroke(1.9));
                Path2D p = new Path2D.Double();
                p.moveTo(12, 20.2);
                p.curveTo(5.5, 15.6, 3.2, 12.6, 3.2, 9.2);
                p.curveTo(3.2, 6.4, 5.4, 4.4, 8.0, 4.4);
                p.curveTo(9.9, 4.4, 11.3, 5.5, 12, 7.2);
                p.curveTo(12.7, 5.5, 14.1, 4.4, 16.0, 4.4);
                p.curveTo(18.6, 4.4, 20.8, 6.4, 20.8, 9.2);
                p.curveTo(20.8, 12.6, 18.5, 15.6, 12, 20.2);
                p.closePath();
                g.draw(p);
            }
            case WORLD -> {
                g.setStroke(stroke(1.8));
                g.draw(new Ellipse2D.Double(3.4, 3.4, 17.2, 17.2));
                g.draw(new Line2D.Double(3.4, 12, 20.6, 12));
                g.draw(new Ellipse2D.Double(8.0, 3.4, 8.0, 17.2));
                g.draw(new Line2D.Double(7.2, 7.4, 16.8, 7.4));
                g.draw(new Line2D.Double(7.2, 16.6, 16.8, 16.6));
            }
            case IMAGE -> {
                g.setStroke(stroke(1.8));
                g.draw(new RoundRectangle2D.Double(3.4, 4.6, 17.2, 14.8, 3.2, 3.2));
                g.fill(new Ellipse2D.Double(7.2, 8.0, 2.6, 2.6));
                Path2D m = new Path2D.Double();
                m.moveTo(4.6, 17.2);
                m.lineTo(9.6, 12.6);
                m.lineTo(13.0, 15.6);
                m.lineTo(15.4, 13.4);
                m.lineTo(19.4, 17.2);
                g.draw(m);
            }
            case USER -> {
                g.setStroke(stroke(1.8));
                g.draw(new Ellipse2D.Double(8.2, 4.2, 7.6, 7.6));
                Path2D body = new Path2D.Double();
                body.moveTo(4.2, 19.8);
                body.curveTo(4.8, 15.6, 7.8, 13.8, 12, 13.8);
                body.curveTo(16.2, 13.8, 19.2, 15.6, 19.8, 19.8);
                g.draw(body);
            }
            case SHIELD -> {
                g.setStroke(stroke(1.8));
                Path2D p = new Path2D.Double();
                p.moveTo(12, 3.4);
                p.lineTo(19.4, 6.2);
                p.lineTo(19.4, 11.4);
                p.curveTo(19.4, 16.2, 16.4, 19.2, 12, 20.8);
                p.curveTo(7.6, 19.2, 4.6, 16.2, 4.6, 11.4);
                p.lineTo(4.6, 6.2);
                p.closePath();
                g.draw(p);
                Path2D chk = new Path2D.Double();
                chk.moveTo(8.6, 12.0);
                chk.lineTo(11.0, 14.4);
                chk.lineTo(15.4, 9.8);
                g.draw(chk);
            }
            default -> {
            }
        }
    }

    private static void star4(Graphics2D g, double cx, double cy, double r) {
        double q = r * 0.26;
        Path2D p = new Path2D.Double();
        p.moveTo(cx, cy - r);
        p.quadTo(cx + q, cy - q, cx + r, cy);
        p.quadTo(cx + q, cy + q, cx, cy + r);
        p.quadTo(cx - q, cy + q, cx - r, cy);
        p.quadTo(cx - q, cy - q, cx, cy - r);
        p.closePath();
        g.fill(p);
    }

    private record VecIcon(Kind kind, int size, Color color) implements Icon {
        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(x, y);
            double s = size / 24.0;
            g2.scale(s, s);
            paint(g2, kind, color);
            g2.dispose();
        }
    }
}
