#!/usr/bin/env bash
# Abre las pruebas en una ventana nueva de Git Bash (queda abierta al terminar).
#   bash pruebas/abrir-ventana.sh [simulaciones|fase5|fase6|unitarias|todas]
cd "$(dirname "$0")/.." || exit 1
MINTTY="/c/Program Files/Git/usr/bin/mintty.exe"
CHERE_INVOKING=1 "$MINTTY" -t "Pruebas · Biblioteca UNU" -s 130,45 -o ScrollbackLines=20000 \
  -e /usr/bin/bash -l -c "bash pruebas/ejecutar.sh ${1:-simulaciones} 2>&1 | tee pruebas/.ultima-corrida.log; echo; read -n1 -r -p 'Presiona una tecla para cerrar esta ventana...'" &
echo "Ventana de pruebas abierta (${1:-simulaciones})."
