@echo off
rem Doble clic: toma las evidencias (capturas PNG) de Kafka actividades 5 y 6 y del API Gateway,
rem por separado para ms-usuarios y ms-prestamos, y arma un Word por servicio en evidencias\.
rem Requisito: el sistema levantado con  docker compose -p rediseno up -d  (incluye kafka, kafka-ui y api-gateway)
rem Dura unos 8 minutos: Kafka borra y compacta en tiempo real.
cd /d "%~dp0navegador"
if not exist node_modules\docx call npm install --no-audit --no-fund
node evidencias.mjs
if errorlevel 1 goto fin
node informe-word.mjs
start "" "%~dp0..\evidencias"
:fin
pause
