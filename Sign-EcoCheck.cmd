@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0"
set "KIT=%~dp0.gradle\ecotools"
if exist "%KIT%\jdk\bin\java.exe" set "JAVA_HOME=%KIT%\jdk"
if exist "%KIT%\sdk\build-tools\37.0.0\apksigner.bat" set "ANDROID_HOME=%KIT%\sdk"
set "TOOLS=%ANDROID_HOME%\build-tools\37.0.0"
set "SIGNER=%TOOLS%\lib\apksigner.jar"
set "JAVA=%JAVA_HOME%\bin\java.exe"
set "FIND=%SystemRoot%\System32\findstr.exe"
set "PS=%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe"
set "KEYDIR=%~dp0..\NTU_EcoCheck-Signing"
set "KEYFILE=%KEYDIR%\EcoCheck-2026.p12"
set "LOCKED=%KEYDIR%\LocalUnlock.dpapi"
set "CERT=818f43c8a56234d9afdc9b7176f182fafa2cfe61c5165b50fbb3d2ea95afb81c"
set "ALIAS=ecocheck-release"
set "INPUT=%~dp0app\build\outputs\apk\release\app-release-unsigned.apk"
set "STAGE=%~dp0app\build\outputs\apk\release\app-release-signed.apk"
if not exist "%JAVA%" goto missing
if /i "%~1"=="--backup" goto backup
if defined ECOCHECK_KEYSTORE (
    set "KEYFILE=%ECOCHECK_KEYSTORE%"
    set "LOCKED="
)
if not exist "%SIGNER%" goto missing
if not exist "%INPUT%" goto missing
if not exist "%KEYFILE%" goto missing
if not exist "%~dp0dist" mkdir "%~dp0dist"
"%TOOLS%\aapt2.exe" dump badging "%INPUT%" | "%FIND%" /b /l /c:"package: name='com.ntu.electricity' " >nul
if errorlevel 1 goto wrong
"%TOOLS%\zipalign.exe" -c -P 16 4 "%INPUT%" >nul
if errorlevel 1 goto wrong
set "VER="
for /f "tokens=2 delims=:, " %%V in ('findstr /c:"versionName" "app\build\outputs\apk\release\output-metadata.json"') do set "VER=%%~V"
if not defined VER goto wrong
set "OUTPUT=%~dp0dist\NTU-EcoCheck-%VER%-release.apk"
if /i "%~1"=="--check" (
    echo Ready to sign version %VER%.
    exit /b 0
)
if not defined LOCKED goto manual
if not exist "%LOCKED%" goto manual
"%PS%" -NoProfile -Command "$ErrorActionPreference='Stop'; Add-Type -AssemblyName System.Security; $p=[Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($env:LOCKED),$null,'CurrentUser'); try { $env:ECOCHECK_SIGN_SECRET=[Text.Encoding]::ASCII.GetString($p); & $env:JAVA -jar $env:SIGNER sign --ks $env:KEYFILE --ks-type PKCS12 --ks-key-alias $env:ALIAS --ks-pass env:ECOCHECK_SIGN_SECRET --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --out $env:STAGE $env:INPUT; $result=$LASTEXITCODE } finally { $env:ECOCHECK_SIGN_SECRET=$null; [array]::Clear($p,0,$p.Length) }; exit $result"
if errorlevel 1 goto fail
goto verify
:manual
"%JAVA%" -jar "%SIGNER%" sign --ks "%KEYFILE%" --ks-type PKCS12 --ks-key-alias "%ALIAS%" --v4-signing-enabled false --out "%STAGE%" "%INPUT%"
if errorlevel 1 goto fail
:verify
"%JAVA%" -jar "%SIGNER%" verify "%STAGE%"
if errorlevel 1 goto wrong
"%JAVA%" -jar "%SIGNER%" verify --print-certs "%STAGE%" | "%FIND%" /i /l /c:"certificate SHA-256 digest: %CERT%" >nul
if errorlevel 1 goto wrong
copy /y /b "%STAGE%" "%OUTPUT%" >nul
if errorlevel 1 goto fail
echo Verified release APK saved in "%OUTPUT%"
exit /b 0

:backup
if not exist "%KEYFILE%" goto missing
if not exist "%LOCKED%" goto missing
set "BACKUP=%KEYDIR%\EcoCheck-Portable-%RANDOM%-%RANDOM%.p12"
if exist "%BACKUP%" goto fail
set "KEYTOOL=%JAVA_HOME%\bin\keytool.exe"
chcp 65001 >nul
echo.
echo   EcoCheck 签名备份
echo   请为便携备份设置一个新密码，并再次输入确认。输入时不显示字符。
echo   请用密码管理器保存该密码，并将备份文件另存到安全位置。
echo.
"%PS%" -NoProfile -Command "$ErrorActionPreference='Stop'; Add-Type -AssemblyName System.Security; $p=[Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($env:LOCKED),$null,'CurrentUser'); try { $env:ECOCHECK_SIGN_SECRET=[Text.Encoding]::ASCII.GetString($p); & $env:KEYTOOL '-J-Duser.language=en' -importkeystore -srckeystore $env:KEYFILE -srcstoretype PKCS12 -srcalias $env:ALIAS '-srcstorepass:env' ECOCHECK_SIGN_SECRET -destkeystore $env:BACKUP -deststoretype PKCS12; $result=$LASTEXITCODE } finally { $env:ECOCHECK_SIGN_SECRET=$null; [array]::Clear($p,0,$p.Length) }; exit $result"
if errorlevel 1 goto fail
if not exist "%BACKUP%" goto fail
echo   已导出 "%BACKUP%"
exit /b 0
:missing
echo Missing key, release build, JDK or Android Build Tools. See README.md.
exit /b 1
:wrong
echo Unexpected package, archive alignment or certificate.
exit /b 1
:fail
echo Operation failed. Check your local signing setup.
exit /b 1
