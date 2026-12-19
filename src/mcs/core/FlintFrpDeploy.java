package mcs.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Locale;

/**
 * FlintFrp 自建节点：生成 frps 服务端配置与一键部署脚本（Linux systemd / Windows 批处理）。
 */
public final class FlintFrpDeploy {
    private static final String DEFAULT_FRP_VERSION = "0.72.1";

    private FlintFrpDeploy() {
    }

    public static String randomToken() {
        return randomToken(20);
    }

    public static String randomToken(int hexLen) {
        SecureRandom r = new SecureRandom();
        byte[] buf = new byte[(hexLen + 1) / 2];
        r.nextBytes(buf);
        StringBuilder sb = new StringBuilder();
        for (byte b : buf) {
            sb.append(String.format("%02x", b));
        }
        return sb.substring(0, hexLen);
    }

    public static Path generate(Path outDir, int bindPort, String token, String dashPassword) throws IOException {
        Files.createDirectories(outDir);
        int dashPort = bindPort + 500;

        String toml = "# FlintFrp 服务端配置（frps）\n"
                + "bindPort = " + bindPort + "\n\n"
                + "auth.method = \"token\"\n"
                + "auth.token = \"" + token.replace("\"", "\\\"") + "\"\n\n"
                + "# 管理面板：http://服务器IP:" + dashPort + "（用户名 admin）\n"
                + "webServer.addr = \"0.0.0.0\"\n"
                + "webServer.port = " + dashPort + "\n"
                + "webServer.user = \"admin\"\n"
                + "webServer.password = \"" + dashPassword.replace("\"", "\\\"") + "\"\n\n"
                + "# 允许客户端映射的远程端口范围\n"
                + "allowPorts = [\n  { start = 10240, end = 65535 }\n]\n";
        Files.writeString(outDir.resolve("frps.toml"), toml, StandardCharsets.UTF_8);

        String sh = "#!/usr/bin/env bash\n"
                + "set -e\n"
                + "# FlintFrp 服务端一键安装脚本（Linux x86_64，需要 root）\n"
                + "# 可选环境变量：FRP_VERSION（默认 " + DEFAULT_FRP_VERSION + "）、FRP_MIRROR（内网下载慢时可换镜像前缀）\n"
                + "FRP_VERSION=\"${FRP_VERSION:-" + DEFAULT_FRP_VERSION + "}\"\n"
                + "MIRROR=\"${FRP_MIRROR:-https://github.com/fatedier/frp/releases/download}\"\n"
                + "DIR=/opt/flintfrp\n"
                + "BIND_PORT=" + bindPort + "\n"
                + "if [ \"$(id -u)\" != \"0\" ]; then echo \"请用 root 运行：sudo bash install-linux.sh\"; exit 1; fi\n"
                + "HERE=\"$(cd \"$(dirname \"$0\")\" && pwd)\"\n"
                + "mkdir -p \"$DIR\"\n"
                + "cp \"$HERE/frps.toml\" \"$DIR/frps.toml\"\n"
                + "if [ ! -x \"$DIR/frps\" ]; then\n"
                + "  ARCH=amd64\n"
                + "  TAR=\"frp_${FRP_VERSION}_linux_${ARCH}.tar.gz\"\n"
                + "  echo \"下载 frp ${FRP_VERSION}…\"\n"
                + "  curl -fL --retry 3 -o \"/tmp/$TAR\" \"$MIRROR/v${FRP_VERSION}/$TAR\"\n"
                + "  tar -xzf \"/tmp/$TAR\" -C /tmp\n"
                + "  cp \"/tmp/frp_${FRP_VERSION}_linux_${ARCH}/frps\" \"$DIR/frps\"\n"
                + "  chmod +x \"$DIR/frps\"\n"
                + "fi\n"
                + "cat > /etc/systemd/system/flintfrp.service <<EOF\n"
                + "[Unit]\n"
                + "Description=FlintFrp Server\n"
                + "After=network-online.target\n"
                + "[Service]\n"
                + "ExecStart=$DIR/frps -c $DIR/frps.toml\n"
                + "Restart=always\n"
                + "RestartSec=3\n"
                + "[Install]\n"
                + "WantedBy=multi-user.target\n"
                + "EOF\n"
                + "systemctl daemon-reload\n"
                + "systemctl enable flintfrp\n"
                + "systemctl restart flintfrp\n"
                + "if command -v ufw >/dev/null 2>&1; then ufw allow ${BIND_PORT}/tcp || true; ufw allow $((BIND_PORT+500))/tcp || true; fi\n"
                + "echo \"FlintFrp 已启动：连接端口 ${BIND_PORT}，管理面板端口 $((BIND_PORT+500))\"\n"
                + "echo \"请确认云服务器安全组已放行 ${BIND_PORT}/tcp 与 $((BIND_PORT+500))/tcp\"\n";
        Path shFile = outDir.resolve("install-linux.sh");
        Files.writeString(shFile, sh, StandardCharsets.UTF_8);
        try {
            shFile.toFile().setExecutable(true);
        } catch (Exception ignored) {
        }

        String bat = "@echo off\r\n"
                + "chcp 65001 >nul\r\n"
                + "cd /d \"%~dp0\"\r\n"
                + "if not exist frps.exe (\r\n"
                + "  echo 未找到 frps.exe：请从 frp 发布包中解压 frps.exe 到本目录，或先在客户端启动一次穿透自动下载。\r\n"
                + "  pause\r\n"
                + "  exit /b 1\r\n"
                + ")\r\n"
                + "echo FlintFrp 服务端启动中（关闭本窗口即停止）…\r\n"
                + "frps.exe -c frps.toml\r\n"
                + "pause\r\n";
        Files.writeString(outDir.resolve("install-windows.bat"), bat, StandardCharsets.UTF_8);

        String readme = "FlintFrp 服务端部署说明\n"
                + "============================\n\n"
                + "1. 把整个文件夹上传到你的云服务器（有公网 IP）。\n"
                + "2. Linux：sudo bash install-linux.sh（自动下载 frps 并注册 systemd 服务，开机自启）。\n"
                + "   Windows：确保目录里有 frps.exe，双击 install-windows.bat。\n"
                + "3. 在云服务器安全组 / 防火墙放行：\n"
                + "   - 连接端口：" + bindPort + "/tcp\n"
                + "   - 管理面板端口：" + dashPort + "/tcp（http://服务器IP:" + dashPort + "，用户名 admin）\n"
                + "4. 回到 Flint 的「穿透」页，在「Flint 节点」里填：\n"
                + "   - 节点地址：服务器公网 IP 或域名\n"
                + "   - 节点端口：" + bindPort + "\n"
                + "   - 节点密码：" + token + "\n"
                + "   - 远程端口：玩家连接用的端口（10240–65535）\n"
                + "5. 点「一键连接」，外网玩家用 节点地址:远程端口 连接服务器。\n\n"
                + "合规提示：如服务器位于中国大陆，请按当地法规要求自行完成实名 / 备案等合规事项。\n";
        Files.writeString(outDir.resolve("使用说明.txt"), readme, StandardCharsets.UTF_8);
        return outDir;
    }
}
