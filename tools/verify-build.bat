@echo off
setlocal

set "GRADLE=%GRADLE_BIN%"
if not defined GRADLE set "GRADLE=D:\android-sdk\gradle-dist\gradle-9.7.1\bin\gradle.bat"

if not exist "%GRADLE%" (
    echo Gradle executable not found: "%GRADLE%"
    exit /b 2
)

call "%GRADLE%" --offline --no-daemon --console=plain -p "%~dp0.." check jar :sdk:assembleRelease publishCorePublicationToSdkLocalRepository :sdk:publishAndroidPublicationToSdkLocalRepository
if errorlevel 1 exit /b %errorlevel%

call "%~dp0consumer-smoke\verify-consumer.bat"
exit /b %errorlevel%
