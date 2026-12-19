package mcs.ui;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class Theme {
    public static final Color BG = new Color(0xffffff);
    public static final Color SIDEBAR = new Color(0xfafafa);
    public static final Color INK = new Color(0x0a0a0b);
    public static final Color INK_HOVER = new Color(0x27272a);
    public static final Color INK_PRESSED = new Color(0x3f3f46);
    public static final Color TEXT = new Color(0x18181b);
    public static final Color TEXT2 = new Color(0x6b7280);
    public static final Color TEXT3 = new Color(0x9ca3af);
    public static final Color BORDER = new Color(0xe4e4e7);
    public static final Color HAIRLINE = new Color(0xf0f0f2);
    public static final Color HOVER = new Color(0xf4f4f5);
    public static final Color SELECTED = new Color(0xefeff1);
    public static final Color GREEN = new Color(0x16a34a);
    public static final Color AMBER = new Color(0xb45309);
    public static final Color RED = new Color(0xdc2626);

    private static String uiFamily = Font.SANS_SERIF;
    private static String monoFamily = Font.MONOSPACED;

    private Theme() {
    }

    public static void install() {
        System.setProperty("flatlaf.useWindowDecorations", "true");
        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", "#0a0a0b"));
        FlatLightLaf.setup();
        JFrame.setDefaultLookAndFeelDecorated(true);
        JDialog.setDefaultLookAndFeelDecorated(true);

        uiFamily = pickFamily("Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", "Segoe UI", Font.SANS_SERIF);
        monoFamily = pickFamily("Cascadia Mono", "JetBrains Mono", "Consolas", Font.MONOSPACED);

        UIManager.put("defaultFont", new FontUIResource(ui(13, Font.PLAIN)));
        UIManager.put("Panel.background", BG);
        UIManager.put("Viewport.background", BG);
        UIManager.put("ScrollPane.background", BG);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.disabledForeground", TEXT3);
        UIManager.put("Component.accentColor", INK);
        UIManager.put("Component.focusColor", BORDER);
        UIManager.put("Component.focusedBorderColor", INK);
        UIManager.put("Component.borderColor", BORDER);
        UIManager.put("Component.disabledBorderColor", BORDER);
        UIManager.put("Component.arc", 8);
        UIManager.put("Component.focusWidth", 0);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Button.arc", 8);
        UIManager.put("TextComponent.arc", 8);
        UIManager.put("CheckBox.arc", 5);
        UIManager.put("CheckBox.foreground", TEXT);
        UIManager.put("CheckBox.background", BG);
        UIManager.put("ProgressBar.arc", 999);
        UIManager.put("ProgressBar.background", new Color(0xf0f0f2));
        UIManager.put("ProgressBar.foreground", INK);
        UIManager.put("ComboBox.background", BG);
        UIManager.put("ComboBox.buttonBackground", BG);
        UIManager.put("ComboBox.foreground", TEXT);
        UIManager.put("ComboBox.buttonArrowColor", TEXT2);
        UIManager.put("ComboBox.buttonHoverArrowColor", INK);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.showButtons", false);
        UIManager.put("ScrollBar.thumb", new Color(0xd4d4d8));
        UIManager.put("ScrollBar.track", BG);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("TitlePane.background", BG);
        UIManager.put("TitlePane.foreground", TEXT2);
        UIManager.put("TitlePane.showIcon", false);
        UIManager.put("TitlePane.buttonHoverBackground", HOVER);
        UIManager.put("TitlePane.buttonPressedBackground", SELECTED);
        UIManager.put("OptionPane.background", BG);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("PopupMenu.background", BG);
        UIManager.put("PopupMenu.borderColor", BORDER);
        UIManager.put("ToolTip.background", INK);
        UIManager.put("ToolTip.foreground", Color.WHITE);
        UIManager.put("List.background", SIDEBAR);
        UIManager.put("List.foreground", TEXT);
        UIManager.put("TextField.selectionBackground", INK_HOVER);
        UIManager.put("TextField.selectionForeground", Color.WHITE);
        UIManager.put("TextField.caretForeground", INK);
        UIManager.put("TextField.placeholderForeground", TEXT3);
        UIManager.put("TextField.disabledBackground", SIDEBAR);
        UIManager.put("ComboBox.selectionBackground", HOVER);
        UIManager.put("ComboBox.selectionForeground", TEXT);
        UIManager.put("ComboBox.buttonSeparatorColor", BG);
        UIManager.put("ComboBox.buttonDisabledSeparatorColor", BG);
        UIManager.put("ComboBox.disabledBackground", SIDEBAR);
        UIManager.put("CheckBox.icon.borderColor", new Color(0xc4c4c8));
        UIManager.put("CheckBox.icon.hoverBorderColor", new Color(0xa1a1aa));
        UIManager.put("CheckBox.icon.focusedBorderColor", INK);
        UIManager.put("CheckBox.icon.focusedBackground", BG);
        UIManager.put("CheckBox.icon.hoverBackground", HOVER);
        UIManager.put("CheckBox.icon.pressedBackground", SELECTED);
        UIManager.put("CheckBox.icon.selectedBorderColor", INK);
        UIManager.put("CheckBox.icon.checkmarkColor", INK);
        UIManager.put("CheckBox.icon[filled].selectedBackground", INK);
        UIManager.put("CheckBox.icon[filled].selectedBorderColor", INK);
        UIManager.put("CheckBox.icon[filled].hoverSelectedBackground", INK_HOVER);
        UIManager.put("CheckBox.icon[filled].pressedSelectedBackground", INK_PRESSED);
        UIManager.put("CheckBox.icon[filled].focusedSelectedBackground", INK);
        UIManager.put("CheckBox.icon[filled].focusedSelectedBorderColor", INK);
        UIManager.put("CheckBox.icon[filled].hoverSelectedBorderColor", INK_HOVER);
        UIManager.put("CheckBox.icon[filled].pressedSelectedBorderColor", INK_PRESSED);
        UIManager.put("CheckBox.icon[filled].checkmarkColor", Color.WHITE);
        UIManager.put("CheckBox.icon[filled].focusedCheckmarkColor", Color.WHITE);
        UIManager.put("TitlePane.font", new FontUIResource(ui(12, Font.PLAIN)));
        UIManager.put("TitlePane.unifiedBackground", true);
    }

    private static String pickFamily(String... candidates) {
        Set<String> available = new HashSet<>(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String c : candidates) {
            if (available.contains(c)) {
                return c;
            }
        }
        return candidates[candidates.length - 1];
    }

    public static Font ui(float size, int style) {
        return new Font(uiFamily, style, Math.round(size)).deriveFont(size);
    }

    public static Font mono(float size, int style) {
        return new Font(monoFamily, style, Math.round(size)).deriveFont(size);
    }

    public static String monoFamily() {
        return monoFamily;
    }
}
