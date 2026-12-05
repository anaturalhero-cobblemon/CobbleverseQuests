@echo off
echo Cobbleverse Quests build requires JDK 21 and Gradle 8.12.1.
gradle build
if errorlevel 1 exit /b 1
echo.
echo Build complete. JAR is in build\libs\
