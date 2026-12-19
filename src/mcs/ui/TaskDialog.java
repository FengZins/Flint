package mcs.ui;

import mcs.core.Progress;

import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 模态任务进度框：执行后台任务、展示进度，失败时在框内显示原因。
 */
public final class TaskDialog {
    public interface Task<T> {
        T run(Progress p) throws Exception;
    }

    private record Update(String status, long done, long total) {
    }

    private TaskDialog() {
    }

    /**
     * 阻塞直到任务完成或用户关闭。成功返回任务结果；失败返回 null（错误已在框内展示）。
     */
    public static <T> T run(Window owner, String title, String initialStatus, Task<T> task) {
        JDialog dlg = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dlg.setResizable(false);

        Reveal reveal = new Reveal(new BorderLayout(0, 14));
        reveal.setBorder(new EmptyBorder(22, 24, 18, 24));

        JLabel status = Ui.label(initialStatus, 13, Font.PLAIN, Theme.TEXT);
        SmoothBar bar = new SmoothBar();
        bar.setPreferredSize(new Dimension(360, 7));
        bar.setIndeterminate(true);

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        top.add(status, BorderLayout.NORTH);
        top.add(bar, BorderLayout.CENTER);
        reveal.add(top, BorderLayout.CENTER);

        JButton close = Ui.outline("关闭");
        close.setVisible(false);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        bottom.setOpaque(false);
        bottom.add(close);
        reveal.add(bottom, BorderLayout.SOUTH);

        dlg.setContentPane(reveal);
        dlg.pack();
        dlg.setLocationRelativeTo(owner);
        boolean[] cancelled = {false};
        dlg.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                reveal.play(200, 0, 8);
            }

            @Override
            public void windowClosing(WindowEvent e) {
                cancelled[0] = true;
                dlg.dispose();
            }
        });

        AtomicReference<T> result = new AtomicReference<>();
        String[] lastStatus = {initialStatus};

        close.addActionListener(e -> dlg.dispose());

        SwingWorker<T, Update> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.run((s, done, total) -> publish(new Update(s, done, total)));
            }

            @Override
            protected void process(List<Update> chunks) {
                Update u = chunks.get(chunks.size() - 1);
                if (u.status() != null) {
                    lastStatus[0] = u.status();
                }
                String text = lastStatus[0];
                if (u.total() > 0) {
                    int pct = (int) Math.min(100, u.done() * 100 / u.total());
                    if (bar.isIndeterminate()) {
                        bar.setIndeterminate(false);
                        bar.setValue(0);
                    }
                    bar.animateTo(pct);
                    status.setText(text + "  " + pct + "%");
                } else {
                    if (!bar.isIndeterminate()) {
                        bar.setIndeterminate(true);
                    }
                    status.setText(text);
                }
            }

            @Override
            protected void done() {
                try {
                    result.set(get());
                    dlg.dispose();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    bar.setVisible(false);
                    status.setForeground(Theme.RED);
                    status.setText("<html><body style='width:340px'>" + escape(MainFrame.friendly(cause)) + "</body></html>");
                    close.setVisible(true);
                    dlg.pack();
                    dlg.setLocationRelativeTo(owner);
                }
            }
        };
        worker.execute();
        dlg.setVisible(true);
        return cancelled[0] ? null : result.get();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }
}
