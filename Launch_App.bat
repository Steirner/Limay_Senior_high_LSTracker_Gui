@echo off
setlocal

:: Absolute path of the Attendance Tracker folder
set "APP_HOME=C:\Users\aaron\OneDrive\Documents\Attendance_Tracker_Gui"
set "APP_JAR=%APP_HOME%\AttendanceTracker.jar"

:: Force the working directory to the app folder (not the Startup folder)
cd /d "%APP_HOME%"

set "XAMPP_PANEL=C:\xampp\xampp-control.exe"
set "MYSQL_ADMIN=C:\xampp\mysql\bin\mysqladmin.exe"
set "MYSQL_EXE=C:\xampp\mysql\bin\mysqld.exe"

title Attendance Tracker Launcher

echo ==========================================
echo    ATTENDANCE TRACKER SYSTEM LAUNCHER
echo ==========================================

:: Start XAMPP Control Panel (if available)
if exist "%XAMPP_PANEL%" (
    echo [INFO] Starting XAMPP Control Panel...
    start "" "%XAMPP_PANEL%"
) else (
    echo [WARN] XAMPP control panel not found at "%XAMPP_PANEL%".
)

:: Check if Java is installed
java -version >nul 2>&1
if %errorlevel% neq 0 (
    echo [ERROR] Java is not installed or not in PATH.
    echo Please install Java to run this application.
    pause
    exit /b
)

:: Check if MySQL is running
"%MYSQL_ADMIN%" -u root status >nul 2>&1
if %errorlevel% neq 0 (
    echo [INFO] Starting MySQL Server...
    start /b "" "%MYSQL_EXE%" --console
    
    echo [INFO] Waiting for MySQL to initialize...
    :wait_loop
    timeout /t 2 /nobreak >nul
    "%MYSQL_ADMIN%" -u root status >nul 2>&1
    if %errorlevel% neq 0 (
        echo [INFO] Still waiting...
        goto wait_loop
    )
    echo [SUCCESS] MySQL is now running.
) else (
    echo [INFO] MySQL is already running.
)

:: Launch the App
echo [INFO] Current Directory: %CD%
echo [INFO] Launching Attendance Tracker...
if not exist "%APP_JAR%" (
    echo [ERROR] JAR file not found at: "%APP_JAR%"
    pause
    exit /b
)
java -jar "%APP_JAR%"
if %errorlevel% neq 0 (
    echo.
    echo [ERROR] The application failed to start.
    echo Error Code: %errorlevel%
    echo.
    pause
)


echo [SUCCESS] Application launched. Closing launcher...
timeout /t 2 >nul
exit
