package mcs.ui;

import com.formdev.flatlaf.FlatClientProperties;
import mcs.core.ServerProcess;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class ConsolePanel extends JPanel {
    private static final int TRIM_THRESHOLD = 220_000;
    private static final String EMPTY_HINT = "启动服务器后，日志和输出会显示在这里。";

    private final JTextPane pane = new JTextPane();
    private final StyledDocument doc;
    private final JScrollPane scroll;
    private final JTextField input = new JTextField();
    private final JButton sendBtn = Ui.outline("发送", Icons.Kind.SEND);
    private final Consumer<String> onSend;
    private final List<Runnable> styleResetters = new ArrayList<>();

    private final List<ServerProcess.LogLine> pending = new ArrayList<>();
    private final Timer flushTimer;

    private AttributeSet styleOut;
    private AttributeSet stylePrefix;
    private AttributeSet styleSystem;
    private AttributeSet styleCmd;
    private AttributeSet styleWarn;
    private AttributeSet styleErr;
    private int fontSize;

    private ServerProcess proc;
    private boolean active;
    private boolean showingHint;
    private boolean scrollPending;

    public ConsolePanel(Consumer<String> onSend) {
        this.onSend = onSend;
        this.fontSize = mcs.App.settings().consoleFontSize;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());
        setBorder(new EmptyBorder(20, 40, 20, 40));

        // ---- 页头 ----
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new javax.swing.BoxLayout(header, javax.swing.BoxLayout.Y_AXIS));
        header.setBorder(new EmptyBorder(0, 0, 10, 0));
        JLabel title = Ui.label("控制台", 20, Font.BOLD, Theme.INK);
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = Ui.label("服务器输出会实时显示在这里，在底部输入指令并按回车发送。", 12, Font.PLAIN, Theme.TEXT2);
        sub.setAlignmentX(LEFT_ALIGNMENT);
        header.add(title);
        header.add(javax.swing.Box.createVerticalStrut(6));
        header.add(sub);
        add(header, BorderLayout.NORTH);

        // ---- 输出区 ----
        pane.setEditable(false);
        pane.setBackground(Theme.BG);
        pane.setBorder(new EmptyBorder(2, 0, 2, 8));
        pane.setFont(Theme.mono(fontSize, Font.PLAIN));
        pane.setSelectionColor(new Color(0xdfe1e6));
        pane.setSelectedTextColor(Theme.INK);
        doc = pane.getStyledDocument();
        initStyles();
        pane.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (input.isEnabled()) {
                    input.requestFocusInWindow();
                }
            }
        });

        scroll = new JScrollPane(pane);
        scroll.setBorder(null);
        scroll.setBackground(Theme.BG);
        scroll.getViewport().setBackground(Theme.BG);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(22);
        scroll.getVerticalScrollBar().setBlockIncrement(200);
        add(scroll, BorderLayout.CENTER);

        // ---- 输入区 ----
        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        bottom.setOpaque(false);
        bottom.setBorder(new EmptyBorder(12, 0, 0, 0));
        Ui.styleField(input);
        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "服务器未运行");
        input.setEnabled(false);
        sendBtn.setEnabled(false);
        input.addActionListener(e -> submit());
        sendBtn.addActionListener(e -> submit());
        bottom.add(input, BorderLayout.CENTER);
        bottom.add(sendBtn, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        // 每 30ms 合并一次日志写入，避免逐行刷新导致卡顿
        flushTimer = new Timer(30, e -> flush());
        flushTimer.setCoalesce(true);
    }

    private void initStyles() {
        styleOut = style(new Color(0x27272a));
        stylePrefix = style(new Color(0xa1a1aa));
        styleSystem = style(Theme.TEXT3);
        styleCmd = style(Theme.INK);
        styleWarn = style(new Color(0xb45309));
        styleErr = style(new Color(0xdc2626));
    }

    private AttributeSet style(Color color) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        StyleConstants.setFontFamily(a, Theme.monoFamily());
        StyleConstants.setFontSize(a, fontSize);
        StyleConstants.setForeground(a, color);
        return a;
    }

    public void setInstance(ServerProcess proc) {
        this.proc = proc;
        flushTimer.stop();
        pending.clear();
        showingHint = false;
        try {
            doc.remove(0, doc.getLength());
        } catch (BadLocationException ignored) {
        }
        if (proc != null) {
            List<ServerProcess.LogLine> snap = proc.snapshot();
            if (!snap.isEmpty()) {
                insertLines(snap);
            } else {
                insert(EMPTY_HINT + "\n", styleSystem);
                showingHint = true;
            }
        }
        jumpToBottom();
    }

    public void append(ServerProcess.LogLine line) {
        pending.add(line);
        if (!flushTimer.isRunning()) {
            flushTimer.start();
        }
    }

    private void flush() {
        if (pending.isEmpty()) {
            flushTimer.stop();
            return;
        }
        List<ServerProcess.LogLine> batch = new ArrayList<>(pending);
        pending.clear();
        flushTimer.stop();
        boolean stick = isNearBottom();
        if (showingHint) {
            try {
                doc.remove(0, doc.getLength());
            } catch (BadLocationException ignored) {
            }
            showingHint = false;
        }
        insertLines(batch);
        if (doc.getLength() > TRIM_THRESHOLD) {
            trim();
        }
        if (stick) {
            scheduleScrollToBottom();
        }
    }

    private void insertLines(List<ServerProcess.LogLine> lines) {
        for (ServerProcess.LogLine line : lines) {
            if (line.kind() == ServerProcess.Kind.SYSTEM) {
                String t = line.text();
                insert(t + "\n", t.startsWith(">") ? styleCmd : styleSystem);
            } else {
                String t = line.text();
                if (t.startsWith("[") && t.contains("]:")) {
                    int idx = t.indexOf("]:");
                    String prefix = t.substring(0, idx + 1);
                    String rest = t.substring(idx + 1);
                    AttributeSet ps = stylePrefix;
                    if (prefix.contains("ERROR") || prefix.contains("FATAL")) {
                        ps = styleErr;
                    } else if (prefix.contains("WARN")) {
                        ps = styleWarn;
                    }
                    insert(prefix, ps);
                    insert(rest + "\n", restStyle(rest));
                } else {
                    insert(t + "\n", restStyle(t));
                }
            }
        }
    }

    private AttributeSet restStyle(String t) {
        if (t.contains("ERROR") || t.contains("FATAL") || t.contains("Exception") || t.startsWith("\tat ")
                || t.startsWith("Caused by")) {
            return styleErr;
        }
        if (t.contains("WARN")) {
            return styleWarn;
        }
        return styleOut;
    }

    private void insert(String text, AttributeSet style) {
        try {
            doc.insertString(doc.getLength(), text, style);
        } catch (BadLocationException ignored) {
        }
    }

    private void trim() {
        try {
            int start = Math.min(40_000, doc.getLength() - 1);
            String tail = doc.getText(start, Math.min(4000, doc.getLength() - start));
            int nl = tail.indexOf('\n');
            doc.remove(0, start + (nl >= 0 ? nl + 1 : 0));
        } catch (BadLocationException ignored) {
        }
    }

    private boolean isNearBottom() {
        JScrollBar sb = scroll.getVerticalScrollBar();
        return sb.getMaximum() - (sb.getValue() + sb.getVisibleAmount()) <= 60;
    }

    private void jumpToBottom() {
        SwingUtilities.invokeLater(() -> {
            pane.setCaretPosition(doc.getLength());
            JScrollBar sb = scroll.getVerticalScrollBar();
            sb.setValue(sb.getMaximum());
        });
    }

    private void scheduleScrollToBottom() {
        if (scrollPending) {
            return;
        }
        scrollPending = true;
        SwingUtilities.invokeLater(() -> {
            scrollPending = false;
            pane.setCaretPosition(doc.getLength());
            JScrollBar sb = scroll.getVerticalScrollBar();
            sb.setValue(sb.getMaximum());
        });
    }

    public void setActive(boolean active) {
        this.active = active;
        input.setEnabled(active);
        sendBtn.setEnabled(active);
        input.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, active ? "输入指令，回车发送" : "服务器未运行");
        input.repaint();
    }

    /**
     * 应用设置里修改的日志字号，并重绘当前控制台内容。
     */
    public void applyFontSize(int size) {
        if (size == fontSize) {
            return;
        }
        fontSize = size;
        pane.setFont(Theme.mono(fontSize, Font.PLAIN));
        initStyles();
        ServerProcess cur = proc;
        setInstance(cur);
    }

    private void submit() {
        String text = input.getText().trim();
        if (text.isEmpty() || !active || proc == null) {
            return;
        }
        onSend.accept(text);
        input.setText("");
        input.requestFocusInWindow();
    }
}
