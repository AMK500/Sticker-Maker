@echo off
chcp 65001 > nul
echo ========================================================
echo    جاري بناء وتصدير APK صانع الملصقات إلى مجلد apk...
echo ========================================================

call gradlew.bat assembleRelease

if not exist "%~dp0apk" mkdir "%~dp0apk"

for /R "%~dp0app\build\outputs\apk" %%F in (*.apk) do (
    copy /Y "%%F" "%~dp0apk\StickerMaker-v1.0.1.apk" > nul
    echo.
    echo [✔] تم تصدير الـ APK بنجاح إلى:
    echo     %~dp0apk\StickerMaker-v1.0.1.apk
    goto done
)

:done
echo.
echo ========================================================
explorer "%~dp0apk"
pause
