@echo off
chcp 65001 >nul
setlocal

echo ========================================================
echo   Cinema Booking System Desktop - Dong goi Windows EXE
echo ========================================================
echo.

cd /d "%~dp0"

set "MVN_CMD=mvn"
where mvn >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    if exist "%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.9\977a63e90f436cd6ade95b4c0e10c20c\bin\mvn.cmd" (
        set "MVN_CMD=%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.9\977a63e90f436cd6ade95b4c0e10c20c\bin\mvn.cmd"
    ) else (
        echo [LOI] Khong tim thay Maven. Vui long cai Maven 3.9+ va them vao PATH.
        exit /b 1
    )
)

where jpackage >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [LOI] Khong tim thay jpackage. Vui long cai JDK 17/21 va them thu muc bin vao PATH.
    exit /b 1
)

echo [1/4] Dang bien dich va dong goi JAR + thu vien...
call "%MVN_CMD%" clean package -DskipTests
if %ERRORLEVEL% NEQ 0 (
    echo [LOI] Maven package that bai.
    exit /b 1
)

echo [2/4] Dang chuan bi thu muc input cho jpackage...
if exist "target\jpackage-input" rmdir /s /q "target\jpackage-input"
mkdir "target\jpackage-input\libs"
copy /Y "target\cinema-desktop.jar" "target\jpackage-input\" >nul
xcopy /E /I /Y "target\libs\*" "target\jpackage-input\libs\" >nul

echo [3/4] Dang tao app-image bang jpackage...
if exist "target\dist\CinemaDesktop" rmdir /s /q "target\dist\CinemaDesktop"
if not exist "target\dist" mkdir "target\dist"

jpackage ^
  --type app-image ^
  --name CinemaDesktop ^
  --input "target\jpackage-input" ^
  --main-jar cinema-desktop.jar ^
  --main-class com.cinema.app.Launcher ^
  --dest "target\dist" ^
  --app-version 1.0.0 ^
  --vendor "Cinema Booking System"
if %ERRORLEVEL% NEQ 0 (
    echo [LOI] jpackage that bai.
    exit /b 1
)

echo [4/4] Dang sao chep file cau hinh mau...
copy /Y "config.example.properties" "target\dist\CinemaDesktop\config.example.properties" >nul

echo.
echo [HOAN TAT] Da tao thanh cong ung dung tai:
echo   %CD%\target\dist\CinemaDesktop\CinemaDesktop.exe
echo.
endlocal
