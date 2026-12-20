-- =====================================================================
--  bd_notificaciones - DATOS DE PRUEBA (solo desarrollo)
--  Historial mínimo para probar consultas e idempotencia.
--  Los UsuCodigo/PreCodigo/ResNumero coinciden con bd_usuarios y bd_prestamos.
--
--   NotCodigo  Tipo                 Usuario  Referencia  Estado    Para probar
--   ---------  -------------------  -------  ----------  --------  ---------------------------
--   1          PRESTAMO_REGISTRADO  2        Pre 1       ENVIADO   historial del lector 2
--   2          RESERVA_REGISTRADA   2        R-000001    ENVIADO   evento de reserva (sin PreCodigo)
--   3          SANCION_GENERADA     6        Pre 6       FALLIDO   3 intentos agotados (CP-17)
--   4          PRESTAMO_POR_VENCER  4        Pre 4       PENDIENTE pendiente de envío
--
--  El eventoId del registro 1 sirve para probar CP-16 (evento duplicado).
-- =====================================================================
USE bd_notificaciones;

INSERT INTO Notificacion (NotCodigo, NotEventoId, UsuCodigo, PreCodigo, ResNumero, NotTipo, NotCorreo,
                          NotAsunto, NotMensaje, NotEstado, NotIntentos, NotFechaCreacion, NotFechaEnvio) VALUES
(1, '11111111-1111-4111-8111-111111111111', 2, 1, NULL, 'PRESTAMO_REGISTRADO', 'ana.rios@gmail.com',
 'Comprobante de préstamo N.º 1',
 'Hola Ana Ríos: registraste el préstamo de "Ingeniería del software". Devuélvelo a más tardar en la fecha indicada.',
 'ENVIADO', 1, NOW() - INTERVAL 2 DAY, NOW() - INTERVAL 2 DAY),
(2, '22222222-2222-4222-8222-222222222222', 2, NULL, 'R-000001', 'RESERVA_REGISTRADA', 'ana.rios@gmail.com',
 'Reserva R-000001 registrada',
 'Hola Ana Ríos: reservaste "Domain-Driven Design". Recógelo en la biblioteca con tu carné o DNI antes de la fecha límite.',
 'ENVIADO', 1, NOW() - INTERVAL 2 HOUR, NOW() - INTERVAL 2 HOUR),
(3, '33333333-3333-4333-8333-333333333333', 6, 6, NULL, 'SANCION_GENERADA', 'jorge.ruiz@gmail.com',
 'Aviso de sanción',
 'Hola Jorge Ruiz: devolviste "Design Patterns" con 1 día de retraso. No podrás recibir préstamos hasta la fecha indicada.',
 'FALLIDO', 3, NOW() - INTERVAL 1 HOUR, NULL),
(4, '44444444-4444-4444-8444-444444444444', 4, 4, NULL, 'PRESTAMO_POR_VENCER', 'carlos.soto@gmail.com',
 'Tu préstamo vence mañana',
 'Hola Carlos Soto: el préstamo de "Design Patterns" vence mañana. Devuélvelo a tiempo para evitar una sanción.',
 'PENDIENTE', 0, NOW() - INTERVAL 10 MINUTE, NULL);
