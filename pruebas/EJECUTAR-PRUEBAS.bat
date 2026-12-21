@echo off
rem Doble clic: abre la simulacion del sistema (fases 5 y 6) en una ventana de Git Bash.
rem Opcional: EJECUTAR-PRUEBAS.bat fase5 ^| fase6 ^| unitarias ^| todas
cd /d "%~dp0.."
set CHERE_INVOKING=1
start "Pruebas" "C:\Program Files\Git\usr\bin\mintty.exe" -t "Pruebas - Biblioteca UNU" -s 130,45 -o ScrollbackLines=20000 -e /usr/bin/bash -l -c "bash pruebas/ejecutar.sh %1 2>&1 | tee pruebas/.ultima-corrida.log; echo; read -n1 -r -p 'Presiona una tecla para cerrar esta ventana...'"
