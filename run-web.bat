@echo off
cd /d "%~dp0"
echo Starting PeerTutor web application...
mvn clean compile exec:java
pause
