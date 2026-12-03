@echo off
title RaccoonBank - server
setlocal

cd /d "%~dp0"

echo Starting RaccoonBank...
echo Open https://localhost:8080 once the server is ready.
echo Press Ctrl+C to stop the server.
echo.

call java -jar .\target\raccoonbank-1.0.0.jar
set "EXIT_CODE=%ERRORLEVEL%"

echo.
if "%EXIT_CODE%"=="0" (
    echo The server has stopped.
) else (
    echo The server stopped with exit code %EXIT_CODE%.
	netstat -ano | findstr :8080
	echo If port 8080 is still in use, use the PID from the output above with taskkill.exe /F /PID.
)
echo Press any key to close this window.
pause >nul

endlocal & exit /b %EXIT_CODE%
