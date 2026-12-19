package mcs.ui;

import mcs.core.Instance;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 实例图标：只有实例目录里存在 server-icon.png（用户导入的自定义图标 / Minecraft 标准服务器图标）时才显示，
 * 统一裁成圆角方形；没有自定义图标时不画任何图标。
 */
public final class InstanceIcons {
    private static final String ICON_FILE = "server-icon.png";

    private InstanceIcons() {
    }

    public static boolean hasCustomIcon(Instance inst) {
        if (inst == null || inst.dir == null) {
            return false;
        }
        return Files.isRegularFile(Paths.get(inst.dir).resolve(ICON_FILE));
    }

    /**
     * 读取自定义图标（圆角方形，px×px）；没有自定义图标时返回全透明图。
     */
    public static BufferedImage load(Instance inst, int px) {
        if (inst != null && inst.dir != null) {
            try {
                Path f = Paths.get(inst.dir).resolve(ICON_FILE);
                if (Files.isRegularFile(f)) {
                    BufferedImage raw = ImageIO.read(f.toFile());
                    if (raw != null) {
                        return rounded(scale(raw, px, px), px, 0.28f);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
    }

    /**
     * 将用户选择的图片居中裁成正方形、缩放到 64×64 并保存为实例目录下的 server-icon.png。
     */
    public static void saveServerIcon(Instance inst, File source) throws IOException {
        BufferedImage raw = ImageIO.read(source);
        if (raw == null) {
            throw new IOException("无法读取这张图片，请换一张 PNG / JPG");
        }
        int s = Math.min(raw.getWidth(), raw.getHeight());
        int ox = (raw.getWidth() - s) / 2;
        int oy = (raw.getHeight() - s) / 2;
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(raw, 0, 0, 64, 64, ox, oy, ox + s, oy + s, null);
        g.dispose();
        Path dir = Paths.get(inst.dir);
        Files.createDirectories(dir);
        ImageIO.write(out, "png", dir.resolve(ICON_FILE).toFile());
    }

    public static void removeServerIcon(Instance inst) throws IOException {
        Files.deleteIfExists(Paths.get(inst.dir).resolve(ICON_FILE));
    }

    private static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static BufferedImage rounded(BufferedImage src, int px, float radiusRatio) {
        BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        float arc = px * radiusRatio * 2f;
        RoundRectangle2D shape = new RoundRectangle2D.Float(0, 0, px, px, arc, arc);
        g.setClip(shape);
        g.drawImage(src, 0, 0, px, px, null);
        g.setClip(null);
        g.setColor(new Color(0, 0, 0, 20));
        g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, px - 1f, px - 1f, arc, arc));
        g.dispose();
        return out;
    }
}
