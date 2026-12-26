package mcs.core;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

public class ServerProcess {
    public enum State { STOPPED, STARTING, RUNNING, STOPPING }

    public enum Kind { OUT, SYSTEM }

    public record LogLine(String text, Kind kind, long time) {
    }

    public interface Listener {
        void onLine(LogLine line);

        void onState(State state, int exitCode);
    }

    private static final int MAX_BUFFER = 3000;

    private final List<LogLine> buffer = new ArrayList<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile State state = State.STOPPED;
    private volatile Process process;
    private volatile BufferedWriter stdin;
    private volatile long startedAt;
    private volatile String lastCmd = "";

    public State state() {
        return state;
    }

    public long startedAt() {
        return startedAt;
    }

    public boolean isActive() {
        State s = state;
        return s == State.STARTING || s == State.RUNNING;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public List<LogLine> snapshot() {
        synchronized (buffer) {
            return new ArrayList<>(buffer);
        }
    }

    private void append(String text, Kind kind) {
        LogLine line = new LogLine(text, kind, System.currentTimeMillis());
        synchronized (buffer) {
            if (buffer.size() >= MAX_BUFFER) {
                buffer.remove(0);
            }
            buffer.add(line);
        }
        for (Listener l : listeners) {
            l.onLine(line);
        }
    }

    public void system(String text) {
        append(text, Kind.SYSTEM);
    }

    private void notifyState(State s, int exitCode) {
        for (Listener l : listeners) {
            l.onState(s, exitCode);
        }
    }

    public synchronized void start(Path javaExe, Path dir, int minMemMb, int maxMemMb, String extraArgs) throws IOException {
        if (state != State.STOPPED) {
            throw new IllegalStateException("服务器已在运行");
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(javaExe.toString());
        cmd.add("-Xms" + Math.max(64, minMemMb) + "M");
        cmd.add("-Xmx" + maxMemMb + "M");
        cmd.addAll(splitArgs(extraArgs));
        cmd.add("-Dfile.encoding=UTF-8");
        cmd.add("-Dstdout.encoding=UTF-8");
        cmd.add("-Dstderr.encoding=UTF-8");
        Path forgeArgs = CoreInstaller.forgeArgsFile(dir);
        if (forgeArgs != null) {
            // Forge 1.17+ 没有可执行的服务端 jar，靠 win_args.txt 里的参数文件启动
            cmd.add("@" + forgeArgs.toAbsolutePath().normalize());
            cmd.add("nogui");
        } else {
            Path forgeJar = CoreInstaller.forgeLauncherJar(dir);
            cmd.add("-jar");
            cmd.add(forgeJar != null ? forgeJar.getFileName().toString() : launchJar(dir));
            cmd.add("nogui");
        }
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(dir.toFile());
        pb.redirectErrorStream(true);
        lastCmd = String.join(" ", cmd);
        Process p = pb.start();
        process = p;
        stdin = new BufferedWriter(new OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8));
        startedAt = 0;
        state = State.STARTING;
        notifyState(State.STARTING, 0);
        Thread reader = new Thread(() -> readLoop(p), "mcs-stdout");
        reader.setDaemon(true);
        reader.start();
        Thread waiter = new Thread(() -> waitLoop(p), "mcs-wait");
        waiter.setDaemon(true);
        waiter.start();
    }

    private void readLoop(Process p) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (state == State.STARTING && line.contains("Done (") && line.contains("For help")) {
                    startedAt = System.currentTimeMillis();
                    state = State.RUNNING;
                    notifyState(State.RUNNING, 0);
                }
                append(line, Kind.OUT);
            }
        } catch (IOException ignored) {
        }
    }

    private void waitLoop(Process p) {
        int code = -1;
        try {
            code = p.waitFor();
        } catch (InterruptedException ignored) {
        }
        BufferedWriter w = stdin;
        stdin = null;
        process = null;
        if (w != null) {
            try {
                w.close();
            } catch (IOException ignored) {
            }
        }
        State prev = state;
        state = State.STOPPED;
        if (prev != State.STOPPED) {
            if (prev == State.STOPPING) {
                append("服务器已停止", Kind.SYSTEM);
            } else {
                append("服务器进程已退出（退出码 " + code + "）", Kind.SYSTEM);
                if (code == 5) {
                    append("提示：当前软件进程受限（无法派生服务器进程）。请关闭软件后，双击 Flint-Web.bat 或桌面快捷方式重新打开，再点击启动。", Kind.SYSTEM);
                }
                String hint = diagnose();
                if (hint != null) {
                    append("崩溃诊断：" + hint, Kind.SYSTEM);
                }
                if (code != 0) {
                    writeErrorLog(code);
                }
            }
        }
        notifyState(State.STOPPED, code);
    }

    /** 非正常退出时把完整命令、退出码与日志尾部写到数据目录，便于排查启动失败。 */
    private void writeErrorLog(int code) {
        try {
            java.nio.file.Path f = mcs.App.dataDir().resolve("launch-error.log");
            if (f.getParent() != null) {
                java.nio.file.Files.createDirectories(f.getParent());
            }
            StringBuilder sb = new StringBuilder();
            sb.append("time=").append(java.time.LocalDateTime.now()).append('\n');
            sb.append("cmd=").append(lastCmd).append('\n');
            sb.append("exit=").append(code).append('\n');
            synchronized (buffer) {
                int from = Math.max(0, buffer.size() - 120);
                for (int i = from; i < buffer.size(); i++) {
                    sb.append(buffer.get(i).text()).append('\n');
                }
            }
            java.nio.file.Files.writeString(f, sb.toString(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    /**
     * 根据最近日志给出常见崩溃原因提示。
     */
    private String diagnose() {
        List<LogLine> snap;
        synchronized (buffer) {
            snap = new ArrayList<>(buffer);
        }
        int from = Math.max(0, snap.size() - 120);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < snap.size(); i++) {
            sb.append(snap.get(i).text()).append('\n');
        }
        String log = sb.toString();
        if (log.contains("OutOfMemoryError") || log.contains("Java heap space") || log.contains("GC overhead limit exceeded")) {
            return "疑似内存不足，可在「配置」里调大最大内存（建议 2–4 GB）。";
        }
        if (log.contains("UnsupportedClassVersionError") || log.contains("compiled by a more recent version of the Java Runtime")) {
            return "Java 版本过低，请在「配置 → 启动设置」中换成更高版本的 Java。";
        }
        if (log.contains("Address already in use") || log.contains("FAILED TO BIND TO PORT") || log.contains("Perhaps a server is already running")) {
            return "端口被占用，可能是另一个实例或程序占用了同一端口。";
        }
        if (log.contains("Missing or unsupported mandatory dependencies") || log.contains("Incompatible mod") || log.contains("ModResolutionException")) {
            return "存在不兼容的模组或插件，请检查 mods / plugins 目录。";
        }
        if (log.contains("UnsupportedClassVersionError") || log.contains("ClassNotFoundException: net.minecraft")) {
            return "核心文件可能不完整或版本不匹配，可以尝试在「配置」里检查更新。";
        }
        if (log.contains("java.nio.file.NoSuchFileException") || log.contains("FileNotFoundException")) {
            return "缺少必要文件，请检查实例目录是否完整（例如 eula.txt、server.jar）。";
        }
        return null;
    }

    public boolean sendCommand(String cmd) {
        BufferedWriter w = stdin;
        if (w == null || !isActive()) {
            return false;
        }
        try {
            w.write(cmd);
            w.write('\n');
            w.flush();
            append("> " + cmd, Kind.SYSTEM);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public synchronized void stop() {
        if (state != State.RUNNING && state != State.STARTING) {
            return;
        }
        state = State.STOPPING;
        notifyState(State.STOPPING, 0);
        BufferedWriter w = stdin;
        if (w != null) {
            try {
                w.write("stop\n");
                w.flush();
            } catch (IOException ignored) {
            }
        }
        Process p = process;
        if (p != null) {
            Thread watchdog = new Thread(() -> {
                try {
                    if (!p.waitFor(30, TimeUnit.SECONDS)) {
                        append("等待服务器退出超时，已强制结束进程", Kind.SYSTEM);
                        p.destroy();
                        if (!p.waitFor(5, TimeUnit.SECONDS)) {
                            p.destroyForcibly();
                        }
                    }
                } catch (InterruptedException ignored) {
                }
            }, "mcs-watchdog");
            watchdog.setDaemon(true);
            watchdog.start();
        }
    }

    private static String launchJar(Path dir) {
        return java.nio.file.Files.isRegularFile(dir.resolve("fabric-server-launch.jar"))
                ? "fabric-server-launch.jar"
                : "server.jar";
    }

    static List<String> splitArgs(String s) {
        List<String> out = new ArrayList<>();
        if (s == null || s.isBlank()) {
            return out;
        }
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        char quoteChar = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quoted) {
                if (c == quoteChar) {
                    quoted = false;
                } else {
                    cur.append(c);
                }
            } else if (c == '"' || c == '\'') {
                quoted = true;
                quoteChar = c;
            } else if (Character.isWhitespace(c)) {
                if (cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out;
    }
}
