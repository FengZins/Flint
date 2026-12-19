package mcs;

import mcs.core.InstanceStore;

import java.nio.file.Path;
import java.nio.file.Paths;

public final class App {
    public static final String NAME = "Flint 弗林特";
    public static final String VERSION = "0.10.0";
    public static final String AUTHOR = "锋梓君";
    public static final String AFDIAN_URL = "https://ifdian.net/a/fengzimiao";
    public static final String GITHUB_URL = "https://github.com/FengZins/Flint";

    private static Path dataDir;
    private static InstanceStore store;

    private App() {
    }

    public static synchronized Path dataDir() {
        if (dataDir == null) {
            String override = System.getProperty("mcs.home");
            if (override != null && !override.isBlank()) {
                dataDir = Paths.get(override);
            } else {
                String appdata = System.getenv("APPDATA");
                dataDir = (appdata != null && !appdata.isBlank())
                        ? Paths.get(appdata, "Flint")
                        : Paths.get(System.getProperty("user.home"), ".flint");
            }
        }
        return dataDir;
    }

    public static Path serversDir() {
        return dataDir().resolve("servers");
    }

    public static Path javaDir() {
        return dataDir().resolve("java");
    }

    public static mcs.core.AppSettings settings() {
        return mcs.core.AppSettings.get();
    }

    public static synchronized InstanceStore store() {
        if (store == null) {
            store = new InstanceStore(dataDir().resolve("instances.properties"));
        }
        return store;
    }
}
