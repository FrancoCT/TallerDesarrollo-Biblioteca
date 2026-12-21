#!/usr/bin/env bash
# Fase 5: ms-prestamos ya NO llama a ms-libros.
#   - ms-prestamos guarda una copia de los libros (LibroCopia) que llega por eventos libro.*
#   - ms-prestamos cuenta los ejemplares en uso y avisa con ejemplares.actualizados
#   - ms-libros recalcula los "disponibles" del catálogo con ese aviso
# Uso (Git Bash, desde la carpeta Biblioteca): bash pruebas/simulacion-fase5.sh
# Deja la BD como estaba: borra los préstamos que crea y restaura los libros que edita.
cd "$(dirname "$0")/.." || exit 1
source pruebas/lib.sh

titulo "FASE 5 · Copia local de libros y ejemplares en uso por eventos"
requisitos

paso "1. Estado inicial del libro 5 en los dos microservicios"
ver_libro 5
USO0=$(en_uso_libros 5)
DISP0=$(dato libros "SELECT LibStockDisponible FROM Libro WHERE LibCodigo=5")

paso "2. Luis solicita el libro 5 (ms-prestamos decide solo, con su copia local)"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
verificar "solicitud creada" 201 "$CODIGO"
ID1=$(echo "$RESP" | campo preCodigo); CREADOS+=("$ID1")
esperar 3
ver_libro 5
verificar "ms-libros: un ejemplar más en uso" "$((USO0 + 1))" "$(en_uso_libros 5)"
verificar "ms-libros: un disponible menos en el catálogo" "$((DISP0 - 1))" "$(dato libros 'SELECT LibStockDisponible FROM Libro WHERE LibCodigo=5')"

paso "3. Luis cancela: el ejemplar vuelve al catálogo"
llamar PATCH /api/prestamos/$ID1/cancelar "$TL"
verificar "cancelación" 204 "$CODIGO"
esperar 3
verificar "ms-libros: disponibles restaurados" "$DISP0" "$(dato libros 'SELECT LibStockDisponible FROM Libro WHERE LibCodigo=5')"

paso "4. Se APAGA ms-libros y Luis igual puede solicitar"
apagar ms-libros
llamar GET /api/libros/5 "$TL"
verificar_caido "catálogo sin ms-libros"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN5\"}"
verificar "solicitar NO depende de ms-libros" 201 "$CODIGO"
ID2=$(echo "$RESP" | campo preCodigo); CR2=$(echo "$RESP" | campo codigoRecojo); CREADOS+=("$ID2")
sleep 2
ver_colas
verificar "el aviso espera en la cola de ms-libros" 1 "$(mensajes_en_cola libros.ejemplares.q)"

paso "5. Se ENCIENDE ms-libros: procesa lo pendiente y se pone al día solo"
encender ms-libros
cola_vacia() { [ "$(mensajes_en_cola libros.ejemplares.q)" = 0 ]; }
esperar_que "cola de ms-libros vacía" 30 cola_vacia
llamar GET /api/libros/5 "$TL"
verificar "catálogo de vuelta" 200 "$CODIGO"
verificar "con los disponibles al día" "$((DISP0 - 1))" "$(echo "$RESP" | campo stockDisponible)"
nota "ms-libros: $(docker logs rediseno-ms-libros-1 2>&1 | grep -o 'Sincronización inicial.*' | tail -1)"

paso "6. Rosa entrega el libro ($CR2, DNI de Luis) y luego lo recibe de vuelta"
llamar GET /api/prestamos/recojo/$CR2 "$TR"
verificar "buscar por código de recojo" 200 "$CODIGO"
llamar POST /api/prestamos/$ID2/entrega "$TR" "{\"documento\":\"$LUIS_DNI\"}"
verificar "entrega" ACTIVO "$(echo "$RESP" | campo estado)"
llamar PUT /api/prestamos/$ID2/devolucion "$TR"
verificar "devolución" DEVUELTO "$(echo "$RESP" | campo estado)"
esperar 3
ver_libro 5
verificar "disponibles restaurados tras la devolución" "$DISP0" "$(dato libros 'SELECT LibStockDisponible FROM Libro WHERE LibCodigo=5')"

paso "7. Rosa cambia la ubicación en ms-libros: la copia de ms-prestamos se actualiza sola"
CUERPO5='{"isbn":"'$ISBN5'","titulo":"The Clean Coder","autor":"Robert C. Martin","editorial":"Prentice Hall","anio":2011,"catCodigo":1,"stockTotal":3,"ubicacion":"EST-09-Z"}'
llamar PUT /api/libros/5 "$TR" "$CUERPO5"
verificar "editar libro" 200 "$CODIGO"
esperar 3
verificar "copia local en ms-prestamos" EST-09-Z "$(dato prestamos 'SELECT LibUbicacion FROM LibroCopia WHERE LibCodigo=5')"
llamar PUT /api/libros/5 "$TR" "${CUERPO5/EST-09-Z/EST-03-A}"
verificar "ubicación restaurada" 200 "$CODIGO"

paso "8. Rosa da de baja el libro 8: ms-prestamos lo sabe sin preguntarle a nadie"
llamar PATCH /api/libros/8/estado "$TR" '{"activo":false}'
verificar "dar de baja" 200 "$CODIGO"
esperar 3
verificar "copia local: inactivo" 0 "$(dato prestamos 'SELECT LibEstado FROM LibroCopia WHERE LibCodigo=8')"
llamar POST /api/prestamos "$TL" "{\"isbn\":\"$ISBN8\"}"
verificar "solicitar un libro dado de baja" 409 "$CODIGO"
verificar_contiene "regla RN03" '"codigo":"RN03"'
llamar PATCH /api/libros/8/estado "$TR" '{"activo":true}'
verificar "reactivar" 200 "$CODIGO"

paso "9. RN08: ms-libros usa los ejemplares en uso que informa ms-prestamos"
nota "El libro 1 tiene 2 ejemplares en uso; reducir su total a 1 no se permite:"
llamar PUT /api/libros/1 "$TR" '{"isbn":"9786071503145","titulo":"Ingenier\u00eda del software","autor":"Roger S. Pressman","editorial":"McGraw-Hill","anio":2010,"catCodigo":1,"stockTotal":1,"ubicacion":"EST-01-A"}'
verificar "reducir el total por debajo de lo prestado" 409 "$CODIGO"
verificar_contiene "regla RN08" '"codigo":"RN08"'

paso "10. El endpoint antiguo PATCH /api/libros/{id}/stock ya no existe"
llamar PATCH /api/libros/5/stock "$TR" '{"operacion":"DESCONTAR"}'
verificar "endpoint eliminado" 404 "$CODIGO"

paso "11. Correos que generaron los eventos (Mailpit, http://localhost:8025)"
curl -s "$MAILPIT/api/v1/messages?limit=4" | grep -o '"Subject":"[^"]*"' | sed 's/^/   /'
verificar "llegó el correo de la solicitud $CR2" si "$([ "$(correos_con "Solicitud $CR2 registrada")" -ge 1 ] && echo si || echo no)"

paso "12. Limpieza"
limpiar_creados
for libro in 1 5 8; do
  verificar "libro $libro: ms-libros y ms-prestamos coinciden en ejemplares en uso" "$(en_uso_prestamos $libro)" "$(en_uso_libros $libro)"
done
resumen
