package mcs.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Properties;

public class InstanceStore {
    private final Path file;
    private final LinkedHashMap<String, Instance> items = new LinkedHashMap<>();

    public InstanceStore(Path file) {
        this.file = file;
        load();
    }

    public synchronized List<Instance> all() {
        List<Instance> list = new ArrayList<>(items.values());
        list.sort(Comparator.comparingLong(i -> i.createdAt));
        return list;
    }

    public synchronized Instance get(String id) {
        return items.get(id);
    }

    public synchronized void add(Instance inst) {
        items.put(inst.id, inst);
        save();
    }

    public synchronized void remove(String id) {
        items.remove(id);
        save();
    }

    public synchronized void save() {
        Properties p = new Properties();
        p.setProperty("ids", String.join(",", items.keySet()));
        for (Instance i : items.values()) {
            String pre = "inst." + i.id + ".";
            p.setProperty(pre + "name", i.name);
            p.setProperty(pre + "dir", i.dir);
            p.setProperty(pre + "core", i.core);
            p.setProperty(pre + "mc", i.mcVersion);
            p.setProperty(pre + "java", i.javaPath == null ? "" : i.javaPath);
            p.setProperty(pre + "jvmArgs", i.jvmArgs == null ? "" : i.jvmArgs);
            p.setProperty(pre + "minMemMb", String.valueOf(i.minMemMb));
            p.setProperty(pre + "maxMemMb", String.valueOf(i.maxMemMb));
            p.setProperty(pre + "createdAt", String.valueOf(i.createdAt));
            p.setProperty(pre + "autoRestart", String.valueOf(i.autoRestart));
            p.setProperty(pre + "frpServer", i.frpServer == null ? "" : i.frpServer);
            p.setProperty(pre + "frpServerPort", String.valueOf(i.frpServerPort));
            p.setProperty(pre + "frpToken", i.frpToken == null ? "" : i.frpToken);
            p.setProperty(pre + "frpRemotePort", String.valueOf(i.frpRemotePort));
            p.setProperty(pre + "dailyRestartEnabled", String.valueOf(i.dailyRestartEnabled));
            p.setProperty(pre + "dailyRestartTime", i.dailyRestartTime == null ? "04:00" : i.dailyRestartTime);
            p.setProperty(pre + "backupIntervalHours", String.valueOf(i.backupIntervalHours));
            p.setProperty(pre + "backupKeep", String.valueOf(i.backupKeep));
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "MCS instances");
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法保存实例列表：" + e.getMessage(), e);
        }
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
        for (String id : p.getProperty("ids", "").split(",")) {
            id = id.trim();
            if (id.isEmpty()) {
                continue;
            }
            String pre = "inst." + id + ".";
            if (p.getProperty(pre + "name") == null) {
                continue;
            }
            Instance i = new Instance();
            i.id = id;
            i.name = p.getProperty(pre + "name", "");
            i.dir = p.getProperty(pre + "dir", "");
            i.core = p.getProperty(pre + "core", CoreType.VANILLA.name());
            i.mcVersion = p.getProperty(pre + "mc", "");
            i.javaPath = p.getProperty(pre + "java", "");
            i.jvmArgs = p.getProperty(pre + "jvmArgs", "");
            i.minMemMb = parseInt(p.getProperty(pre + "minMemMb"), 512);
            i.maxMemMb = parseInt(p.getProperty(pre + "maxMemMb"), 2048);
            i.createdAt = parseLong(p.getProperty(pre + "createdAt"), 0);
            i.autoRestart = Boolean.parseBoolean(p.getProperty(pre + "autoRestart", "false"));
            i.frpServer = p.getProperty(pre + "frpServer", "");
            i.frpServerPort = parseInt(p.getProperty(pre + "frpServerPort"), 7000);
            i.frpToken = p.getProperty(pre + "frpToken", "");
            i.frpRemotePort = parseInt(p.getProperty(pre + "frpRemotePort"), 0);
            i.dailyRestartEnabled = Boolean.parseBoolean(p.getProperty(pre + "dailyRestartEnabled", "false"));
            i.dailyRestartTime = p.getProperty(pre + "dailyRestartTime", "04:00");
            i.backupIntervalHours = parseInt(p.getProperty(pre + "backupIntervalHours"), 0);
            i.backupKeep = parseInt(p.getProperty(pre + "backupKeep"), 5);
            items.put(id, i);
        }
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    private static long parseLong(String s, long def) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return def;
        }
    }
}
