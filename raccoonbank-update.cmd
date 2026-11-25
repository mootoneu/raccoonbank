@echo off
title RaccoonBank - server
setlocal

cd /d "%~dp0"

echo Updating RaccoonBank...
echo.

call mvnw.cmd package
set "EXIT_CODE=%ERRORLEVEL%"
echo.

endlocal & exit /b %EXIT_CODE%
