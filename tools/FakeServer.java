import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 测试用的假服务端：打印接近 Minecraft 的启动日志，等待 stdin 指令，不监听任何端口。
 */
public class FakeServer {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    static void log(String thread, String level, String msg) {
        System.out.println("[" + LocalTime.now().format(FMT) + "] [" + thread + "/" + level + "]: " + msg);
    }

    public static void main(String[] args) throws Exception {
        log("main", "INFO", "Starting minecraft server version 26.4.1");
        log("main", "INFO", "Loading properties");
        log("main", "WARN", "Test warning line for console colors");
        Thread.sleep(1200);
        log("main", "INFO", "Preparing level \"world\"");
        Thread.sleep(1200);
        log("Server thread", "INFO", "Done (2.412s)! For help, type \"help\"");
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in));
        String line;
        while ((line = r.readLine()) != null) {
            String c = line.trim();
            if (c.equals("stop")) {
                log("Server thread", "INFO", "Stopping the server");
                Thread.sleep(400);
                log("Server thread", "INFO", "Saving worlds");
                break;
            } else if (c.equals("list")) {
                log("Server thread", "INFO", "There are 0 of a max of 20 players online:");
                System.out.println("> 中文行测试：玩家列表为空");
            } else if (c.equals("crash")) {
                log("Server thread", "ERROR", "Something went wrong: java.lang.RuntimeException: boom");
                System.out.println("\tat net.minecraft.server.MinecraftServer.tick(MinecraftServer.java:1)");
                System.out.println("Caused by: java.lang.IllegalStateException: fake");
                break;
            } else if (!c.isEmpty()) {
                log("Server thread", "INFO", "Unknown command: " + c);
            }
        }
        log("Server thread", "INFO", "ThreadedAnvilChunkStorage: All dimensions are saved");
        Thread.sleep(300);
    }
}
