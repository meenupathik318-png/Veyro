@echo off
rem Installs the version of Veyro with hands on an Android phone over a USB cable, with Google's own adb tool. Nothing on the PC is changed; adb is kept in a temporary folder.
setlocal
title Install Veyro on your phone
set "D=%TEMP%\veyro-install"
if not exist "%D%" mkdir "%D%"
cd /d "%D%"
echo.
echo   Before you go on, on your phone:
echo     1. Settings, About phone: tap "Build number" 7 times (on a Redmi or POCO: "OS version" or "MIUI version").
echo     2. Settings, Developer options: switch on "USB debugging" (on a Redmi or POCO also "Install via USB").
echo     3. Connect the phone with a cable, and tap "Allow" when the phone asks about this computer.
echo.
pause
if not exist "platform-tools\adb.exe" (
  echo   Getting adb from Google ...
  curl.exe -fL -o tools.zip https://dl.google.com/android/repository/platform-tools-latest-windows.zip || goto :net
  tar.exe -xf tools.zip || goto :net
)
echo   Getting Veyro ...
curl.exe -fL -o Veyro-full.apk https://github.com/meenupathik318-png/Veyro/raw/main/download/Veyro-full.apk || goto :net
echo   Looking for your phone ...
"platform-tools\adb.exe" wait-for-usb-device
"platform-tools\adb.exe" install -r Veyro-full.apk
if errorlevel 1 goto :bad
"platform-tools\adb.exe" shell monkey -p in.veyro.app -c android.intent.category.LAUNCHER 1 >nul 2>nul
"platform-tools\adb.exe" kill-server
echo.
echo   Done. Veyro is open on your phone. You can switch USB debugging off again now.
pause
exit /b 0
:net
echo   The download didn't work. Check the internet connection and try again.
pause
exit /b 1
:bad
echo.
echo   The phone refused it. Read the line above. Look at the phone too: it may be asking you to allow the install.
"platform-tools\adb.exe" kill-server
pause
exit /b 1
