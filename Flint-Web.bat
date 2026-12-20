@echo off
cd /d "%~dp0"
start "" "%~dp0ui-electron\node_modules\electron\dist\electron.exe" "%~dp0ui-electron"
