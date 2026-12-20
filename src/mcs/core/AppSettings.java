package mcs.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 全局设置，保存在数据目录的 settings.properties。
 */
public class AppSettings {
    private static AppSettings instance;

    private final Path file;

    public int defaultMaxMemMb = 2048;
    public boolean defaultAutoRestart = false;
    public boolean useBmcl = true;
    public boolean preferTunaJava = true;
    public int consoleFontSize = 13;
    public boolean reduceMotion = false;
    public boolean confirmOnExit = true;
    public String afdianUrl = mcs.App.AFDIAN_URL;
    public String flintNodeAddr = "";
    public int flintNodePort = 7000;
    public String flintNodeToken = "";
    public boolean bgEnabled = true;
    public int bgOpacity = 45;

    public static synchronized AppSettings get() {
        if (instance == null) {
            instance = new AppSettings(mcs.App.dataDir().resolve("settings.properties"));
        }
        return instance;
    }

    public AppSettings(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            return;
        }
        defaultMaxMemMb = parseInt(p.getProperty("defaultMaxMemMb"), 2048);
        defaultAutoRestart = Boolean.parseBoolean(p.getProperty("defaultAutoRestart", "false"));
        useBmcl = Boolean.parseBoolean(p.getProperty("useBmcl", "true"));
        preferTunaJava = Boolean.parseBoolean(p.getProperty("preferTunaJava", "true"));
        consoleFontSize = parseInt(p.getProperty("consoleFontSize"), 13);
        reduceMotion = Boolean.parseBoolean(p.getProperty("reduceMotion", "false"));
        confirmOnExit = Boolean.parseBoolean(p.getProperty("confirmOnExit", "true"));
        afdianUrl = p.getProperty("afdianUrl", mcs.App.AFDIAN_URL).trim();
        if (afdianUrl.isEmpty()) {
            afdianUrl = mcs.App.AFDIAN_URL;
        }
        flintNodeAddr = p.getProperty("flintNodeAddr", "").trim();
        flintNodePort = parseInt(p.getProperty("flintNodePort"), 7000);
        flintNodeToken = p.getProperty("flintNodeToken", "").trim();
        bgEnabled = Boolean.parseBoolean(p.getProperty("bgEnabled", "true"));
        bgOpacity = parseInt(p.getProperty("bgOpacity"), 45);
        if (bgOpacity < 0 || bgOpacity > 100) {
            bgOpacity = 45;
        }
        // 旧默认值 28 一次性迁移到 45（此前未提供滑块，28 必定是旧默认值）
        if (bgOpacity == 28) {
            bgOpacity = 45;
        }
        if (consoleFontSize < 11 || consoleFontSize > 18) {
            consoleFontSize = 13;
        }
        if (defaultMaxMemMb < 256 || defaultMaxMemMb > 131072) {
            defaultMaxMemMb = 2048;
        }
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("defaultMaxMemMb", String.valueOf(defaultMaxMemMb));
        p.setProperty("defaultAutoRestart", String.valueOf(defaultAutoRestart));
        p.setProperty("useBmcl", String.valueOf(useBmcl));
        p.setProperty("preferTunaJava", String.valueOf(preferTunaJava));
        p.setProperty("consoleFontSize", String.valueOf(consoleFontSize));
        p.setProperty("reduceMotion", String.valueOf(reduceMotion));
        p.setProperty("confirmOnExit", String.valueOf(confirmOnExit));
        p.setProperty("afdianUrl", afdianUrl == null ? "" : afdianUrl.trim());
        p.setProperty("flintNodeAddr", flintNodeAddr == null ? "" : flintNodeAddr.trim());
        p.setProperty("flintNodePort", String.valueOf(flintNodePort));
        p.setProperty("flintNodeToken", flintNodeToken == null ? "" : flintNodeToken.trim());
        p.setProperty("bgEnabled", String.valueOf(bgEnabled));
        p.setProperty("bgOpacity", String.valueOf(bgOpacity));
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "MCS settings");
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法保存设置：" + e.getMessage(), e);
        }
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
