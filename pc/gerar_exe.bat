@echo off
rem Gera dist\AudioEco.exe: um arquivo so, sem janela, sem depender de Python.
cd /d "%~dp0"
py -m pip install -r requirements.txt pyinstaller
py -m PyInstaller --onefile --noconsole --name AudioEco audio_pc.py
echo.
echo Pronto: dist\AudioEco.exe
echo Rode ele com --bandeja para morar na bandeja, ou sem nada para ver o terminal.
pause
