package mcs.ui;

import mcs.core.CoreType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * Minecraft 原版 16x16 图标，取自 Mojang 官方 26.4.1 客户端 jar 内的贴图：
 * assets/minecraft/textures/block/*.png 与 item/*.png（共 8 张）
 */
public final class McIcons {
    private static final Map<CoreType, BufferedImage> CACHE = new EnumMap<>(CoreType.class);

    private McIcons() {
    }

    public static BufferedImage image(CoreType type) {
        return CACHE.computeIfAbsent(type, McIcons::load);
    }

    public static BufferedImage grassImage() {
        return image(CoreType.VANILLA);
    }

    /**
     * 返回最近邻放大的原版图标（px 建议为 16 的整数倍：16/32/64）。
     */
    public static BufferedImage scaled(CoreType type, int px) {
        BufferedImage src = image(type);
        BufferedImage out = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
        int n = src.getWidth();
        for (int y = 0; y < px; y++) {
            int sy = y * n / px;
            for (int x = 0; x < px; x++) {
                out.setRGB(x, y, src.getRGB(x * n / px, sy));
            }
        }
        return out;
    }

    public static BufferedImage grassScaled(int px) {
        return scaled(CoreType.VANILLA, px);
    }

    private static BufferedImage load(CoreType type) {
        String name;
        switch (type) {
            case PAPER:
                name = "paper.png";
                break;
            case PURPUR:
                name = "purpur_block.png";
                break;
            case FOLIA:
                name = "cherry_leaves.png";
                break;
            case LEAVES:
                name = "oak_leaves.png";
                break;
            case SPIGOT:
                name = "bucket.png";
                break;
            case BUKKIT:
                name = "crafting_table_front.png";
                break;
            case FABRIC:
                name = "white_wool.png";
                break;
            case VANILLA:
            default:
                name = "grass_block_side.png";
                break;
        }
        try (InputStream in = McIcons.class.getResourceAsStream("/mcs/resources/icons/" + name)) {
            if (in != null) {
                BufferedImage img = ImageIO.read(in);
                if (img != null) {
                    return img;
                }
            }
        } catch (IOException ignored) {
        }
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }
}
