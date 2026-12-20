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
echo "built dist/flint.jar"
