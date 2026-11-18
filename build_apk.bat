@echo off
echo ========================================================
echo   ContextSense - One-Click APK Builder
echo ========================================================
echo.

call .\gradlew assembleDebug

if %ERRORLEVEL% equ 0 (
    copy /Y "app\build\outputs\apk\debug\Context_Sense.apk" ".\Context_Sense.apk" >nul
    echo.
    echo ========================================================
    echo   BUILD SUCCESSFUL!
    echo   Your APK is ready: Context_Sense.apk
    echo ========================================================
) else (
    echo.
    echo [ERROR] Build failed. Please check the error above.
)
echo.
