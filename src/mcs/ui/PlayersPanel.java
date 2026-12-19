package mcs.ui;

import mcs.core.Instance;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;

/**
 * 玩家页：服务器运行时通过控制台指令快速管理玩家（OP / 白名单 / 踢出 / 封禁）。
 */
public class PlayersPanel extends JPanel {
    private static final int MAXW = 780;

    private final MainFrame host;
    private Instance inst;
    private boolean active;

    private final JTextField nameField = new JTextField();
    private final JButton opBtn = Ui.outline("设为 OP");
    private final JButton deopBtn = Ui.outline("取消 OP");
    private final JButton wlAddBtn = Ui.outline("加入白名单");
    private final JButton wlRemoveBtn = Ui.outline("移出白名单");
    private final JButton kickBtn = Ui.outline("踢出服务器");
    private final JButton banBtn = Ui.danger("封禁");
    private final JButton pardonBtn = Ui.outline("解封");
    private final JLabel hintLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final List<JButton> actionBtns = new ArrayList<>();

    public PlayersPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());

        JPanel content = new JPanel();
        content.setBackground(Theme.BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel title = Ui.label("玩家", 20, Font.BOLD, Theme.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = Ui.label("服务器运行时，用指令快速管理玩家；指令结果会显示在控制台。", 12, Font.PLAIN, Theme.TEXT2);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(6));
        content.add(sub);
        content.add(Box.createVerticalStrut(18));

        Ui.styleField(nameField);
        nameField.putClientProperty(com.formdev.flatlaf.FlatClientProperties.PLACEHOLDER_TEXT, "输入玩家名（正版账号的 ID）");

        // ---- 玩家名 ----
        Ui.Card nameCard = new Ui.Card(new BorderLayout());
        nameCard.setBorder(new EmptyBorder(16, 18, 16, 18));
        nameCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        nameCard.setMaximumSize(new Dimension(MAXW, 108));
        JPanel nameRow = new JPanel(new BorderLayout(12, 0));
        nameRow.setOpaque(false);
        nameRow.add(new Ui.IconTile(Icons.Kind.USER, 34), BorderLayout.WEST);
        JPanel nameCol = new JPanel();
        nameCol.setOpaque(false);
        nameCol.setLayout(new BoxLayout(nameCol, BoxLayout.Y_AXIS));
        JLabel nl = Ui.label("玩家名", 13, Font.BOLD, Theme.INK);
        nl.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel nc = Ui.label("填好后点下面的按钮，等价于在控制台输入对应指令。", 12, Font.PLAIN, Theme.TEXT2);
        nc.setAlignmentX(Component.LEFT_ALIGNMENT);
        nameCol.add(nl);
        nameCol.add(Box.createVerticalStrut(3));
        nameCol.add(nc);
        nameRow.add(nameCol, BorderLayout.CENTER);
        nameCard.add(nameRow, BorderLayout.NORTH);
        JPanel nameFieldRow = new JPanel(new BorderLayout());
        nameFieldRow.setOpaque(false);
        nameFieldRow.setBorder(new EmptyBorder(12, 46, 0, 0));
        nameFieldRow.add(nameField, BorderLayout.CENTER);
        nameCard.add(nameFieldRow, BorderLayout.CENTER);
        content.add(nameCard);
        content.add(Box.createVerticalStrut(14));

        // ---- 权限 ----
        Ui.Card permCard = new Ui.Card(new BorderLayout());
        permCard.setBorder(new EmptyBorder(16, 18, 16, 18));
        permCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        permCard.setMaximumSize(new Dimension(MAXW, 172));
        permCard.add(cardHead(Icons.Kind.SHIELD, "权限", "管理 OP 与白名单（白名单需在配置里开启后才生效）。"), BorderLayout.NORTH);
        JPanel permBtns = flow(opBtn, deopBtn, wlAddBtn, wlRemoveBtn);
        permBtns.setBorder(new EmptyBorder(0, 46, 0, 0));
        permCard.add(permBtns, BorderLayout.CENTER);
        content.add(permCard);
        content.add(Box.createVerticalStrut(14));

        // ---- 处罚 ----
        Ui.Card punCard = new Ui.Card(new BorderLayout());
        punCard.setBorder(new EmptyBorder(16, 18, 16, 18));
        punCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        punCard.setMaximumSize(new Dimension(MAXW, 172));
        punCard.add(cardHead(Icons.Kind.STOP, "处罚", "踢出、封禁与解封玩家。"), BorderLayout.NORTH);
        JPanel punBtns = flow(kickBtn, banBtn, pardonBtn);
        punBtns.setBorder(new EmptyBorder(0, 46, 0, 0));
        punCard.add(punBtns, BorderLayout.CENTER);
        content.add(punCard);
        content.add(Box.createVerticalStrut(14));

        hintLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(hintLabel);
        content.add(Box.createVerticalStrut(20));

        add(Ui.scroll(content, new Insets(20, 40, 24, 40)), BorderLayout.CENTER);

        actionBtns.add(opBtn);
        actionBtns.add(deopBtn);
        actionBtns.add(wlAddBtn);
        actionBtns.add(wlRemoveBtn);
        actionBtns.add(kickBtn);
        actionBtns.add(banBtn);
        actionBtns.add(pardonBtn);

        opBtn.addActionListener(e -> act("op"));
        deopBtn.addActionListener(e -> act("deop"));
        wlAddBtn.addActionListener(e -> act("whitelist add"));
        wlRemoveBtn.addActionListener(e -> act("whitelist remove"));
        kickBtn.addActionListener(e -> act("kick"));
        banBtn.addActionListener(e -> act("ban"));
        pardonBtn.addActionListener(e -> act("pardon"));
        applyState();
    }

    private JPanel cardHead(Icons.Kind kind, String title, String caption) {
        JPanel p = new JPanel(new BorderLayout(12, 0));
        p.setOpaque(false);
        p.add(new Ui.IconTile(kind, 34), BorderLayout.WEST);
        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));
        JLabel t = Ui.label(title, 14, Font.BOLD, Theme.INK);
        t.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel c = Ui.label(caption, 12, Font.PLAIN, Theme.TEXT2);
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        col.add(t);
        col.add(Box.createVerticalStrut(3));
        col.add(c);
        p.add(col, BorderLayout.CENTER);
        return p;
    }

    private static JPanel flow(JButton... btns) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        p.setOpaque(false);
        for (JButton b : btns) {
            p.add(b);
        }
        return p;
    }

    void load(Instance inst) {
        this.inst = inst;
        nameField.setText("");
        hintLabel.setText(" ");
        applyState();
    }

    void setActive(boolean active) {
        this.active = active;
        applyState();
    }

    private void applyState() {
        nameField.setEnabled(active);
        for (JButton b : actionBtns) {
            b.setEnabled(active);
        }
        if (inst == null) {
            return;
        }
        if (active) {
            hintLabel.setForeground(Theme.TEXT2);
            hintLabel.setText("服务器运行中，指令会直接发到控制台。");
        } else {
            hintLabel.setForeground(Theme.TEXT2);
            hintLabel.setText("先启动服务器，才能在线管理玩家。");
        }
    }

    private void act(String baseCommand) {
        if (inst == null) {
            return;
        }
        String name = nameField.getText().trim();
        if (name.isEmpty()) {
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText("先在上面填玩家名。");
            nameField.requestFocusInWindow();
            return;
        }
        if (name.contains(" ")) {
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText("玩家名不能包含空格。");
            return;
        }
        boolean sent = host.sendToInstance(inst, baseCommand + " " + name);
        if (sent) {
            hintLabel.setForeground(Theme.GREEN);
            hintLabel.setText("已发送 /" + baseCommand + " " + name + "，结果看控制台。");
            host.openConsoleFor(inst);
        } else {
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText("服务器未运行，指令没有发送。");
        }
    }
}
