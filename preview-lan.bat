@echo off
setlocal
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\Emp3-Preview.Entry.ps1" -Action Start
if errorlevel 1 pause
