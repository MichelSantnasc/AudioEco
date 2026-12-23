@echo off
rem Audio Eco na bandeja, sem janela e sem .exe (Controle Inteligente nao barra).
cd /d "%~dp0"
start "" pythonw audio_pc.py --bandeja
