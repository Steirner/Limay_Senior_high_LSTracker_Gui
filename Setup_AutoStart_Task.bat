@echo off
title Setup Auto-Startup (Task Scheduler)

echo ---------------------------------------------------
echo      Scheduling Auto-Startup for Attendance System
echo ---------------------------------------------------

set "LAUNCH=%~dp0Launch_System.bat"
set "TASKNAME=AttendanceAutoStart"

echo Task Name   : %TASKNAME%
echo Target      : %LAUNCH%
echo Start Type  : On user logon (30s delay)

schtasks /query /TN "%TASKNAME%" >nul 2>&1
if %ERRORLEVEL%==0 (
    echo Task already exists. Updating...
    schtasks /delete /TN "%TASKNAME%" /F >nul 2>&1
)

schtasks /create ^
  /SC ONLOGON ^
  /TN "%TASKNAME%" ^
  /TR "\"%LAUNCH%\"" ^
  /DELAY 0000:30 ^
  /RL LIMITED ^
  /F

if %ERRORLEVEL%==0 (
    echo [SUCCESS] Task created. App will start ~30s after login.
) else (
    echo [ERROR] Could not create task. Try running as Administrator.
)

pause
