@echo off
title Install MySQL as Windows Service (XAMPP)

echo ---------------------------------------------------
echo      Installing MySQL service for fast startup
echo ---------------------------------------------------

set "MYSQLSERVICE=MySQL"
set "XAMPP=C:\xampp"
set "MYSQLBIN=%XAMPP%\mysql\bin"

:: Check if service exists
sc query "%MYSQLSERVICE%" >nul 2>&1
if %ERRORLEVEL%==0 (
  echo Service "%MYSQLSERVICE%" already installed.
) else (
  echo Installing MySQL service...
  if exist "%XAMPP%\mysql_installservice.bat" (
    call "%XAMPP%\mysql_installservice.bat"
  ) else if exist "%MYSQLBIN%\mysqld.exe" (
    "%MYSQLBIN%\mysqld.exe" --install "%MYSQLSERVICE%"
  ) else (
    echo [ERROR] mysqld.exe not found. Please verify XAMPP installation.
    pause
    exit /b 1
  )
)

echo Starting MySQL service...
net start "%MYSQLSERVICE%"

if %ERRORLEVEL%==0 (
  echo [SUCCESS] MySQL service running.
) else (
  echo [ERROR] Failed to start service. Try running as Administrator.
)

pause
