@echo off
rem Faz o Audio Eco abrir sozinho quando o Windows liga (na bandeja).
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$startup = [Environment]::GetFolderPath('Startup');" ^
  "$atalho = Join-Path $startup 'Audio Eco.lnk';" ^
  "$ws = New-Object -ComObject WScript.Shell;" ^
  "$link = $ws.CreateShortcut($atalho);" ^
  "$link.TargetPath = '%CD%\iniciar_bandeja.bat';" ^
  "$link.WorkingDirectory = '%CD%';" ^
  "$link.WindowStyle = 7;" ^
  "$link.Save();" ^
  "Write-Host 'Audio Eco vai abrir sozinho com o Windows (bandeja).'"
pause
