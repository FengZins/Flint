package mcs.core;

public enum CoreType {
    VANILLA("Vanilla", "官方原版，不带任何改动"),
    PAPER("Paper", "性能好、支持插件，最常用的服务端"),
    PURPUR("Purpur", "基于 Paper，可调项更多"),
    FOLIA("Folia", "Paper 的分支，按区域多线程并行"),
    LEAVES("Leaves", "Paper 分支，偏向生电与性能优化"),
    SPIGOT("Spigot", "Bukkit 的高性能分支，插件生态广"),
    BUKKIT("Bukkit", "经典 Bukkit 服务端，老插件兼容好"),
    FABRIC("Fabric", "轻量模组加载器"),
    FORGE("Forge", "老牌模组加载器，模组生态最全");

    public final String label;
    public final String blurb;

    CoreType(String label, String blurb) {
        this.label = label;
        this.blurb = blurb;
    }

    public boolean supportsPlugins() {
        return this == PAPER || this == PURPUR || this == FOLIA || this == LEAVES || this == SPIGOT || this == BUKKIT;
    }

    public boolean supportsMods() {
        return this == FABRIC || this == FORGE;
    }

    public static CoreType parse(String name) {
        try {
            return valueOf(name);
        } catch (Exception e) {
            return VANILLA;
        }
    }

    /** 与 parse 不同：未知名称返回 null，便于把「未知核心」当作错误而不是悄悄当成 Vanilla。 */
    public static CoreType fromName(String name) {
        if (name == null) {
            return null;
        }
        try {
            return valueOf(name.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) {
            return null;
        }
    }
}
