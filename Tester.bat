@echo off
setlocal
call "%~dp0compiler.bat"
if errorlevel 1 goto erreur
javac --release 21 -encoding UTF-8 -cp "build;lib/*" -d build src\test\java\foot\*.java
if errorlevel 1 goto erreur
java -cp "build;lib/*" org.junit.platform.console.ConsoleLauncher execute --select-class foot.BookingTest --disable-ansi-colors
if errorlevel 1 goto erreur
echo Tests OK.
pause
exit /b 0
:erreur
pause
exit /b 1


