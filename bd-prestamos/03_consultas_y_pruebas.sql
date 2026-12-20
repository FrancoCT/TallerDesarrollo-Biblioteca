-- =====================================================================
--  bd_prestamos - CONSULTAS DE LAS REGLAS DE NEGOCIO + PRUEBAS
--  Parte A: las consultas que luego usarás en tus repositorios JPA.
--  Parte B: inserts que DEBEN FALLAR (prueban las restricciones).
--  Ejecuta después de 01 y 02.
-- =====================================================================
USE bd_prestamos;

-- =====================================================================
-- PARTE A. Consultas (cambia @usu / @lib para probar cada lector)
-- =====================================================================
SET @usu = 4;   -- prueba con 2, 4, 5, 6 ...
SET @lib = 1;

-- RN01: préstamos activos + reservas pendientes (límite 3 alumno / 5 docente)
SELECT
  (SELECT COUNT(*) FROM Prestamo WHERE UsuCodigo = @usu AND PreEstado = 'ACTIVO')
+ (SELECT COUNT(*) FROM Reserva  WHERE UsuCodigo = @usu AND ResEstado = 'PENDIENTE') AS ocupados;

-- RN04: ¿tiene al menos un préstamo vencido?
SELECT EXISTS (
  SELECT 1 FROM Prestamo
  WHERE UsuCodigo = @usu AND PreEstado = 'ACTIVO' AND PreFechaVencimiento < CURDATE()
) AS tiene_vencidos;

-- RN05: sanción vigente (se decide por FECHA, no por SanEstado)
SELECT MAX(SanFechaFin) AS habilitado_desde
FROM Sancion
WHERE UsuCodigo = @usu AND SanFechaFin > CURDATE();

-- RN06: ¿ya tiene ese libro en préstamo activo o en reserva pendiente?
SELECT
  EXISTS (SELECT 1 FROM Prestamo WHERE UsuCodigo = @usu AND LibCodigo = @lib AND PreEstado = 'ACTIVO')    AS ya_prestado,
  EXISTS (SELECT 1 FROM Reserva  WHERE UsuCodigo = @usu AND LibCodigo = @lib AND ResEstado = 'PENDIENTE') AS ya_reservado;

-- CU-03 Mis préstamos
SELECT PreCodigo, LibCodigo, PreFechaPrestamo, PreFechaVencimiento,
       PreFechaDevolucion, PreDiasRetraso, PreEstado
FROM Prestamo WHERE UsuCodigo = @usu ORDER BY PreFechaPrestamo DESC;

-- CU-08 Préstamos vencidos (mayor atraso primero)
SELECT PreCodigo, UsuCodigo, LibCodigo, PreFechaVencimiento,
       DATEDIFF(CURDATE(), PreFechaVencimiento) AS dias_atraso
FROM Prestamo
WHERE PreEstado = 'ACTIVO' AND PreFechaVencimiento < CURDATE()
ORDER BY dias_atraso DESC;

-- CU-09 Libros más prestados en un rango (el título lo pides a ms-libros)
SET @desde = CURDATE() - INTERVAL 90 DAY, @hasta = CURDATE();
SELECT LibCodigo, COUNT(*) AS veces_prestado
FROM Prestamo
WHERE PreFechaPrestamo >= @desde AND PreFechaPrestamo < @hasta + INTERVAL 1 DAY
GROUP BY LibCodigo
ORDER BY veces_prestado DESC;

-- Tarea diaria 8:00 -> evento prestamo.por-vencer (vencen mañana)
SELECT PreCodigo, UsuCodigo, LibCodigo, PreFechaVencimiento
FROM Prestamo
WHERE PreEstado = 'ACTIVO' AND PreFechaVencimiento = CURDATE() + INTERVAL 1 DAY;

-- Tarea cada hora -> reservas PENDIENTES con el plazo pasado (pasan a VENCIDA)
SELECT ResCodigo, ResNumero, UsuCodigo, LibCodigo, ResFechaLimite
FROM Reserva
WHERE ResEstado = 'PENDIENTE' AND ResFechaLimite < NOW();

-- CU-12 Buscar reserva por código
SELECT * FROM Reserva WHERE ResNumero = 'R-000001';


-- =====================================================================
-- PARTE B. Pruebas de restricciones: CADA UNA DEBE DAR ERROR.
-- En Workbench ejecútalas una por una (Ctrl+Enter con el cursor encima).
-- =====================================================================

-- B1. RN06: segundo préstamo ACTIVO del mismo libro (lector 2, libro 1)
--     -> Error 1062 Duplicate entry ... 'uk_pre_activo_lector_libro'
INSERT INTO Prestamo (UsuCodigo, LibCodigo, UsuCodigoBibliotecario, PreFechaVencimiento)
VALUES (2, 1, 1, CURDATE() + INTERVAL 7 DAY);

-- B2. RN02: plazo de 10 días (solo se permite 7 o 14) -> ck_pre_plazo
INSERT INTO Prestamo (UsuCodigo, LibCodigo, UsuCodigoBibliotecario, PreFechaVencimiento)
VALUES (3, 2, 1, CURDATE() + INTERVAL 10 DAY);

-- B3. Estado inexistente -> ck_pre_estado (o ck_pre_coherencia; MySQL informa la primera que revisa)
INSERT INTO Prestamo (UsuCodigo, LibCodigo, UsuCodigoBibliotecario, PreFechaVencimiento, PreEstado)
VALUES (3, 2, 1, CURDATE() + INTERVAL 14 DAY, 'PERDIDO');

-- B4. DEVUELTO sin fecha de devolución -> ck_pre_coherencia
INSERT INTO Prestamo (UsuCodigo, LibCodigo, UsuCodigoBibliotecario, PreFechaVencimiento, PreEstado)
VALUES (3, 2, 1, CURDATE() + INTERVAL 14 DAY, 'DEVUELTO');

-- B5. Segunda sanción para el mismo préstamo -> uk_san_prestamo
INSERT INTO Sancion (PreCodigo, UsuCodigo, SanFechaInicio, SanFechaFin, SanMotivo)
VALUES (6, 6, CURDATE(), CURDATE() + INTERVAL 2 DAY, 'Duplicada');

-- B6. Sanción de un préstamo que no existe -> fk_san_prestamo
INSERT INTO Sancion (PreCodigo, UsuCodigo, SanFechaInicio, SanFechaFin, SanMotivo)
VALUES (999, 6, CURDATE(), CURDATE() + INTERVAL 2 DAY, 'No existe');

-- B7. Código de reserva con formato inválido -> ck_res_numero
INSERT INTO Reserva (ResNumero, UsuCodigo, LibCodigo, ResFechaReserva, ResFechaLimite)
VALUES ('X-12', 3, 1, NOW(), NOW() + INTERVAL 48 HOUR);

-- B8. RN09: plazo de reserva distinto de 48 h -> ck_res_plazo
INSERT INTO Reserva (ResNumero, UsuCodigo, LibCodigo, ResFechaReserva, ResFechaLimite)
VALUES ('R-000099', 3, 1, NOW(), NOW() + INTERVAL 72 HOUR);

-- B9. RN06: segunda reserva PENDIENTE del mismo libro (lector 2, libro 6)
--     -> uk_res_pendiente_lector_libro
INSERT INTO Reserva (ResNumero, UsuCodigo, LibCodigo, ResFechaReserva, ResFechaLimite)
VALUES ('R-000098', 2, 6, NOW(), NOW() + INTERVAL 48 HOUR);

-- B10. RN10: marcar ENTREGADA sin préstamo ni bibliotecario -> ck_res_coherencia
UPDATE Reserva SET ResEstado = 'ENTREGADA' WHERE ResCodigo = 1;

-- B11. Borrar un préstamo que tiene sanción -> fk_san_prestamo (RESTRICT)
DELETE FROM Prestamo WHERE PreCodigo = 6;
