@echo off
rem Starts the Gym Management System desktop app (JavaFX).
rem
rem Usage: double-click run-gui.bat, or run it from a command window.
rem
rem It uses the JDK already installed on this machine and never downloads one.
rem If no JDK 21 or newer is found it says what to install and stops, so the
rem person running it decides what happens next.
setlocal enabledelayedexpansion
title GYM Management System
cd /d "%~dp0"

set "JDK="
call :check "%JAVA_HOME%"
if not defined JDK (
  for /d %%D in ("C:\Program Files\Java\jdk*") do call :check "%%~fD"
)
if not defined JDK (
  for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk*") do call :check "%%~fD"
)
if not defined JDK (
  for /d %%D in ("C:\Program Files\Microsoft\jdk*") do call :check "%%~fD"
)
if not defined JDK (
  for /d %%D in ("C:\Program Files\Amazon Corretto\jdk*") do call :check "%%~fD"
)
if not defined JDK (
  for /d %%D in ("%USERPROFILE%\.jdks\*") do call :check "%%~fD"
)
if not defined JDK (
  for /d %%D in ("%LOCALAPPDATA%\Programs\IntelliJ*\jbr") do call :check "%%~fD"
)
if not defined JDK (
  for /d %%D in ("%LOCALAPPDATA%\JetBrains\Toolbox\apps\IntelliJ*\*\jbr") do call :check "%%~fD"
)
if not defined JDK (
  for %%J in (javac.exe) do if not "%%~$PATH:J"=="" call :check "%%~dp$PATH:J.."
)

if not defined JDK (
  echo.
  echo [ERROR] No JDK 21 or newer was found on this machine, so the app was not started.
  echo.
  echo Install a JDK 21 ^(Eclipse Temurin 21 from https://adoptium.net is one option^), then
  echo either set JAVA_HOME to the JDK folder or put its bin folder on PATH, and run this
  echo script again.
  echo.
  echo This script does not download anything.
  pause
  exit /b 1
)

rem Compile only when something actually changed: the classes in out\ are reused
rem otherwise, so a normal run starts the app straight away.
set "STALE="
if not exist "out\main.class" set "STALE=1"
if not exist "out\.compiled" set "STALE=1"
if not defined STALE (
  for /f "delims=" %%F in ('xcopy /D /L /S /Y "src\*.java" "out\" 2^>nul ^| findstr /i "\.java"') do set "STALE=1"
)
if not defined STALE (
  for /f "delims=" %%F in ('xcopy /D /L /Y "main.java" "out\" 2^>nul ^| findstr /i "main.java"') do set "STALE=1"
)

if defined STALE (
  echo Compiling...
  if not exist "out" mkdir "out"
  dir /s /b src\*.java > out\sources.txt
  echo main.java >> out\sources.txt
  "%JDK%\bin\javac.exe" --release 21 -encoding UTF-8 -cp "lib\*" -d out @out\sources.txt
  if errorlevel 1 (
    echo.
    echo [ERROR] Compilation failed. Check the messages above.
    pause
    exit /b 1
  )
  xcopy /y /q /s /e src\fxml out\fxml >nul
  xcopy /y /q /s /e src\theme out\theme >nul
  xcopy /y /q /s /e src\images out\images >nul
  xcopy /y /q /s /e src\com\gym\i18n out\com\gym\i18n >nul
  xcopy /y /q /s /e src\io\m3fx\css out\io\m3fx\css >nul
  xcopy /y /q /s /e src\io\m3fx\fonts out\io\m3fx\fonts >nul
  xcopy /y /q /s /e src\io\m3fx\i18n out\io\m3fx\i18n >nul
  echo compiled> "out\.compiled"
)

echo Starting the Gym Management System...
"%JDK%\bin\java.exe" -Dfile.encoding=UTF-8 -cp "out;lib\*" main
if errorlevel 1 (
  echo.
  echo [ERROR] The application exited with an error. Check the messages above.
  pause
)
exit /b 0

rem check <folder>: sets JDK when <folder> holds a JDK 21 or newer.
:check
set "CAND=%~1"
if "%CAND%"=="" exit /b 0
if not exist "%CAND%\bin\javac.exe" exit /b 0
if not exist "%CAND%\bin\java.exe" exit /b 0
for /f "tokens=2 delims= " %%V in ('"%CAND%\bin\javac.exe" -version 2^>^&1') do set "JAVACVER=%%V"
for /f "tokens=1 delims=." %%M in ("%JAVACVER%") do set "JAVACMAJOR=%%M"
if not defined JAVACMAJOR exit /b 0
if %JAVACMAJOR% GEQ 21 set "JDK=%CAND%"
exit /b 0
