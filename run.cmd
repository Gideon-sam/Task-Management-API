@echo off
rem Always run from the application folder so its config and data are found.
pushd "%~dp0task-management-api"
call mvnw.cmd spring-boot:run %*
set "APP_EXIT_CODE=%ERRORLEVEL%"
popd
exit /b %APP_EXIT_CODE%
