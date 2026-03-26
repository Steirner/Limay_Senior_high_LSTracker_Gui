@echo off
title Attendance Tracker System Launcher

echo ---------------------------------------------------
echo      Starting Attendance Tracker System
echo ---------------------------------------------------

:: 1. Start XAMPP Control Panel (minimized)
echo [1/4] Launching XAMPP Control Panel...
if exist "C:\xampp\xampp-control.exe" (
    start "" /MIN "C:\xampp\xampp-control.exe"
) else (
    echo XAMPP Control Panel not found at C:\xampp\xampp-control.exe
)

:: 2. Start MySQL Server (prefer Windows service for speed)
echo [2/4] Starting MySQL Database...
set "MYSQL_SERVICE=MySQL"

:: Try starting via service if installed
sc query "%MYSQL_SERVICE%" >nul 2>&1
if %ERRORLEVEL%==0 (
    net start "%MYSQL_SERVICE%" >nul 2>&1
) else (
    echo MySQL service not installed. Using XAMPP startup script...
    if exist "C:\xampp\mysql_start.bat" (
        cd /d "C:\xampp"
        start /MIN "" mysql_start.bat
    ) else (
        echo MySQL Start Script not found!
    )
)

:: 3. Health-check loop: wait up to 60s (fast exit when ready)
echo [3/4] Waiting for database to be ready (max 60s)...
setlocal enabledelayedexpansion
set /a ATTEMPT=0
set /a MAX_ATTEMPTS=20
:WAIT_DB
for /f %%I in ('powershell -Command "(Test-NetConnection -ComputerName 127.0.0.1 -Port 3306).TcpTestSucceeded"') do set DBREADY=%%I
if /I "!DBREADY!"=="True" (
    echo Database is ready.
) else (
    set /a ATTEMPT+=1
    if !ATTEMPT! geq !MAX_ATTEMPTS! (
        echo Database not ready after 60s. Proceeding (offline mode supported).
    ) else (
        timeout /t 3 /nobreak >nul
        goto WAIT_DB
    )
)
endlocal

:: 4. Start Attendance Application
echo [4/4] Launching Attendance App...
cd /d "C:\Users\aaron\OneDrive\Documents\New Folder\New Folder\Attendance_Tracker_Gui"
if exist "AttendanceTracker.jar" (
    start javaw -jar AttendanceTracker.jar
) else (
    echo AttendanceTracker.jar not found!
    pause
)

exit
