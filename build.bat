@echo off
rem Builds dist\RavenInjection.exe
cd /d "%~dp0"
call "%~dp0gradlew.bat" dist %*
if errorlevel 1 exit /b 1
echo.
echo Done: %~dp0dist\RavenInjection.exe
