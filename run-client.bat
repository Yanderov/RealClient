@echo off
cd /d "%~dp0"
taskkill /F /IM java.exe >nul 2>&1
taskkill /F /IM javaw.exe >nul 2>&1
call gradlew.bat runClient
pause
