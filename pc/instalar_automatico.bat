@echo off
rem Faz o Audio Eco abrir sozinho quando o Windows liga (na bandeja).
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$startup = [Environment]::GetFolderPath('Startup');" ^
  "$atalho = Join-Path $startup 'Audio Eco.lnk';" ^
  "$ws = New-Object -ComObject WScript.Shell;" ^
  "$link = $ws.CreateShortcut($atalho);" ^
  "if (Test-Path '%CD%\dist\AudioEco.exe') { $link.TargetPath = '%CD%\dist\AudioEco.exe'; $link.Arguments = '--bandeja' }" ^
  "else { $link.TargetPath = (Get-Command pythonw.exe).Source; $link.Arguments = '"%CD%\audio_pc.py" --bandeja' }" ^
  "$link.WorkingDirectory = '%CD%';" ^
  "$link.Save();" ^
  "Write-Host 'Audio Eco vai abrir sozinho com o Windows (bandeja).'"
pause
