-- =====================================================================
--  bd_prestamos - DATOS DE PRUEBA (solo desarrollo)
--  Las fechas son relativas a HOY, así el escenario siempre es válido
--  sin importar el día en que se ejecute.
--
--  IMPORTANTE (integración): los ids de usuarios y libros son FK lógicas.
--  Deben coincidir con los datos de prueba de ms-usuarios (Bianca) y
--  ms-libros (Pablo). Acuerden con ellos esta tabla de ids:
--
--   UsuCodigo  Tipo           Escenario que cubre
--   ---------  -------------  ------------------------------------------
--   1          BIBLIOTECARIO  registra préstamos / entregas
--   2          ALUMNO         1 préstamo activo + 1 reserva pendiente (CP-01)
--   3          DOCENTE        sin préstamos activos, solo historial (CP-02)
--   4          ALUMNO         3 préstamos activos = límite (CP-03)
--   5          ALUMNO         1 préstamo vencido (CP-05)
--   6          ALUMNO         sanción vigente hasta mañana (CP-06)
--   7          DOCENTE        reserva ya entregada -> préstamo activo (CP-21)
--
--   LibCodigo 1..6 = seis libros activos del catálogo de prueba de ms-libros
-- =====================================================================
USE bd_prestamos;

SET @hoy   = CURDATE();
SET @ahora = NOW();

-- ---------------- Copia local de los usuarios ----------------
-- Mismos datos que bd-usuarios/02_datos_prueba.sql (en producción la llenan los eventos usuario.*).
-- Fecha antigua a propósito: cualquier evento o token real la reemplaza.
INSERT INTO Lector (UsuCodigo, LecCodigoUniversitario, LecDni, LecNombres, LecApellidos, LecCorreo,
                    LecTipo, LecActivo, LecActualizadoEn) VALUES
(1, '2010000001', '70000001', 'Rosa',   'Vela',  'rosa.vela@gmail.com',     'BIBLIOTECARIO', 1, '2026-01-01 00:00:00'),
(2, '2021000002', '70000002', 'Ana',    'Ríos',  'ana.rios@gmail.com',      'ALUMNO',        1, '2026-01-01 00:00:00'),
(3, '2020000003', '70000003', 'Luis',   'Paz',   'luis.paz@gmail.com',      'DOCENTE',       1, '2026-01-01 00:00:00'),
(4, '2021000004', '70000004', 'Carlos', 'Soto',  'carlos.soto@gmail.com',   'ALUMNO',        1, '2026-01-01 00:00:00'),
(5, '2021000005', '70000005', 'María',  'León',  'maria.leon@gmail.com',    'ALUMNO',        1, '2026-01-01 00:00:00'),
(6, '2021000006', '70000006', 'Jorge',  'Ruiz',  'jorge.ruiz@gmail.com',    'ALUMNO',        1, '2026-01-01 00:00:00'),
(7, '2020000007', '70000007', 'Elena',  'Cruz',  'elena.cruz@unu.edu.pe',   'DOCENTE',       1, '2026-01-01 00:00:00'),
(8, '2021000008', '70000008', 'Pedro',  'Gómez', 'pedro.gomez@hotmail.com', 'ALUMNO',        0, '2026-01-01 00:00:00');

-- ---------------- Préstamos ----------------
INSERT INTO Prestamo (PreCodigo, UsuCodigo, LibCodigo, UsuCodigoBibliotecario,
                      PreFechaPrestamo, PreFechaVencimiento, PreFechaDevolucion,
                      PreDiasRetraso, PreEstado) VALUES
-- Alumno 2: un préstamo activo, vence en 5 días
(1, 2, 1, 1, @ahora - INTERVAL 2 DAY,  @hoy + INTERVAL 5 DAY,  NULL, 0, 'ACTIVO'),
-- Alumno 4: tres préstamos activos (llegó al límite RN01)
(2, 4, 1, 1, @ahora - INTERVAL 1 DAY,  @hoy + INTERVAL 6 DAY,  NULL, 0, 'ACTIVO'),
(3, 4, 2, 1, @ahora - INTERVAL 1 DAY,  @hoy + INTERVAL 6 DAY,  NULL, 0, 'ACTIVO'),
(4, 4, 3, 1, @ahora - INTERVAL 6 DAY,  @hoy + INTERVAL 1 DAY,  NULL, 0, 'ACTIVO'),  -- vence mañana: recordatorio 8:00
-- Alumno 5: préstamo vencido hace 2 días (RN04)
(5, 5, 2, 1, @ahora - INTERVAL 9 DAY,  @hoy - INTERVAL 2 DAY,  NULL, 0, 'ACTIVO'),
-- Alumno 6: devolvió hoy con 1 día de retraso -> sanción (RN07)
(6, 6, 3, 1, @ahora - INTERVAL 8 DAY,  @hoy - INTERVAL 1 DAY,  @ahora, 1, 'DEVUELTO_CON_RETRASO'),
-- Docente 3: historial devuelto a tiempo
(7, 3, 4, 1, @ahora - INTERVAL 30 DAY, @hoy - INTERVAL 16 DAY, @ahora - INTERVAL 20 DAY, 0, 'DEVUELTO'),
-- Docente 7: préstamo generado por la entrega de una reserva (plazo 14 días)
(8, 7, 4, 1, @ahora - INTERVAL 1 HOUR, DATE(@ahora - INTERVAL 1 HOUR) + INTERVAL 14 DAY, NULL, 0, 'ACTIVO'),
-- Préstamos de meses anteriores para el reporte de "más prestados"
(9,  2, 5, 1, @ahora - INTERVAL 60 DAY, DATE(@ahora - INTERVAL 60 DAY) + INTERVAL 7 DAY, @ahora - INTERVAL 55 DAY, 0, 'DEVUELTO'),
(10, 5, 5, 1, @ahora - INTERVAL 45 DAY, DATE(@ahora - INTERVAL 45 DAY) + INTERVAL 7 DAY, @ahora - INTERVAL 40 DAY, 0, 'DEVUELTO');

-- ---------------- Sanciones ----------------
-- Retraso 1 día, devolvió hoy: suspendido hoy, habilitado desde mañana
INSERT INTO Sancion (SanCodigo, PreCodigo, UsuCodigo, SanFechaInicio, SanFechaFin, SanMotivo, SanEstado) VALUES
(1, 6, 6, @hoy, @hoy + INTERVAL 1 DAY, 'Devolución con 1 día de retraso del préstamo 6', 'VIGENTE');

-- ---------------- Reservas ----------------
INSERT INTO Reserva (ResCodigo, ResNumero, UsuCodigo, LibCodigo, ResFechaReserva, ResFechaLimite,
                     ResEstado, PreCodigo, UsuCodigoBibliotecario, ResFechaEntrega) VALUES
-- Pendiente y vigente (alumno 2)
(1, 'R-000001', 2, 6, @ahora - INTERVAL 2 HOUR,  @ahora - INTERVAL 2 HOUR  + INTERVAL 48 HOUR, 'PENDIENTE', NULL, NULL, NULL),
-- Pendiente pero con el plazo vencido: la tarea horaria debe marcarla VENCIDA (CP-22)
(2, 'R-000002', 3, 6, @ahora - INTERVAL 50 HOUR, @ahora - INTERVAL 50 HOUR + INTERVAL 48 HOUR, 'PENDIENTE', NULL, NULL, NULL),
-- Entregada: generó el préstamo 8 (CP-21)
(3, 'R-000003', 7, 4, @ahora - INTERVAL 5 HOUR,  @ahora - INTERVAL 5 HOUR  + INTERVAL 48 HOUR, 'ENTREGADA', 8, 1, @ahora - INTERVAL 1 HOUR),
-- Cancelada por el lector
(4, 'R-000004', 2, 3, @ahora - INTERVAL 3 DAY,   @ahora - INTERVAL 3 DAY   + INTERVAL 48 HOUR, 'CANCELADA', NULL, NULL, NULL);
