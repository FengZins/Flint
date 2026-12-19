#!/usr/bin/env bash
set -e
# FlintFrp 服务端一键安装脚本（Linux x86_64，需要 root）
# 可选环境变量：FRP_VERSION（默认 0.72.1）、FRP_MIRROR（下载慢时可换镜像前缀）
FRP_VERSION="${FRP_VERSION:-0.72.1}"
MIRROR="${FRP_MIRROR:-https://github.com/fatedier/frp/releases/download}"
DIR=/opt/flintfrp
BIND_PORT=7000
if [ "$(id -u)" != "0" ]; then echo "请用 root 运行：sudo bash install-linux.sh"; exit 1; fi
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$DIR"
cp "$HERE/frps.toml" "$DIR/frps.toml"
if [ ! -x "$DIR/frps" ]; then
  ARCH=amd64
  TAR="frp_${FRP_VERSION}_linux_${ARCH}.tar.gz"
  echo "下载 frp ${FRP_VERSION}…"
  curl -fL --retry 3 -o "/tmp/$TAR" "$MIRROR/v${FRP_VERSION}/$TAR"
  tar -xzf "/tmp/$TAR" -C /tmp
  cp "/tmp/frp_${FRP_VERSION}_linux_${ARCH}/frps" "$DIR/frps"
  chmod +x "$DIR/frps"
fi
cat > /etc/systemd/system/flintfrp.service <<EOF
[Unit]
Description=FlintFrp Server
After=network-online.target
[Service]
ExecStart=$DIR/frps -c $DIR/frps.toml
Restart=always
RestartSec=3
[Install]
WantedBy=multi-user.target
EOF
systemctl daemon-reload
systemctl enable flintfrp
systemctl restart flintfrp
if command -v ufw >/dev/null 2>&1; then ufw allow ${BIND_PORT}/tcp || true; ufw allow $((BIND_PORT+500))/tcp || true; fi
echo "FlintFrp 已启动：连接端口 ${BIND_PORT}，管理面板端口 $((BIND_PORT+500))"
echo "请确认云服务器安全组已放行 ${BIND_PORT}/tcp 与 $((BIND_PORT+500))/tcp"
