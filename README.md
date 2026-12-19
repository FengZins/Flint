# Flint 弗林特

一个极简的 Minecraft 开服器：白底近黑的克制界面，开服需要的步骤都在一个窗口里完成。

由 [锋梓君](https://ifdian.net/a/fengzimiao) 开发。

GitHub 仓库：https://github.com/FengZins/Flint

## 功能

- **8 种服务端核心**：Vanilla、Paper、Purpur、Folia、Leaves、Spigot、Bukkit、Fabric，支持一键下载安装
- **三步开服向导**：选核心 → 选版本与目录 → 确认 Java 与内存，安装进度实时显示
- **Java 自动管理**：自动检测本机 Java；缺失时从清华镜像 / 微软 / Adoptium 自动下载适配版本
- **控制台**：合并刷新不卡顿的实时日志、指令输入、配色高亮、崩溃原因诊断
- **玩家管理**：OP、白名单、踢出、封禁、解封等快捷指令
- **配置**：`server.properties` 常用项卡片式编辑、服务器图标导入（同步写入 `server-icon.png`）、核心检查更新
- **备份**：一键打包存档与配置，支持恢复、删除，定时备份与旧备份自动清理
- **定时任务**：每日定时重启、按小时自动备份
- **插件 / 模组**：从 Modrinth 搜索并直接安装到 `plugins` / `mods`
- **整合包导入**：支持 Modrinth `.mrpack` 整合包（Fabric / 原版）
- **内网穿透**：Flint 节点（自建 frps 服务端 + 一键部署脚本生成 + 一键连接）、UPnP 自动端口映射、通用 FRP 客户端（frpc）、免费隧道服务商入口
- **更多**：多实例管理、意外退出自动重启、全局设置、减少动效、爱发电支持

## 运行

需要 Java 17 及以上。

- 直接运行：`java -jar dist/flint.jar`
- 或双击 `dist/run.bat`（Windows）
- 或使用 `dist/Flint/Flint.exe`（jpackage 打包，自带运行时，无需本机 Java）

数据目录：`%APPDATA%\Flint`（Windows），包含实例列表、设置与自动下载的 Java / frp。

## 从源码构建

```bash
./build.sh        # 编译并生成 dist/flint.jar、dist/lib、dist/run.bat
```

依赖：JDK 17+、`lib/flatlaf-3.8.jar`、`lib/gson-2.15.0.jar`。

## 目录结构

```
src/mcs/            应用源码
  core/             核心逻辑（核心下载、Java 检测、进程管理、备份、穿透、整合包等）
  ui/               FlatLaf 界面（主题、控件、各面板）
  resources/        图标与品牌资源
server/flintfrp/    FlintFrp 自建节点示例（frps.toml、Linux / Windows 安装脚本）
tools/              开发与测试用的小工具（非运行时依赖）
build.sh            构建脚本
```

## 自建 FlintFrp 节点

在应用「穿透」页点「生成服务端部署包」，会生成带随机 Token 的 `frps.toml`、`install-linux.sh`、`install-windows.bat` 和说明文件；
上传到有公网 IP 的云服务器运行后，在「Flint 节点」里填地址、端口、Token 与远程端口，即可一键连接。
如服务器位于中国大陆，请按当地法规要求自行完成实名 / 备案等合规事项。

## 下载源与致谢

BMCLAPI、Mojang、PaperMC、Purpur、getbukkit、Fabric、Modrinth、Adoptium / 清华镜像 / 微软、FlatLaf、Gson、frp。
服务端图标取自 Minecraft 26.4.1 官方客户端资源；Minecraft 是 Mojang Studios 的商标，本项目与 Microsoft、Mojang Studios 无任何隶属关系。

## 支持作者

如果它帮到了你，欢迎在 [爱发电](https://ifdian.net/a/fengzimiao) 请作者喝杯咖啡。

## 许可

[MIT](LICENSE)
