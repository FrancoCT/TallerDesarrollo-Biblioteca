@echo off
rem Doble clic: abre dos ventanas de Chrome que usan el portal solas (Luis a la izquierda, Rosa a la derecha).
rem Requisito: el sistema levantado con  docker compose -p rediseno up -d
rem Para ir mas despacio:  set LENTO=2  antes de ejecutarlo.
cd /d "%~dp0navegador"
if not exist node_modules call npm install --no-audit --no-fund
node simulacion.mjs
pause
