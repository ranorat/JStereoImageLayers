@echo off

cd /d %~dp0
echo %cd%

java -jar .\JStereoImageLayers.jar 5

pause
