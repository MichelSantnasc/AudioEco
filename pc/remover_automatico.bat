@echo off
rem Tira o Audio Eco da abertura automatica do Windows.
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$atalho = Join-Path ([Environment]::GetFolderPath('Startup')) 'Audio Eco.lnk';" ^
  "if (Test-Path $atalho) { Remove-Item $atalho; Write-Host 'Removido da abertura automatica.' }" ^
  "else { Write-Host 'Nao estava na abertura automatica.' }"
pause
