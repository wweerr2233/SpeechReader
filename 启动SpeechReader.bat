@echo off
setlocal
cd /d "%~dp0"

if not exist "SpeechReader.jar" (
    echo SpeechReader.jar was not found. Keep it in the same folder as this script.
    pause
    exit /b 1
)

where javaw >nul 2>nul
if errorlevel 1 (
    echo Java was not found. Install Java 11 or later and add it to PATH.
    pause
    exit /b 1
)

start "" javaw -jar "%~dp0SpeechReader.jar"
endlocal