@echo off
setlocal

set "COUNT=%~1"
if "%COUNT%"=="" set "COUNT=2"

set "START_PORT=%~2"
if "%START_PORT%"=="" set "START_PORT=12345"

set "MAVEN_COMMAND=%~3"
if "%MAVEN_COMMAND%"=="" set "MAVEN_COMMAND=mvn"

powershell -ExecutionPolicy Bypass -File "%~dp0run-instances.ps1" -Count %COUNT% -StartPort %START_PORT% -MavenCommand "%MAVEN_COMMAND%"
exit /b %ERRORLEVEL%