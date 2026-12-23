@echo off
setlocal
cd /d "%~dp0"
set "KIT=%~dp0.gradle\ecotools"
if exist "%KIT%\jdk\bin\java.exe" set "JAVA_HOME=%KIT%\jdk"
if exist "%KIT%\gradle" set "GRADLE_USER_HOME=%KIT%\gradle"
if exist "%KIT%\sdk\platform-tools\adb.exe" (
    set "ANDROID_HOME=%KIT%\sdk"
    set "ANDROID_SDK_ROOT=%KIT%\sdk"
)
if not "%~1"=="" (
    call "%~dp0gradlew.bat" --max-workers 4 %*
    if errorlevel 1 exit /b 1
    exit /b 0
)
call "%~dp0gradlew.bat" --max-workers 4 :app:testDebugUnitTest :app:assemblePreview
if errorlevel 1 exit /b 1
if not exist "%~dp0dist" mkdir "%~dp0dist"
set "VER="
for /f "tokens=2 delims=:, " %%V in ('findstr /c:"versionName" "app\build\outputs\apk\preview\output-metadata.json"') do set "VER=%%~V"
if not defined VER exit /b 1
copy /y "%~dp0app\build\outputs\apk\preview\app-preview.apk" "%~dp0dist\NTU-EcoCheck-%VER%.apk" >nul
if errorlevel 1 exit /b 1
echo APK saved in "%~dp0dist".
