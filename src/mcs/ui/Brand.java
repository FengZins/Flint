package mcs.ui;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/**
 * 品牌资源：应用图标（圆角白底黑色 F）与横向 Logo（Flint）。
 */
public final class Brand {
    private static BufferedImage iconSrc;
    private static BufferedImage logoSrc;

    private Brand() {
    }

    private static BufferedImage load(String name) {
        try (InputStream in = Brand.class.getResourceAsStream("/mcs/resources/brand/" + name)) {
            if (in != null) {
                BufferedImage img = ImageIO.read(in);
                if (img != null) {
                    return img;
                }
            }
        } catch (Exception ignored) {
        }
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }

    public static synchronized BufferedImage icon() {
        if (iconSrc == null) {
            iconSrc = load("icon.png");
        }
        return iconSrc;
    }

    public static synchronized BufferedImage logo() {
        if (logoSrc == null) {
            logoSrc = load("logo.png");
        }
        return logoSrc;
    }

    private static BufferedImage afdianAvatarSrc;
    private static BufferedImage afdianQrSrc;

    public static synchronized BufferedImage afdianAvatar() {
        if (afdianAvatarSrc == null) {
            afdianAvatarSrc = load("afdian_avatar.png");
        }
        return afdianAvatarSrc;
    }

    public static synchronized BufferedImage afdianQr() {
        if (afdianQrSrc == null) {
            afdianQrSrc = load("afdian_qr.png");
        }
        return afdianQrSrc;
    }

    public static BufferedImage scaledAfdianAvatar(int px) {
        return scale(afdianAvatar(), px, px);
    }

    public static BufferedImage scaledAfdianQr(int px) {
        return scale(afdianQr(), px, px);
    }

    public static BufferedImage scaledIcon(int px) {
        return scale(icon(), px, px);
    }

    /**
     * 按高度等比缩放横向 Logo。
     */
    public static BufferedImage scaledLogo(int height) {
        BufferedImage src = logo();
        int w = Math.max(1, Math.round(src.getWidth() * (height / (float) src.getHeight())));
        return scale(src, w, height);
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
}
