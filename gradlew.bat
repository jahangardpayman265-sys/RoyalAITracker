@echo off
setlocal
set "APP_HOME=%~dp0"
set "GRADLE_VERSION=8.9"
if not defined GRADLE_USER_HOME set "GRADLE_USER_HOME=%USERPROFILE%\.gradle"
set "CACHE=%GRADLE_USER_HOME%\royal-wrapper"
set "GRADLE=%CACHE%\gradle-%GRADLE_VERSION%\bin\gradle.bat"
if not exist "%GRADLE%" (
  if not exist "%CACHE%" mkdir "%CACHE%"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$u='https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip'; Invoke-WebRequest -Uri $u -OutFile '%CACHE%\gradle-%GRADLE_VERSION%-bin.zip'; Expand-Archive -Path '%CACHE%\gradle-%GRADLE_VERSION%-bin.zip' -DestinationPath '%CACHE%' -Force"
  if errorlevel 1 exit /b 1
)
call "%GRADLE%" -p "%APP_HOME%" %*
exit /b %ERRORLEVEL%
