package mcs.ui;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 自绘的极简弹窗：白底、无图标、按钮克制，带淡入上浮动画。
 */
public final class Dialogs {
    private Dialogs() {
    }

    private static Window windowOf(Component c) {
        if (c instanceof Window w) {
            return w;
        }
        return c == null ? null : javax.swing.SwingUtilities.getWindowAncestor(c);
    }

    private static String html(String message) {
        String esc = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
        return "<html><body style='width:340px'>" + esc + "</body></html>";
    }

    private static JDialog baseDialog(Window owner, String title) {
        JDialog dlg = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dlg.setResizable(false);
        dlg.getRootPane().registerKeyboardAction(e -> dlg.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dlg.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                dlg.dispose();
            }
        });
        return dlg;
    }

    /**
     * 返回被点击的选项下标（从 0 开始），按 Esc 或关闭返回 -1。
     */
    public static int option(Component parent, String title, String message, String[] options, int defaultIndex) {
        final int[] result = {-1};
        Window owner = windowOf(parent);
        JDialog dlg = baseDialog(owner, title);
        Reveal reveal = new Reveal(new BorderLayout(0, 18));
        reveal.setBorder(new EmptyBorder(22, 24, 18, 24));

        JLabel msg = new JLabel(html(message));
        msg.setFont(Theme.ui(13, Font.PLAIN));
        msg.setForeground(Theme.TEXT);
        msg.setVerticalAlignment(SwingConstants.TOP);
        reveal.add(msg, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        int def = Math.max(0, Math.min(defaultIndex, options.length - 1));
        JButton defBtn = null;
        for (int i = options.length - 1; i >= 0; i--) {
            final int idx = i;
            JButton b = (i == def) ? Ui.primary(options[i]) : Ui.outline(options[i]);
            if (i == def) {
                defBtn = b;
                dlg.getRootPane().setDefaultButton(b);
            }
            b.addActionListener(e -> {
                result[0] = idx;
                dlg.dispose();
            });
            btns.add(b);
        }
        reveal.add(btns, BorderLayout.SOUTH);
        dlg.setContentPane(reveal);
        dlg.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                reveal.play(200, 0, 8);
            }
        });
        dlg.pack();
        dlg.setLocationRelativeTo(owner);
        dlg.setVisible(true);
        return result[0];
    }

    public static boolean confirm(Component parent, String title, String message, String yesText, String noText) {
        return option(parent, title, message, new String[]{yesText, noText}, 0) == 0;
    }

    public static void message(Component parent, String title, String message) {
        option(parent, title, message, new String[]{"知道了"}, 0);
    }

    /**
     * 单行文本输入框：确定返回文本，取消/按 X 返回 null。
     */
    public static String input(Component parent, String title, String message, String initial) {
        final String[] result = {null};
        Window owner = windowOf(parent);
        JDialog dlg = baseDialog(owner, title);
        Reveal reveal = new Reveal(new BorderLayout(0, 14));
        reveal.setBorder(new EmptyBorder(22, 24, 18, 24));

        JLabel msg = new JLabel(html(message));
        msg.setFont(Theme.ui(13, Font.PLAIN));
        msg.setForeground(Theme.TEXT);
        reveal.add(msg, BorderLayout.NORTH);

        javax.swing.JTextField field = new javax.swing.JTextField(initial == null ? "" : initial);
        Ui.styleField(field);
        field.setPreferredSize(new Dimension(420, 36));
        reveal.add(field, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        JButton cancel = Ui.outline("取消");
        JButton ok = Ui.primary("确定");
        cancel.addActionListener(e -> dlg.dispose());
        ok.addActionListener(e -> {
            result[0] = field.getText().trim();
            dlg.dispose();
        });
        field.addActionListener(e -> ok.doClick());
        btns.add(cancel);
        btns.add(ok);
        reveal.add(btns, BorderLayout.SOUTH);

        dlg.setContentPane(reveal);
        dlg.getRootPane().setDefaultButton(ok);
        dlg.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                reveal.play(200, 0, 8);
                javax.swing.SwingUtilities.invokeLater(field::requestFocusInWindow);
            }
        });
        dlg.pack();
        dlg.setLocationRelativeTo(owner);
        dlg.setVisible(true);
        return result[0];
    }

    /**
     * 选择列表：点选项返回其文本，取消返回 null。
     */
    public static String choice(Component parent, String title, String message, String[] options, String initial) {
        final String[] result = {null};
        Window owner = windowOf(parent);
        JDialog dlg = baseDialog(owner, title);
        Reveal reveal = new Reveal(new BorderLayout(0, 16));
        reveal.setBorder(new EmptyBorder(22, 24, 20, 24));

        JLabel msg = new JLabel(html(message));
        msg.setFont(Theme.ui(13, Font.PLAIN));
        msg.setForeground(Theme.TEXT);
        reveal.add(msg, BorderLayout.NORTH);

        JPanel list = new JPanel();
        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setPreferredSize(new Dimension(340, options.length * 44));

        JButton defBtn = null;
        for (String opt : options) {
            JButton b = opt.equals(initial) ? Ui.primary(opt) : Ui.outline(opt);
            b.setAlignmentX(Component.LEFT_ALIGNMENT);
            b.setHorizontalAlignment(SwingConstants.CENTER);
            b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            b.setPreferredSize(new Dimension(340, 36));
            if (opt.equals(initial)) {
                defBtn = b;
            }
            b.addActionListener(e -> {
                result[0] = opt;
                dlg.dispose();
            });
            list.add(b);
            list.add(Box.createVerticalStrut(8));
        }
        if (defBtn != null) {
            dlg.getRootPane().setDefaultButton(defBtn);
        }
        reveal.add(list, BorderLayout.CENTER);
        dlg.setContentPane(reveal);
        dlg.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                reveal.play(200, 0, 8);
            }
        });
        dlg.pack();
        dlg.setLocationRelativeTo(owner);
        dlg.setVisible(true);
        return result[0];
    }
}
