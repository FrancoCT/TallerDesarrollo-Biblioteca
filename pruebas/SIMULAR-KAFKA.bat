@echo off
rem Doble clic: actividad 5 de Kafka. A la izquierda el portal (Rosa y Luis generan eventos),
rem a la derecha Kafka UI muestra los topics con retention.ms=60000 y como los mensajes se borran tras 1 minuto.
rem Requisito: el sistema levantado con  docker compose -p rediseno up -d
cd /d "%~dp0navegador"
if not exist node_modules call npm install --no-audit --no-fund
node simulacion-kafka.mjs
pause
