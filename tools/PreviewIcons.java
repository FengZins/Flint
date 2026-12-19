import mcs.core.CoreType;
import mcs.ui.McIcons;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class PreviewIcons {
    public static void main(String[] args) throws Exception {
        int cell = 160, pad = 24;
        CoreType[] types = CoreType.values();
        BufferedImage sheet = new BufferedImage(cell * types.length + pad * (types.length + 1), cell + pad * 2, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(0xfafafa)); g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int i = 0; i < types.length; i++) {
            BufferedImage img = McIcons.scaled(types[i], 128);
            g.drawImage(img, pad + i * (cell + pad), pad, null);
            g.setColor(new Color(0x6b7280));
            g.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
            g.drawString(types[i].label, pad + i * (cell + pad), pad + cell - 6);
        }
        g.dispose();
        ImageIO.write(sheet, "png", new File(args[0]));
        // 也输出 32px 侧栏尺寸与 16px 原始尺寸到另一张图
        BufferedImage small = new BufferedImage(4 * 60 + 24, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = small.createGraphics();
        g2.setColor(new Color(0xfafafa)); g2.fillRect(0, 0, small.getWidth(), 120);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int i = 0; i < types.length; i++) {
            g2.drawImage(McIcons.image(types[i]), 24 + i * 60, 14, null);
            g2.drawImage(McIcons.scaled(types[i], 32), 18 + i * 60, 50, null);
        }
        g2.dispose();
        ImageIO.write(small, "png", new File(args[1]));
        System.out.println("done");
    }
}
