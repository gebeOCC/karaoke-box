@echo off
rem Builds the Karaoke Box Android app (debug APK) and saves it next to karaoke.html as KaraokeBox.apk.
rem Needs Android Studio (for its Java and the Android SDK) and Node.js. Everything is written to build.log.
rem The first build downloads Gradle and the Android build tools once; later builds take a minute or two.
setlocal
cd /d "%~dp0"
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
rem The Android SDK: where Android Studio puts it, unless android\local.properties or ANDROID_HOME says otherwise.
if not defined ANDROID_HOME if not exist "android\local.properties" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "LOG=%~dp0build.log"
echo Build started %date% %time%> "%LOG%"

rem 0. A fresh copy (for example from GitHub) first needs its Node packages (Capacitor).
if not exist "node_modules\@capacitor\cli" (
  echo Installing the Node packages...>> "%LOG%"
  call npm install >> "%LOG%" 2>&1
  if errorlevel 1 goto failed
)

rem 1. Gradle itself: if an earlier download was interrupted, continue it instead of starting over.
set "GNAME=gradle-9.8.2-all"
set "GURL=https://services.gradle.org/distributions/%GNAME%.zip"
for /r "%USERPROFILE%\.gradle\wrapper\dists\%GNAME%" %%F in (%GNAME%.zip.part) do (
  if exist "%%F" if not exist "%%~dpF%GNAME%.zip" (
    echo Continuing the Gradle download...>> "%LOG%"
    curl.exe -L -C - --retry 20 --retry-delay 5 --retry-all-errors -sS -o "%%F" "%GURL%" >> "%LOG%" 2>&1 && ren "%%F" %GNAME%.zip
  )
)

rem 2. Copy karaoke.html into the app and update the Android project.
call npm run sync >> "%LOG%" 2>&1
if errorlevel 1 goto failed

rem 3. Build the APK.
cd android
call gradlew.bat assembleDebug --console=plain >> "%LOG%" 2>&1
if errorlevel 1 goto failed
copy /y "app\build\outputs\apk\debug\app-debug.apk" "%~dp0..\KaraokeBox.apk" >> "%LOG%"
(echo APK saved as %~dp0..\KaraokeBox.apk)>> "%LOG%"
rem (the parentheses stop cmd from reading "0>>" or "1>>" as a redirection)
(echo EXIT=0)>> "%LOG%"
exit /b 0

:failed
(echo EXIT=1)>> "%LOG%"
exit /b 1
