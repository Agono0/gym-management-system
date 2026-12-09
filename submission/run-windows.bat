@echo off
setlocal
title GYM Management System
cd /d "%~dp0"

if not exist "out" mkdir "out"

where javac >nul 2>nul
if errorlevel 1 (
  echo [ERROR] JDK 21 or newer is required. Install a JDK and put javac on PATH.
  pause
  exit /b 1
)

dir /s /b src\*.java > out\sources.txt
echo main.java >> out\sources.txt
javac --release 21 -encoding UTF-8 -cp "lib\*" -d out @out\sources.txt
if errorlevel 1 (
  echo.
  echo [ERROR] Compilation failed.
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

java -Dfile.encoding=UTF-8 -cp "out;lib\*" main
if errorlevel 1 (
  echo.
  echo [ERROR] The application exited with an error. Check the messages above.
  pause
)
