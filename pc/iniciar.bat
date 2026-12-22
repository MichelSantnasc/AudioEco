@echo off
chcp 65001 >nul
cd /d %~dp0
where py >nul 2>nul
if errorlevel 1 (
  echo Python nao encontrado. Instale pelo site python.org marcando "Add python.exe to PATH".
  pause
  exit /b 1
)
py -m pip install -r requirements.txt
py audio_pc.py
pause
