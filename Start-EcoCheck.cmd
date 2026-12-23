@echo off
setlocal EnableExtensions
set "KIT=%~dp0.gradle\ecotools"
set "ANDROID_HOME=%KIT%\sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "ANDROID_AVD_HOME=%KIT%\avd"
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
set "EMU=%ANDROID_HOME%\emulator\emulator.exe"
set "DEVICE=emulator-5596"
set "FIND=%SystemRoot%\System32\findstr.exe"
if not exist "%ADB%" goto missing
if not exist "%EMU%" goto missing
if not exist "%ANDROID_AVD_HOME%\EcoVerify36.ini" goto missing
"%ADB%" start-server
if errorlevel 1 goto failed
"%ADB%" devices | "%FIND%" /b /c:"%DEVICE%" >nul
if not errorlevel 1 goto running
if /i "%~1"=="--check" (
    echo EcoVerify36 is configured and offline.
    exit /b 0
)
echo Starting EcoVerify36...
start "EcoVerify36" "%EMU%" -avd EcoVerify36 -port 5596 -cores 6 -memory 6144 -gpu host -accel on -no-snapshot -no-boot-anim -no-audio -no-metrics
:running
set /a remaining=90
:wait
"%ADB%" -s %DEVICE% shell getprop sys.boot_completed 2>nul | "%FIND%" /b /c:"1" >nul
if not errorlevel 1 goto ready
set /a remaining-=1
if %remaining% leq 0 goto failed
"%SystemRoot%\System32\timeout.exe" /t 2 /nobreak >nul
goto wait
:ready
"%ADB%" -s %DEVICE% emu avd name 2>nul | "%FIND%" /r /b /c:"EcoVerify36$" /c:"EcoVerify36[^a-zA-Z0-9_]" >nul
if errorlevel 1 goto failed
"%ADB%" -s %DEVICE% shell pm path com.ntu.electricity | "%FIND%" /b /c:"package:" >nul
if errorlevel 1 goto failed
if /i "%~1"=="--check" (
    echo EcoVerify36 is ready. EcoCheck is installed.
    exit /b 0
)
"%ADB%" -s %DEVICE% shell settings put secure show_ime_with_hard_keyboard 1
"%ADB%" -s %DEVICE% shell am start -W -n com.ntu.electricity/.MainActivity
if not errorlevel 1 exit /b 0
:failed
echo Cannot open EcoCheck. Check the EcoVerify36 window and emulator port 5596.
goto error
:missing
echo This launcher requires the local EcoVerify36 emulator. On other PCs use Android Studio.
:error
if /i not "%~1"=="--check" pause
exit /b 1
