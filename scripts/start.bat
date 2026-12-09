@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0..\backend"

if not exist "target\knowpoint-backend-1.0.0.jar" (
    echo [1/2] 未找到 jar，开始打包...
    call mvn -DskipTests package
    if errorlevel 1 (
        echo 打包失败，请检查 Maven 与 JDK 配置。
        pause
        exit /b 1
    )
)

if "%JAVA_HOME%"=="" (
    set "JAVA_EXE=java"
) else (
    set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
)

echo [2/2] 启动知点 AI ... 浏览器访问 http://localhost:8080
"%JAVA_EXE%" -jar target\knowpoint-backend-1.0.0.jar
pause
