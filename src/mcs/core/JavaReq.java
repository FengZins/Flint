package mcs.core;

public final class JavaReq {
    private JavaReq() {
    }

    public static int required(String mcVersion) {
        if (mcVersion == null || mcVersion.isBlank()) {
            return 21;
        }
        try {
            String[] parts = mcVersion.trim().split("[.\\-_ ]");
            int first = Integer.parseInt(parts[0]);
            if (first == 1) {
                int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
                int patch = parts.length > 2 ? parseIntSafe(parts[2]) : 0;
                if (minor >= 21) return 21;
                if (minor == 20) return patch >= 5 ? 21 : 17;
                if (minor >= 18) return 17;
                if (minor == 17) return 16;
                return 8;
            }
            if (first >= 26) return 25;
            return first >= 20 ? 21 : 17;
        } catch (Exception e) {
            return 21;
        }
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }
}
