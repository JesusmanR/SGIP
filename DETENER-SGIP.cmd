@echo off
rem Apaga SGIP: solo lo que encendio INICIAR-SGIP.cmd, nada mas.
rem Toda la logica esta en herramientas\sgip.ps1 (PowerShell, viene con Windows); este archivo solo lo llama.
rem chcp 65001: la ventana muestra bien las tildes de los mensajes.
chcp 65001 >nul
rem -ExecutionPolicy Bypass: permite ejecutar el lanzador del paquete sin cambiar la configuracion de Windows.
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0herramientas\sgip.ps1" detener
set "CODIGO=%ERRORLEVEL%"
echo.
rem La ventana espera una tecla para que se puedan leer los mensajes (la prueba automatica la salta).
if not defined SGIP_SIN_PAUSA pause
exit /b %CODIGO%
