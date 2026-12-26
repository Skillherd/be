@echo off
setlocal
pushd "%~dp0" || exit /b 1

docker compose --env-file .env.docker up --build --wait
set "compose_exit=%ERRORLEVEL%"

popd
exit /b %compose_exit%
