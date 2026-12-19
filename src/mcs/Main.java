package mcs;

import mcs.ui.MainFrame;
import mcs.ui.Theme;

import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            System.setProperty("flatlaf.useWindowDecorations", "true");
        }
        Theme.install();
        mcs.ui.Anim.enabled = !App.settings().reduceMotion;
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
