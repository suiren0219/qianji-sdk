@echo off
setlocal

set "GRADLE=%GRADLE_BIN%"
if not defined GRADLE set "GRADLE=D:\android-sdk\gradle-dist\gradle-9.7.1\bin\gradle.bat"

if not exist "%GRADLE%" (
    echo Gradle executable not found: "%GRADLE%"
    exit /b 2
)
if not exist "%~dp0app\src\main\java\com\qianji\sdk\smoke\SmokeChecks.java" (
    echo Waiting for the consumer SmokeChecks.java fixture.
    exit /b 3
)

call "%GRADLE%" --offline --no-daemon --console=plain -p "%~dp0." :app:assembleDebug
exit /b %errorlevel%
