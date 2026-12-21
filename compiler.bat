@echo off
set "JAVA_HOME=C:\Users\SETUP\AppData\Local\FootBooking\Java21\jdk-21.0.13.1+2"
cd /d "%~dp0"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "PATH=%JAVA_HOME%\bin;%PATH%"
where javac >nul 2>nul
if errorlevel 1 (
 echo Installez Temurin JDK 21 x64 avec PATH et JAVA_HOME, puis relancez VS Code.
 exit /b 1
)
if not exist build mkdir build
javac --release 21 -encoding UTF-8 -cp "lib/*" -d build src\main\java\foot\*.java
if errorlevel 1 exit /b 1
exit /b 0



