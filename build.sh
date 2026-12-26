#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
rm -rf build/classes build/stage dist
mkdir -p build/classes build/stage dist/lib
javac -encoding UTF-8 -cp "lib/*" -d build/classes $(find src -name "*.java")
mkdir -p build/classes/mcs/resources
cp -r src/mcs/resources/. build/classes/mcs/resources/
cp -r build/classes/. build/stage/
cp lib/flatlaf-3.8.jar lib/gson-2.15.0.jar dist/lib/
printf 'Manifest-Version: 1.0\nMain-Class: mcs.Main\nClass-Path: lib/flatlaf-3.8.jar lib/gson-2.15.0.jar\n\n' > build/MANIFEST.MF
jar cfm dist/flint.jar build/MANIFEST.MF -C build/stage .
printf '@echo off\r\ncd /d "%%~dp0"\r\nstart "" javaw -jar flint.jar\r\n' > dist/run.bat
cp -r ui-web dist/ui-web
printf '@echo off\r\ncd /d "%%~dp0.."\r\nstart "" "%%~dp0..\\ui-electron\\node_modules\\electron\\dist\\electron.exe" "%%~dp0..\\ui-electron"\r\n' > dist/Flint-Web.bat
# 旧版 PowerShell + Edge 启动方式（保留作兼容/对照）
cat > dist/run-web.bat <<'BAT'
@echo off
cd /d "%~dp0"
start "" javaw -cp "lib/*;flint.jar" mcs.bridge.BridgeServer 17321
powershell -NoProfile -Command "for($i=0;$i -lt 50;$i++){ try { $r=Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:17321/api/state' -TimeoutSec 1; if($r.StatusCode -eq 200){ exit 0 } } catch {}; Start-Sleep -Milliseconds 120 }; exit 1"
start "" "%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe" --app=http://127.0.0.1:17321/ --window-size=1180,780 --user-data-dir="%LOCALAPPDATA%\Flint\webui-profile" --no-first-run --disable-pinch --overscroll-history-navigation=0 --disable-features=Translate,msEdgeTranslate,OverscrollHistoryNavigation --hide-crash-restore-bubble
BAT
echo "built dist/flint.jar"
