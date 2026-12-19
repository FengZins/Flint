package mcs.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ServerProperties {
    private ServerProperties() {
    }

    public static LinkedHashMap<String, String> load(Path file) {
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        if (!Files.isRegularFile(file)) {
            return map;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) {
                    continue;
                }
                int idx = separatorIndex(t);
                if (idx <= 0) {
                    continue;
                }
                map.put(t.substring(0, idx).trim(), t.substring(idx + 1).trim());
            }
        } catch (IOException ignored) {
        }
        return map;
    }

    /**
     * 原地修改 server.properties：已有键只替换值（保留顺序与注释），缺失键追加到末尾。
     * changes 总是写入；defaultsWhenMissing 仅在文件里还没有该键时写入。
     */
    public static void apply(Path file, Map<String, String> changes, Map<String, String> defaultsWhenMissing) throws IOException {
        List<String> lines = Files.isRegularFile(file)
                ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8))
                : new ArrayList<>();
        Set<String> toApply = new LinkedHashSet<>();
        if (changes != null) {
            for (String k : changes.keySet()) {
                if (!k.isEmpty()) {
                    toApply.add(k);
                }
            }
        }
        if (defaultsWhenMissing != null) {
            for (String k : defaultsWhenMissing.keySet()) {
                if (!toApply.contains(k) && !containsKey(lines, k)) {
                    toApply.add(k);
                }
            }
        }
        Set<String> applied = new HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i).trim();
            if (t.isEmpty() || t.startsWith("#")) {
                continue;
            }
            int idx = separatorIndex(t);
            if (idx <= 0) {
                continue;
            }
            String key = t.substring(0, idx).trim();
            if (toApply.contains(key) && !applied.contains(key)) {
                lines.set(i, key + "=" + valueFor(key, changes, defaultsWhenMissing));
                applied.add(key);
            }
        }
        for (String k : toApply) {
            if (!applied.contains(k)) {
                lines.add(k + "=" + valueFor(k, changes, defaultsWhenMissing));
            }
        }
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    private static String valueFor(String key, Map<String, String> changes, Map<String, String> defaultsWhenMissing) {
        if (changes != null && changes.containsKey(key)) {
            return changes.get(key);
        }
        return defaultsWhenMissing == null ? "" : defaultsWhenMissing.getOrDefault(key, "");
    }

    private static boolean containsKey(List<String> lines, String key) {
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) {
                continue;
            }
            int idx = separatorIndex(t);
            if (idx > 0 && t.substring(0, idx).trim().equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static int separatorIndex(String line) {
        int eq = line.indexOf('=');
        int colon = line.indexOf(':');
        if (eq < 0) return colon;
        if (colon < 0) return eq;
        return Math.min(eq, colon);
    }
}
