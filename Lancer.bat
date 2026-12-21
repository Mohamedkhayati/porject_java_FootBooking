@echo off
setlocal
call "%~dp0compiler.bat"
if errorlevel 1 goto erreur
java -Dfile.encoding=UTF-8 --module-path "lib/javafx-base-21.0.6-win.jar;lib/javafx-graphics-21.0.6-win.jar;lib/javafx-controls-21.0.6-win.jar" --add-modules javafx.controls -cp "build;src/main/resources;lib/sqlite-jdbc-3.46.1.0.jar;lib/slf4j-api-2.0.16.jar;lib/slf4j-nop-2.0.16.jar" foot.Main
if not errorlevel 1 exit /b 0
:erreur
echo Echec. Verifiez java -version et javac -version, JDK 21 x64 requis.
pause
exit /b 1
