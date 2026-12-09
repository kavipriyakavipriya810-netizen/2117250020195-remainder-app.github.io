@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "JAVA_CMD="
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
)
if not defined JAVA_CMD (
    where java >nul 2>nul && set "JAVA_CMD=java"
)
if not defined JAVA_CMD (
    for /d %%D in ("%LOCALAPPDATA%\Programs\TemurinJDK17\*") do (
        if exist "%%~fD\bin\java.exe" set "JAVA_CMD=%%~fD\bin\java.exe"
    )
)
if not defined JAVA_CMD (
    echo [ERROR] Java 17+ was not found. Install JDK 17 or set JAVA_HOME.
    pause
    exit /b 1
)

if not exist "target\classes" (
    echo Compiling project...
    set "MVN_CMD=mvn"
    where mvn >nul 2>nul
    if errorlevel 1 (
        for /d %%M in ("%LOCALAPPDATA%\Programs\ApacheMaven\*") do (
            if exist "%%~fM\bin\mvn.cmd" set "MVN_CMD=%%~fM\bin\mvn.cmd"
        )
    )
    call "%MVN_CMD%" -q compile
)

set "CP=target\classes;%USERPROFILE%\.m2\repository\com\fazecast\jSerialComm\2.11.0\jSerialComm-2.11.0.jar;%USERPROFILE%\.m2\repository\com\formdev\flatlaf\3.4.1\flatlaf-3.4.1.jar"
start "" "%JAVA_CMD%" -cp "%CP%" com.college.reminder.demo.SimpleReminderApp
