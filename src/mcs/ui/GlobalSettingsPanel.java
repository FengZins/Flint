package mcs.ui;

import mcs.App;
import mcs.core.AppSettings;
import mcs.core.JavaInfo;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Insets;
import java.util.List;

/**
 * 全局设置页（侧栏左下角「设置」进入）。
 */
public class GlobalSettingsPanel extends JPanel {
    private static final int MAXW = 720;
    private final MainFrame host;
    private final JTextField memField = new JTextField();
    private final JCheckBox autoRestartBox = Ui.checkBox("新实例默认开启「意外退出自动重启」");
    private final JCheckBox confirmExitBox = Ui.checkBox("退出时如果有服务器在运行，先询问我");
    private final JCheckBox bmclBox = Ui.checkBox("Vanilla 优先使用 BMCLAPI 国内镜像（推荐）");
    private final JCheckBox tunaBox = Ui.checkBox("下载 Java 时优先使用清华镜像（推荐）");
    private final JCheckBox reduceMotionBox = Ui.checkBox("减少动效（关闭过渡和滑入动画）");
    private final JComboBox<String> fontCombo = new JComboBox<>(new String[]{"12", "13", "14", "15"});
    private final JLabel javaInfo = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final JButton downloadJavaBtn = Ui.outline("下载 Java…", Icons.Kind.DOWNLOAD);
    private final JTextField afdianField = new JTextField();
    private final JLabel dataDirLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final JButton openDataBtn = Ui.outline("打开数据目录", Icons.Kind.FOLDER);
    private final JButton saveBtn = Ui.primary("保存设置");
    private final JLabel hintLabel = Ui.label(" ", 12, Font.PLAIN, Theme.TEXT2);
    private final Timer hintTimer;
    private boolean loading;

    public GlobalSettingsPanel(MainFrame host) {
        this.host = host;
        setBackground(Theme.BG);
        setLayout(new BorderLayout());

        hintTimer = new Timer(2600, e -> {
            hintLabel.setForeground(Theme.TEXT2);
            hintLabel.setText(" ");
        });
        hintTimer.setRepeats(false);

        Ui.styleField(memField);
        Ui.styleField(afdianField);
        afdianField.setPreferredSize(new Dimension(360, 34));
        Ui.styleCombo(fontCombo);
        memField.setPreferredSize(new Dimension(140, 34));

        JPanel content = new JPanel();
        content.setBackground(Theme.BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel title = Ui.label("设置", 20, Font.BOLD, Theme.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = Ui.label("全局设置，对所有实例生效。", 12, Font.PLAIN, Theme.TEXT2);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(title);
        content.add(Box.createVerticalStrut(6));
        content.add(sub);
        content.add(Box.createVerticalStrut(20));

        content.add(section("启动与退出"));
        JPanel memRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        memRow.setOpaque(false);
        memRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel memCaption = Ui.label("新实例默认最大内存 (MB)", 12, Font.PLAIN, Theme.TEXT2);
        memCaption.setBorder(new EmptyBorder(0, 0, 0, 10));
        memRow.add(memCaption);
        memRow.add(memField);
        memRow.setMaximumSize(new Dimension(MAXW, 36));
        content.add(memRow);
        content.add(Box.createVerticalStrut(8));
        addCheck(content, autoRestartBox);
        addCheck(content, confirmExitBox);

        content.add(gap());

        content.add(section("下载"));
        addCheck(content, bmclBox);
        addCheck(content, tunaBox);

        content.add(gap());

        content.add(section("控制台与动效"));
        JPanel fontRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        fontRow.setOpaque(false);
        fontRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel fontCaption = Ui.label("控制台日志字号", 12, Font.PLAIN, Theme.TEXT2);
        fontCaption.setBorder(new EmptyBorder(0, 0, 0, 10));
        fontCombo.setPreferredSize(new Dimension(90, 34));
        fontRow.add(fontCaption);
        fontRow.add(fontCombo);
        fontRow.setMaximumSize(new Dimension(MAXW, 36));
        content.add(fontRow);
        content.add(Box.createVerticalStrut(8));
        addCheck(content, reduceMotionBox);

        content.add(gap());

        content.add(section("Java 运行时"));
        JPanel javaRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        javaRow.setOpaque(false);
        javaRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        javaInfo.setBorder(new EmptyBorder(0, 0, 0, 12));
        javaRow.add(javaInfo);
        javaRow.add(downloadJavaBtn);
        javaRow.setMaximumSize(new Dimension(MAXW, 38));
        content.add(javaRow);

        content.add(gap());

        content.add(section("数据"));
        JPanel dataRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        dataRow.setOpaque(false);
        dataRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        dataDirLabel.setBorder(new EmptyBorder(0, 0, 0, 12));
        dataRow.add(dataDirLabel);
        dataRow.add(openDataBtn);
        dataRow.setMaximumSize(new Dimension(MAXW, 38));
        content.add(dataRow);

        content.add(gap());

        content.add(section("赞助"));
        JPanel afdianRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        afdianRow.setOpaque(false);
        afdianRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel afdianCaption = Ui.label("爱发电主页链接", 12, Font.PLAIN, Theme.TEXT2);
        afdianCaption.setBorder(new EmptyBorder(0, 0, 0, 10));
        afdianRow.add(afdianCaption);
        afdianRow.add(afdianField);
        afdianRow.setMaximumSize(new Dimension(MAXW, 36));
        content.add(afdianRow);
        content.add(Box.createVerticalStrut(5));
        JLabel afdianHint = Ui.label("显示在「关于」页的爱发电链接，默认是作者主页，可改成你自己的。", 12, Font.PLAIN, Theme.TEXT3);
        afdianHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(afdianHint);

        content.add(Box.createVerticalStrut(26));
        JPanel saveRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        saveRow.setOpaque(false);
        saveRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        saveRow.add(saveBtn);
        saveRow.add(hintLabel);
        saveRow.setMaximumSize(new Dimension(MAXW, 40));
        content.add(saveRow);

        add(Ui.scroll(content, new Insets(24, 40, 24, 40)), BorderLayout.CENTER);

        saveBtn.addActionListener(e -> save());
        openDataBtn.addActionListener(e -> host.openDataDir());
        downloadJavaBtn.addActionListener(e -> host.downloadJavaFlow(0, info -> refreshJavaInfo()));
    }

    private static JLabel section(String text) {
        JLabel l = Ui.label(text, 13, Font.BOLD, Theme.INK);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        l.setBorder(new EmptyBorder(0, 0, 10, 0));
        l.setMaximumSize(new Dimension(MAXW, 30));
        return l;
    }

    private static void addCheck(JPanel content, JCheckBox box) {
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(box);
        content.add(Box.createVerticalStrut(6));
    }

    private static JPanel gap() {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(MAXW, 35));
        p.setPreferredSize(new Dimension(100, 35));
        p.setBorder(new EmptyBorder(14, 0, 14, 0));
        p.add(Ui.hairline(), BorderLayout.CENTER);
        return p;
    }

    public void load() {
        loading = true;
        AppSettings s = App.settings();
        memField.setText(String.valueOf(s.defaultMaxMemMb));
        autoRestartBox.setSelected(s.defaultAutoRestart);
        confirmExitBox.setSelected(s.confirmOnExit);
        bmclBox.setSelected(s.useBmcl);
        tunaBox.setSelected(s.preferTunaJava);
        reduceMotionBox.setSelected(s.reduceMotion);
        fontCombo.setSelectedItem(String.valueOf(s.consoleFontSize));
        afdianField.setText(s.afdianUrl == null ? "" : s.afdianUrl);
        dataDirLabel.setText(App.dataDir().toString());
        refreshJavaInfo();
        loading = false;
        hintTimer.stop();
        hintLabel.setForeground(Theme.TEXT2);
        hintLabel.setText(" ");
    }

    public void refreshJavaInfo() {
        List<JavaInfo> js = host.javas();
        if (js.isEmpty()) {
            javaInfo.setText("未检测到可用的 Java");
            return;
        }
        StringBuilder sb = new StringBuilder("已检测到 ").append(js.size()).append(" 个：");
        int n = Math.min(js.size(), 3);
        for (int i = 0; i < n; i++) {
            if (i > 0) {
                sb.append("、");
            }
            sb.append("Java ").append(js.get(i).major());
        }
        if (js.size() > n) {
            sb.append(" 等");
        }
        javaInfo.setText(sb.toString());
    }

    private void save() {
        if (loading) {
            return;
        }
        Integer mem = null;
        try {
            mem = Integer.parseInt(memField.getText().trim());
        } catch (Exception ignored) {
        }
        if (mem == null || mem < 256 || mem > 131072) {
            hintTimer.stop();
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText("默认最大内存需要是 256–131072 的数字（MB）");
            return;
        }
        AppSettings s = App.settings();
        s.defaultMaxMemMb = mem;
        s.defaultAutoRestart = autoRestartBox.isSelected();
        s.confirmOnExit = confirmExitBox.isSelected();
        String afdianText = afdianField.getText().trim();
        s.afdianUrl = afdianText.isEmpty() ? mcs.App.AFDIAN_URL : afdianText;
        s.useBmcl = bmclBox.isSelected();
        s.preferTunaJava = tunaBox.isSelected();
        s.reduceMotion = reduceMotionBox.isSelected();
        try {
            s.consoleFontSize = Integer.parseInt(String.valueOf(fontCombo.getSelectedItem()));
        } catch (Exception ignored) {
        }
        try {
            s.save();
            host.applySettingsChanged();
            hintTimer.stop();
            hintLabel.setForeground(Theme.GREEN);
            hintLabel.setText("已保存");
            hintTimer.restart();
        } catch (Exception ex) {
            hintLabel.setForeground(Theme.RED);
            hintLabel.setText("保存失败：" + MainFrame.friendly(ex));
        }
    }
}
