@echo off
chcp 65001 >nul
cd /d "%~dp0"
if not exist frps.exe (
  echo 未找到 frps.exe：请从 frp 发布包中解压 frps.exe 到本目录，或先在客户端启动一次穿透自动下载。
  pause
  exit /b 1
)
echo FlintFrp 服务端启动中（关闭本窗口即停止）…
frps.exe -c frps.toml
pause
