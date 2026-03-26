@echo off
title Setup Auto-Startup

echo ---------------------------------------------------
echo      Enabling Auto-Startup for Attendance System
echo ---------------------------------------------------

set "TARGET_SCRIPT=%~dp0Launch_System.bat"
set "SHORTCUT_NAME=Attendance Tracker AutoStart.lnk"
set "STARTUP_FOLDER=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup"

echo Target Script: %TARGET_SCRIPT%
echo Startup Folder: %STARTUP_FOLDER%

echo.
echo Creating shortcut...

powershell -Command "$ws = New-Object -ComObject WScript.Shell; $s = $ws.CreateShortcut('%STARTUP_FOLDER%\%SHORTCUT_NAME%'); $s.TargetPath = '%TARGET_SCRIPT%'; $s.WorkingDirectory = '%~dp0'; $s.Description = 'Starts XAMPP MySQL and Attendance App'; $s.Save()"

echo.
if exist "%STARTUP_FOLDER%\%SHORTCUT_NAME%" (
    echo [SUCCESS] Shortcut created successfully!
    echo The system will now automatically launch XAMPP and the App when you turn on the computer.
) else (
    echo [ERROR] Failed to create shortcut. Please check permissions.
)

pause
