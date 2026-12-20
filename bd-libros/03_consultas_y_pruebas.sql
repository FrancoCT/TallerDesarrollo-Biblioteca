-- =====================================================================
--  bd_libros - CONSULTAS DEL SERVICIO + PRUEBAS DE VALIDACIÓN
--  Parte A: consultas que luego usará ms-libros (repositorios JPA).
--  Parte B: operaciones que DEBEN FALLAR (prueban las restricciones).
--  Ejecuta después de 01 y 02.
-- =====================================================================
USE bd_libros;

-- =====================================================================
-- PARTE A. Consultas
-- =====================================================================

-- CU-02 Buscar en el catálogo: texto (título, autor o ISBN) + categoría opcional,
-- solo libros activos, "disponibles de total", paginado de 10 en 10.
SET @q = 'clean', @cat = NULL;
SELECT l.LibCodigo, l.LibIsbn, l.LibTitulo, l.LibAutor, l.LibAnio, l.LibUbicacion,
       CONCAT(l.LibStockDisponible, ' de ', l.LibStockTotal) AS disponibles, c.CatNombre
FROM Libro l JOIN Categoria c ON c.CatCodigo = l.CatCodigo
WHERE l.LibEstado = 1
  AND (@cat IS NULL OR l.CatCodigo = @cat)
  AND (l.LibTitulo LIKE CONCAT('%', @q, '%') OR l.LibAutor LIKE CONCAT('%', @q, '%') OR l.LibIsbn LIKE CONCAT('%', @q, '%'))
ORDER BY l.LibTitulo
LIMIT 10 OFFSET 0;

-- Búsqueda sin tildes: 'ingenieria' encuentra 'Ingeniería del software'
SELECT LibCodigo, LibTitulo FROM Libro WHERE LibTitulo LIKE '%ingenieria%';

-- Contrato con ms-prestamos: GET /api/libros/isbn/{isbn} y GET /api/libros/{id}
SELECT LibCodigo, LibIsbn, LibTitulo, LibAutor, LibUbicacion, LibStockTotal, LibStockDisponible, LibEstado
FROM Libro WHERE LibIsbn = '9786071503145';
SELECT LibCodigo, LibIsbn, LibTitulo, LibAutor, LibUbicacion, LibStockTotal, LibStockDisponible, LibEstado
FROM Libro WHERE LibCodigo = 6;

-- CP-13 / RN03: DESCONTAR con UPDATE condicional en una sola sentencia.
-- Libro 6 tiene 0 disponibles -> 0 filas afectadas -> el servicio responde 409.
UPDATE Libro SET LibStockDisponible = LibStockDisponible - 1
WHERE LibCodigo = 6 AND LibEstado = 1 AND LibStockDisponible > 0;
SELECT ROW_COUNT() AS filas_descontar_libro6;    -- 0

-- Libro 5 tiene 3 disponibles -> 1 fila afectada -> queda en 2
UPDATE Libro SET LibStockDisponible = LibStockDisponible - 1
WHERE LibCodigo = 5 AND LibEstado = 1 AND LibStockDisponible > 0;
SELECT ROW_COUNT() AS filas_descontar_libro5;    -- 1

-- REPONER: nunca supera el total
UPDATE Libro SET LibStockDisponible = LibStockDisponible + 1
WHERE LibCodigo = 5 AND LibStockDisponible < LibStockTotal;
SELECT ROW_COUNT() AS filas_reponer_libro5;      -- 1 (vuelve a 3)
UPDATE Libro SET LibStockDisponible = LibStockDisponible + 1
WHERE LibCodigo = 5 AND LibStockDisponible < LibStockTotal;
SELECT ROW_COUNT() AS filas_reponer_libro5_lleno;  -- 0 (ya está en 3 de 3)

-- RN08: ejemplares prestados = total - disponible.
-- No se puede dar de baja ni bajar el total por debajo de lo prestado.
SELECT LibCodigo, LibTitulo, LibStockTotal - LibStockDisponible AS prestados,
       (LibStockTotal - LibStockDisponible) > 0 AS no_se_puede_dar_de_baja
FROM Libro WHERE LibCodigo IN (1, 5, 6);

-- RN08: cambiar el total de 3 a 1 en el libro 1 (tiene 2 prestados) NO procede;
-- el servicio calcula el nuevo disponible = nuevoTotal - prestados y lo rechaza si es negativo.
SELECT LibCodigo, 1 - (LibStockTotal - LibStockDisponible) AS nuevo_disponible_si_total_1
FROM Libro WHERE LibCodigo = 1;   -- -1 -> rechazar

-- Categorías activas para el formulario de registro
SELECT CatCodigo, CatNombre FROM Categoria WHERE CatEstado = 1 ORDER BY CatNombre;


-- =====================================================================
-- PARTE B. Pruebas de restricciones: CADA UNA DEBE DAR ERROR.
-- En Workbench ejecútalas una por una (Ctrl+Enter).
-- =====================================================================

-- B1. CP-08: ISBN con dígito verificador incorrecto -> ck_lib_isbn
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (1, '9786071503146', 'Prueba', 'Autor', 2020, 1, 1);

-- B2. ISBN con letras -> ck_lib_isbn
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (1, '97860715031X5', 'Prueba', 'Autor', 2020, 1, 1);

-- B3. ISBN repetido -> uk_lib_isbn
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (1, '9780132350884', 'Prueba', 'Autor', 2020, 1, 1);

-- B4. Año 1899 -> ck_lib_anio
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (1, '9780596009205', 'Prueba', 'Autor', 1899, 1, 1);

-- B5. Stock total 0 -> ck_lib_stock_total
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (1, '9780596009205', 'Prueba', 'Autor', 2020, 0, 0);

-- B6. RN03: disponible mayor que el total -> ck_lib_stock_disp
UPDATE Libro SET LibStockDisponible = 4 WHERE LibCodigo = 5;

-- B7. RN03: disponible negativo -> ck_lib_stock_disp
UPDATE Libro SET LibStockDisponible = -1 WHERE LibCodigo = 6;

-- B8. Título solo con espacios -> ck_lib_titulo
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (1, '9780596009205', '   ', 'Autor', 2020, 1, 1);

-- B9. Categoría inexistente -> fk_lib_categoria
INSERT INTO Libro (CatCodigo, LibIsbn, LibTitulo, LibAutor, LibAnio, LibStockTotal, LibStockDisponible)
VALUES (99, '9780596009205', 'Prueba', 'Autor', 2020, 1, 1);

-- B10. Categoría repetida aunque cambien mayúsculas y tildes -> uk_cat_nombre
INSERT INTO Categoria (CatNombre) VALUES ('INGENIERIA DE SOFTWARE');

-- B11. Ubicación en minúsculas -> ck_lib_ubicacion
UPDATE Libro SET LibUbicacion = 'est-01-a' WHERE LibCodigo = 1;

-- B12. Borrar una categoría que tiene libros -> fk_lib_categoria (RESTRICT)
DELETE FROM Categoria WHERE CatCodigo = 1;
