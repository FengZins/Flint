package mcs.core;

public class Instance {
    public String id = "";
    public String name = "";
    public String dir = "";
    public String core = CoreType.VANILLA.name();
    public String mcVersion = "";
    public String javaPath = "";
    public String jvmArgs = "";
    public boolean autoRestart = false;
    public String frpServer = "";
    public int frpServerPort = 7000;
    public String frpToken = "";
    public int frpRemotePort = 0;
    public boolean dailyRestartEnabled = false;
    public String dailyRestartTime = "04:00";
    public int backupIntervalHours = 0;
    public int backupKeep = 5;
    public int minMemMb = 512;
    public int maxMemMb = 2048;
    public long createdAt = 0;

    public CoreType coreType() {
        return CoreType.parse(core);
    }
}
