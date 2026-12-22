@echo off
chcp 65001 >nul
cd /d %~dp0
echo ===== O que o programinha enxerga =====
py audio_pc.py --listar
echo.
echo ===== Dispositivos de som que o Windows conhece =====
powershell -NoProfile -Command "Get-PnpDevice -Class AudioEndpoint | Format-Table -AutoSize Status,FriendlyName"
powershell -NoProfile -Command "Get-CimInstance Win32_SoundDevice | Format-Table -AutoSize Name,Status"
echo.
echo Tira uma foto/print desta janela e manda pro Eco.
pause
