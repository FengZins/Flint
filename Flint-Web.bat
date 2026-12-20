@echo off
cd /d "%~dp0dist"
powershell -NoProfile -Command "Start-Process -WindowStyle Hidden -FilePath 'java' -ArgumentList '-Dfile.encoding=UTF-8','-cp','lib/*;flint.jar','mcs.bridge.BridgeServer','17321' -WorkingDirectory '%CD%'"
powershell -NoProfile -Command "for($i=0;$i -lt 60;$i++){ try { $r=Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:17321/api/state' -TimeoutSec 1; if($r.StatusCode -eq 200){ exit 0 } } catch {}; Start-Sleep -Milliseconds 120 }; exit 1"
start "" "%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe" --app=http://127.0.0.1:17321/ --window-size=1180,780 --user-data-dir="%LOCALAPPDATA%\Flint\webui-profile" --no-first-run --disable-pinch --overscroll-history-navigation=0 --disable-features=Translate,msEdgeTranslate,OverscrollHistoryNavigation --hide-crash-restore-bubble
