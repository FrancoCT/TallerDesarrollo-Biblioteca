#!/usr/bin/env bash
# Simula el funcionamiento del sistema (en Docker) y comprueba cada paso.
#   bash pruebas/ejecutar.sh               -> simulaciones: fase 5 + fase 6
#   bash pruebas/ejecutar.sh fase5|fase6   -> solo esa simulación
#   bash pruebas/ejecutar.sh unitarias     -> pruebas de Maven de los 4 microservicios (JUnit + JaCoCo)
#   bash pruebas/ejecutar.sh ms-prestamos  -> pruebas de Maven de un solo microservicio
#   bash pruebas/ejecutar.sh todas         -> unitarias + simulaciones
# Para verlo en una ventana aparte: doble clic en pruebas/EJECUTAR-PRUEBAS.bat
cd "$(dirname "$0")/.." || exit 1
source pruebas/lib.sh
QUE=${1:-simulaciones}
RESULTADOS=()

unitarias() {   # unitarias ms-xxx
  titulo "PRUEBAS UNITARIAS Y DE INTEGRACIÓN · $1"
  (
    cd "$1" || exit 1
    rm -rf target; rm -rf target
    mvn -B -o test 2>&1 | tee "../pruebas/.ultimo-$1.log" | while IFS= read -r l; do
      l=${l%$'\r'}
      case "$l" in
        *"Tests run:"*" in pe."*)
          clase=${l##*.}; n=$(echo "$l" | sed -n 's/.*Tests run: \([0-9]*\), Failures: \([0-9]*\), Errors: \([0-9]*\), Skipped: \([0-9]*\).*/\1 \2 \3 \4/p')
          set -- $n
          if [ "$2" = 0 ] && [ "$3" = 0 ]; then printf '   %s✔%s %-45s %s%3s pruebas%s\n' "$VERDE" "$R" "$clase" "$GRIS" "$1" "$R"
          else printf '   %s✘ %-45s %s pruebas, %s fallas, %s errores%s\n' "$ROJO" "$clase" "$1" "$2" "$3" "$R"; fi ;;
        "[INFO] Tests run:"*|"[ERROR] Tests run:"*|"[WARNING] Tests run:"*) printf '%s   TOTAL %s%s\n' "$NEG" "${l#*] }" "$R" ;;
        *"coverage checks have been met"*) printf '   %s✔ Cobertura mínima (JaCoCo) cumplida%s\n' "$VERDE" "$R" ;;
        *"Coverage checks have not been met"*|*"Rule violated"*) printf '   %s✘ %s%s\n' "$ROJO" "${l#*] }" "$R" ;;
        "[ERROR] Failures:"*|"[ERROR] Errors:"*|"[ERROR]   "*) printf '   %s%s%s\n' "$ROJO" "${l#*] }" "$R" ;;
        *"BUILD SUCCESS"*) printf '   %sBUILD SUCCESS%s\n' "$VERDE" "$R" ;;
        *"BUILD FAILURE"*) printf '   %sBUILD FAILURE (detalle en pruebas/.ultimo-%s.log)%s\n' "$ROJO" "$1" "$R" ;;
      esac
    done
    exit "${PIPESTATUS[0]}"
  )
  local r=$?
  RESULTADOS+=("$([ $r -eq 0 ] && echo "${VERDE}✔" || echo "${ROJO}✘") $1 (Maven)${R}")
}

simulacion() {   # simulacion 5|6
  bash "pruebas/simulacion-fase$1.sh"
  local r=$?
  RESULTADOS+=("$([ $r -eq 0 ] && echo "${VERDE}✔" || echo "${ROJO}✘") Simulación fase $1 (sistema en Docker)${R}")
}

case "$QUE" in
  unitarias) for s in ms-usuarios ms-libros ms-prestamos ms-notificaciones; do unitarias $s; done ;;
  simulaciones) simulacion 5; simulacion 6 ;;
  ms-usuarios|ms-libros|ms-prestamos|ms-notificaciones) unitarias "$QUE" ;;
  fase5) simulacion 5 ;;
  fase6) simulacion 6 ;;
  todas)
    for s in ms-usuarios ms-libros ms-prestamos ms-notificaciones; do unitarias $s; done
    simulacion 5; simulacion 6 ;;
  *) echo "Uso: bash pruebas/ejecutar.sh [simulaciones|fase5|fase6|unitarias|todas]"; exit 2 ;;
esac

titulo "RESULTADO GENERAL"
for r in "${RESULTADOS[@]}"; do printf '   %s\n' "$r"; done
printf '%s' "${RESULTADOS[*]}" | grep -q '✘' && exit 1 || exit 0
