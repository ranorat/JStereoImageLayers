@echo off

cd /d %~dp0
echo %cd%

java -jar .\JStereoImageLayers.jar 10

pause
