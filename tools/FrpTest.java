import mcs.core.FrpTunnel;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;

public class FrpTest {
    public static void main(String[] args) throws Exception {
        Path dir = Paths.get(args[0]);
        Path frps = dir.resolve("frps.exe");
        Path frpc = dir.resolve("frpc.exe");
        Path frpsCfg = dir.resolve("frps.toml");
        Files.writeString(frpsCfg, "bindPort = 7000\nauth.method = \"token\"\nauth.token = \"testtoken\"\n");
        Process fs = new ProcessBuilder(frps.toString(), "-c", frpsCfg.toString()).redirectErrorStream(true).start();
        new Thread(() -> { try (BufferedReader r = new BufferedReader(new InputStreamReader(fs.getInputStream()))) { String l; while ((l = r.readLine()) != null) System.out.println("[frps] " + l); } catch (Exception ignored) {} }).start();
        ServerSocket echo = new ServerSocket(25590, 5, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (true) {
                try (Socket s = echo.accept()) {
                    byte[] b = new byte[64];
                    int n = s.getInputStream().read(b);
                    s.getOutputStream().write(("ECHO:" + new String(b, 0, Math.max(n, 0)).trim() + "\n").getBytes());
                    s.getOutputStream().flush();
                } catch (Exception e) { break; }
            }
        });
        t.setDaemon(true);
        t.start();
        Thread.sleep(1500);
        FrpTunnel frp = new FrpTunnel();
        CountDownLatch ready = new CountDownLatch(1);
        frp.start(frpc, "127.0.0.1", 7000, "testtoken", "test-inst", 25590, 25591,
                line -> { System.out.println("[frpc] " + line); if (line.contains("start proxy success")) ready.countDown(); },
                () -> System.out.println("[frpc exited]"));
        boolean ok = ready.await(25, TimeUnit.SECONDS);
        System.out.println("proxy ready=" + ok);
        String reply = null;
        if (ok) {
            try (Socket s = new Socket("127.0.0.1", 25591)) {
                s.setSoTimeout(6000);
                s.getOutputStream().write("hello-flint\n".getBytes());
                s.getOutputStream().flush();
                reply = new BufferedReader(new InputStreamReader(s.getInputStream())).readLine();
                System.out.println("tunnel reply=" + reply);
            }
        }
        frp.stop();
        fs.destroy();
        boolean pass = ok && "ECHO:hello-flint".equals(reply);
        System.out.println(pass ? "FRP TEST PASS" : "FRP TEST FAIL");
        System.exit(pass ? 0 : 1);
    }
}
