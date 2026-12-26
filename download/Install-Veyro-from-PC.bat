@echo off
rem Puts the version of Veyro with hands on an Android phone, with Google's own adb tool, and switches on what it needs after you agree.
rem Nothing on the PC is changed; adb is kept in a temporary folder.
setlocal enabledelayedexpansion
title Install Veyro on your phone
set "D=%TEMP%\veyro-install"
if not exist "%D%" mkdir "%D%"
cd /d "%D%"
set "A=platform-tools\adb.exe"
set "FROM=https://github.com/meenupathik318-png/Veyro/raw/main/download"
echo.
echo   VEYRO FOR YOUR PHONE
echo.
echo   Once, on the phone:
echo     1. Settings, About phone: tap "Build number" 7 times.
echo        (Redmi, POCO, Xiaomi: tap "OS version" or "MIUI version" 7 times.)
echo     2. In Settings, open Developer options (often under System or Additional settings).
echo.
echo   How do you want to connect?
echo     1  USB cable
echo     2  Wi-Fi, without a cable (Android 11 or newer, same Wi-Fi as this PC)
echo.
choice /c 12 /n /m "  Press 1 or 2: "
set "WAY=%errorlevel%"
echo.
if not exist "%A%" (
  echo   Getting adb from Google ...
  curl.exe -fsSL -o tools.zip https://dl.google.com/android/repository/platform-tools-latest-windows.zip || goto :net
  tar.exe -xf tools.zip || goto :net
)
echo   Getting Veyro ...
curl.exe -fsSL -o Veyro-full.apk %FROM%/Veyro-full.apk || goto :net
curl.exe -fsSL -o veyro-setup.sh %FROM%/veyro-setup.sh || goto :net
if "%WAY%"=="2" goto :wifi

echo.
echo   In Developer options switch on "USB debugging".
echo   Redmi, POCO, Xiaomi: also "Install via USB" and "USB debugging (Security settings)".
echo   Now connect the phone with a cable. When it asks about this computer, tap Allow.
echo.
echo   Waiting for the phone ...
"%A%" wait-for-usb-device
set "T=-d"
goto :go

:wifi
echo.
echo   In Developer options switch on "Wireless debugging" and tap on its name.
echo   Then tap "Pair device with pairing code". The phone shows a code, and an address below it.
echo.
set /p "PAIR=  Type that address, like 192.168.1.5:41234 : "
set /p "CODE=  Type the 6 numbers of the code: "
"%A%" pair %PAIR% %CODE%
if errorlevel 1 goto :pair
echo.
echo   Close that window on the phone. The Wireless debugging page shows "IP address and port".
set /p "ADDR=  Type that one (the number after : is a different one): "
"%A%" connect %ADDR%
set "T=-s %ADDR%"
"%A%" %T% get-state >nul 2>nul
if errorlevel 1 goto :pair

:go
echo.
echo   Installing ...
"%A%" %T% install -r Veyro-full.apk
if errorlevel 1 goto :bad
echo.
echo   Veyro is on your phone. I can also switch on what it needs:
echo     microphone, contacts, notifications, the orb over other apps, seeing which app is open,
echo     hands (tapping and typing in apps for you), reading and answering messages when you ask,
echo     and that the battery saver doesn't close it.
echo   You can switch each of them off again in the phone's settings.
echo.
choice /c yn /n /m "  Switch these on? (y/n) "
if errorlevel 2 goto :open
echo.
echo   Should Veyro also be the phone's assistant app, the one that opens with the home gesture?
echo   It takes the place of Google's. The microphone then works most reliably.
choice /c yn /n /m "  (y/n) "
if errorlevel 2 (set "R=") else (set "R=assistant")
echo.
"%A%" %T% push veyro-setup.sh /data/local/tmp/veyro-setup.sh >nul
"%A%" %T% shell sh /data/local/tmp/veyro-setup.sh %R%
"%A%" %T% shell rm /data/local/tmp/veyro-setup.sh

:open
"%A%" %T% shell am start -n in.veyro.app/.MainActivity >nul 2>nul
"%A%" kill-server >nul 2>nul
echo.
echo   Done. Veyro is open on your phone. In Settings there, tap "Check that everything works".
echo   You can switch USB or wireless debugging off again now.
echo.
pause
exit /b 0

:net
echo.
echo   The download didn't work. Check the internet connection and try again.
pause
exit /b 1
:pair
echo.
echo   That didn't connect. Check that phone and PC are on the same Wi-Fi, get a new code and start this again. Or use a cable.
pause
exit /b 1
:bad
echo.
echo   The phone refused it. Read the line above. Look at the phone too: it may be asking you to allow the install.
"%A%" kill-server >nul 2>nul
pause
exit /b 1
