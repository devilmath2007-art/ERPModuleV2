@echo off
setlocal
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\Project.ps1" -Action Build %*
exit /b %errorlevel%
