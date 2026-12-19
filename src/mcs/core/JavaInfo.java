package mcs.core;

import java.nio.file.Files;
import java.nio.file.Path;

public record JavaInfo(Path path, int major, String version, String vendor) {
    public String label() {
        StringBuilder sb = new StringBuilder("Java ").append(major);
        if (version != null && !version.isBlank()) {
            sb.append(" · ");
            if (vendor != null && !vendor.isBlank() && !vendor.equals("OpenJDK")) {
                sb.append(vendor).append(' ');
            }
            sb.append(version);
        }
        return sb.toString();
    }

    public Path launchExe() {
        Path javaw = path.resolveSibling("javaw.exe");
        return Files.isRegularFile(javaw) ? javaw : path;
    }
}
