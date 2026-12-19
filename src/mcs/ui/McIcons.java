package mcs.ui;

import mcs.core.CoreType;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;

/**
 * 服务端核心的几何矢量图标（16×16 逻辑坐标绘制，按目标尺寸渲染），
 * 取代原先的 Minecraft 方块贴图，与全局线性/几何图标风格统一。
 */
public final class McIcons {
    private static final Map<CoreType, BufferedImage> CACHE = new EnumMap<>(CoreType.class);

    private McIcons() {
    }

    /** 16×16 小图标（核心选择卡片内使用）。 */
    public static BufferedImage image(CoreType type) {
        return CACHE.computeIfAbsent(type, t -> render(t, 16));
    }

    /** 渲染为指定边长（建议 16 的整数倍：16/32/64）。 */
    public static BufferedImage scaled(CoreType type, int px) {
        return render(type, Math.max(8, px));
    }

    public static BufferedImage grassImage() {
        return image(CoreType.VANILLA);
    }

    public static BufferedImage grassScaled(int px) {
        return scaled(CoreType.VANILLA, px);
    }

    private static BufferedImage render(CoreType type, int px) {
        BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(px / 16.0, px / 16.0);
        switch (type) {
            case PAPER:
                drawPaper(g);
                break;
            case PURPUR:
                drawPurpur(g);
                break;
            case FOLIA:
                drawFolia(g);
                break;
            case LEAVES:
                drawLeaves(g);
                break;
            case SPIGOT:
                drawSpigot(g);
                break;
            case BUKKIT:
                drawBukkit(g);
                break;
            case FABRIC:
                drawFabric(g);
                break;
            case VANILLA:
            default:
                drawVanilla(g);
                break;
        }
        g.dispose();
        return out;
    }

    // ---------- 8 种核心的几何图形 ----------

    /** 草方块：上层草皮 + 下层泥土。 */
    private static void drawVanilla(Graphics2D g) {
        RoundRectangle2D.Float base = new RoundRectangle2D.Float(2f, 2.5f, 12f, 11.5f, 4f, 4f);
        g.setColor(new Color(0x8D6E63));
        g.fill(base);
        g.setClip(base);
        g.setColor(new Color(0x8BC34A));
        g.fill(new Rectangle2D.Float(2f, 2.5f, 12f, 4.2f));
        g.setColor(new Color(0x689F38));
        g.fill(new Rectangle2D.Float(2f, 6.5f, 12f, 1f));
        g.setClip(null);
    }

    /** 纸张：折角白纸 + 文字线。 */
    private static void drawPaper(Graphics2D g) {
        Path2D.Float p = new Path2D.Float();
        p.moveTo(3.5f, 2f);
        p.lineTo(9.5f, 2f);
        p.lineTo(12.5f, 5f);
        p.lineTo(12.5f, 14f);
        p.lineTo(3.5f, 14f);
        p.closePath();
        g.setColor(new Color(0xF8FAFC));
        g.fill(p);
        g.setColor(new Color(0x94A3B8));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(p);
        g.setColor(new Color(0xCBD5E1));
        Path2D.Float fold = new Path2D.Float();
        fold.moveTo(9.5f, 2f);
        fold.lineTo(9.5f, 5f);
        fold.lineTo(12.5f, 5f);
        fold.closePath();
        g.fill(fold);
        g.setColor(new Color(0x64748B));
        g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(5.5f, 7.6f, 10.5f, 7.6f));
        g.draw(new Line2D.Float(5.5f, 10.1f, 10.5f, 10.1f));
        g.draw(new Line2D.Float(5.5f, 12.6f, 8.5f, 12.6f));
    }

    /** 紫珀：菱形晶体 + 顶部高光面。 */
    private static void drawPurpur(Graphics2D g) {
        Path2D.Float d = new Path2D.Float();
        d.moveTo(8f, 1.6f);
        d.lineTo(14.4f, 8f);
        d.lineTo(8f, 14.4f);
        d.lineTo(1.6f, 8f);
        d.closePath();
        g.setColor(new Color(0x9C7BD1));
        g.fill(d);
        Path2D.Float top = new Path2D.Float();
        top.moveTo(8f, 1.6f);
        top.lineTo(11f, 5f);
        top.lineTo(8f, 8f);
        top.lineTo(5f, 5f);
        top.closePath();
        g.setColor(new Color(0xC9B0EE));
        g.fill(top);
    }

    /** 樱花：四瓣花 + 花蕊。 */
    private static void drawFolia(Graphics2D g) {
        g.setColor(new Color(0xF48FB1));
        g.fill(new Ellipse2D.Float(5.8f, 1.8f, 4.4f, 5.4f));
        g.fill(new Ellipse2D.Float(5.8f, 8.8f, 4.4f, 5.4f));
        g.fill(new Ellipse2D.Float(1.8f, 5.8f, 5.4f, 4.4f));
        g.fill(new Ellipse2D.Float(8.8f, 5.8f, 5.4f, 4.4f));
        g.setColor(new Color(0xFFF1F5));
        g.fill(new Ellipse2D.Float(6.4f, 6.4f, 3.2f, 3.2f));
        g.setColor(new Color(0xF06292));
        g.fill(new Ellipse2D.Float(7.2f, 7.2f, 1.6f, 1.6f));
    }

    /** 树叶：斜向叶片 + 叶脉。 */
    private static void drawLeaves(Graphics2D g) {
        Graphics2D leaf = (Graphics2D) g.create();
        leaf.rotate(Math.toRadians(-42), 8, 8);
        leaf.setColor(new Color(0x66BB6A));
        leaf.fill(new Ellipse2D.Float(3.2f, 5.2f, 9.6f, 5.6f));
        leaf.setColor(new Color(0xE8F5E9));
        leaf.setStroke(new BasicStroke(0.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        leaf.draw(new Line2D.Float(4.4f, 8f, 11.6f, 8f));
        leaf.dispose();
    }

    /** 点券桶：桶身 + 水面 + 提手。 */
    private static void drawSpigot(Graphics2D g) {
        g.setColor(new Color(0x607D8B));
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Float(4.6f, 1.4f, 6.8f, 6.8f, 0, 180, Arc2D.OPEN));
        Path2D.Float body = new Path2D.Float();
        body.moveTo(3.6f, 5.2f);
        body.lineTo(12.4f, 5.2f);
        body.lineTo(11.2f, 14.2f);
        body.lineTo(4.8f, 14.2f);
        body.closePath();
        g.setColor(new Color(0x90A4AE));
        g.fill(body);
        g.setColor(new Color(0x4FC3F7));
        g.fill(new Ellipse2D.Float(4.2f, 3.8f, 7.6f, 2.6f));
        g.setColor(new Color(0x546E7A));
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(3.4f, 5.2f, 12.6f, 5.2f));
    }

    /** 工作台：木质方块 + 台面分格。 */
    private static void drawBukkit(Graphics2D g) {
        g.setColor(new Color(0xA1887F));
        g.fill(new RoundRectangle2D.Float(2f, 2.5f, 12f, 11.5f, 3.5f, 3.5f));
        g.setColor(new Color(0x6D4C41));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(2f, 6.6f, 14f, 6.6f));
        g.draw(new Line2D.Float(6f, 2.5f, 6f, 6.6f));
        g.draw(new Line2D.Float(10f, 2.5f, 10f, 6.6f));
        g.setColor(new Color(0x8D6E63));
        g.fill(new RoundRectangle2D.Float(4.2f, 8.6f, 3.2f, 3.2f, 1.2f, 1.2f));
        g.fill(new RoundRectangle2D.Float(8.6f, 8.6f, 3.2f, 3.2f, 1.2f, 1.2f));
    }

    /** 织物：蓝色布面 + 斜向织线。 */
    private static void drawFabric(Graphics2D g) {
        RoundRectangle2D.Float base = new RoundRectangle2D.Float(2f, 2.5f, 12f, 11.5f, 3.5f, 3.5f);
        g.setColor(new Color(0x90CAF9));
        g.fill(base);
        g.setClip(base);
        g.setColor(new Color(0xE3F2FD));
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Float(3.5f, 9.5f, 7.5f, 5.5f));
        g.draw(new Line2D.Float(6.5f, 12.5f, 12.5f, 6.5f));
        g.draw(new Line2D.Float(10.5f, 13.5f, 14.5f, 9.5f));
        g.setClip(null);
    }
}
