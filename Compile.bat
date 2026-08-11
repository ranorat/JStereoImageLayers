@echo off

cd /d %~dp0

echo %cd%

echo コンパイル
javac -Xlint:unchecked -d .\classes .\src\main\java\com\ranorat\app\*.java
echo;

pause

echo java実行
cd .\classes
java com.ranorat.app.StereoAdjusterGUI
echo;

pause

echo jarファイル作成
jar cfm ..\jar\JStereoImageLayers.jar .\MANIFEST.MF .\com\ranorat\app\*.class .\resources
echo;

pause

echo jarファイル実行

rem レイヤーの数はデフォルトで3。　最大値は10までです。
java -jar ..\jar\JStereoImageLayers.jar 5
echo;

pause

