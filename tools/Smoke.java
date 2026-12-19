import mcs.core.CoreInstaller;
import mcs.core.CoreType;
import mcs.core.Progress;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class Smoke {
    public static void main(String[] args) throws Exception {
        String cmd = args[0];
        if (cmd.equals("versions")) {
            for (CoreType t : CoreType.values()) {
                long start = System.currentTimeMillis();
                try {
                    List<String> v = CoreInstaller.fetchVersions(t);
                    System.out.println(t + ": " + v.size() + " versions, newest=" + (v.isEmpty() ? "-" : v.get(0)) + " (" + (System.currentTimeMillis() - start) + "ms)");
                } catch (Exception e) {
                    System.out.println(t + ": FAILED " + e);
                }
            }
        } else if (cmd.equals("install")) {
            CoreType t = CoreType.valueOf(args[1]);
            String ver = args[2];
            Path dir = Paths.get(args[3]);
            Path javaExe = Paths.get(System.getProperty("java.home"), "bin", "java.exe");
            long start = System.currentTimeMillis();
            CoreInstaller.install(t, ver, dir, javaExe, (s, d, total) -> { if (s != null) System.out.println("  [" + s + "]"); });
            System.out.println("OK " + t + " " + ver + " " + Files.size(dir.resolve("server.jar")) + " bytes in " + (System.currentTimeMillis() - start) + "ms");
        }
    }
}
