-- =====================================================================
--  bd_notificaciones - CONSULTAS DEL SERVICIO + PRUEBAS DE VALIDACIÓN
--  Ejecuta después de 01 y 02.
-- =====================================================================
USE bd_notificaciones;

-- =====================================================================
-- PARTE A. Consultas
-- =====================================================================

-- CP-16 Idempotencia: ¿este eventoId ya se procesó? (1 = descartar)
SELECT EXISTS (SELECT 1 FROM Notificacion WHERE NotEventoId = '11111111-1111-4111-8111-111111111111') AS ya_procesado;
SELECT EXISTS (SELECT 1 FROM Notificacion WHERE NotEventoId = '99999999-9999-4999-8999-999999999999') AS ya_procesado_nuevo;

-- Historial de notificaciones de un lector
SELECT NotCodigo, NotTipo, NotAsunto, NotEstado, NotFechaCreacion, NotFechaEnvio
FROM Notificacion WHERE UsuCodigo = 2 ORDER BY NotFechaCreacion DESC;

-- Seguimiento: pendientes y fallidas
SELECT NotEstado, COUNT(*) AS cantidad FROM Notificacion GROUP BY NotEstado ORDER BY NotEstado;

-- Flujo de un envío: PENDIENTE -> intento 1 -> ENVIADO
UPDATE Notificacion SET NotIntentos = NotIntentos + 1 WHERE NotCodigo = 4;
UPDATE Notificacion SET NotEstado = 'ENVIADO', NotFechaEnvio = NOW() WHERE NotCodigo = 4;
SELECT NotCodigo, NotEstado, NotIntentos, NotFechaEnvio IS NOT NULL AS tiene_fecha_envio FROM Notificacion WHERE NotCodigo = 4;
-- Volver al estado inicial de los datos de prueba
UPDATE Notificacion SET NotEstado = 'PENDIENTE', NotFechaEnvio = NULL, NotIntentos = 0 WHERE NotCodigo = 4;


-- =====================================================================
-- PARTE B. Pruebas de restricciones: CADA UNA DEBE DAR ERROR.
-- =====================================================================

-- B1. CP-16: mismo eventoId dos veces -> uk_not_evento_id
INSERT INTO Notificacion (NotEventoId, UsuCodigo, PreCodigo, NotTipo, NotCorreo, NotAsunto, NotMensaje)
VALUES ('11111111-1111-4111-8111-111111111111', 2, 1, 'PRESTAMO_REGISTRADO', 'ana.rios@gmail.com', 'Duplicado', 'Duplicado');

-- B2. eventoId que no es UUID -> ck_not_evento_id
INSERT INTO Notificacion (NotEventoId, UsuCodigo, PreCodigo, NotTipo, NotCorreo, NotAsunto, NotMensaje)
VALUES ('no-es-un-uuid-no-es-un-uuid-no-es-u', 2, 1, 'PRESTAMO_REGISTRADO', 'ana.rios@gmail.com', 'X', 'X');

-- B3. Tipo de evento desconocido -> ck_not_tipo (o ck_not_referencia; MySQL informa la primera que revisa)
INSERT INTO Notificacion (NotEventoId, UsuCodigo, PreCodigo, NotTipo, NotCorreo, NotAsunto, NotMensaje)
VALUES ('55555555-5555-4555-8555-555555555555', 2, 1, 'PRESTAMO_RENOVADO', 'ana.rios@gmail.com', 'X', 'X');

-- B4. Evento de préstamo sin PreCodigo -> ck_not_referencia
INSERT INTO Notificacion (NotEventoId, UsuCodigo, NotTipo, NotCorreo, NotAsunto, NotMensaje)
VALUES ('66666666-6666-4666-8666-666666666666', 2, 'PRESTAMO_REGISTRADO', 'ana.rios@gmail.com', 'X', 'X');

-- B5. Evento de reserva sin ResNumero -> ck_not_referencia
INSERT INTO Notificacion (NotEventoId, UsuCodigo, NotTipo, NotCorreo, NotAsunto, NotMensaje)
VALUES ('77777777-7777-4777-8777-777777777777', 2, 'RESERVA_VENCIDA', 'ana.rios@gmail.com', 'X', 'X');

-- B6. Correo con formato inválido -> ck_not_correo
INSERT INTO Notificacion (NotEventoId, UsuCodigo, PreCodigo, NotTipo, NotCorreo, NotAsunto, NotMensaje)
VALUES ('88888888-8888-4888-8888-888888888888', 2, 1, 'PRESTAMO_REGISTRADO', 'ana.gmail.com', 'X', 'X');

-- B7. Más de 3 intentos -> ck_not_intentos
UPDATE Notificacion SET NotIntentos = 4 WHERE NotCodigo = 4;

-- B8. ENVIADO sin fecha de envío -> ck_not_coherencia
UPDATE Notificacion SET NotEstado = 'ENVIADO', NotIntentos = 1 WHERE NotCodigo = 4;

-- B9. FALLIDO sin haber agotado los 3 intentos -> ck_not_coherencia
UPDATE Notificacion SET NotEstado = 'FALLIDO', NotIntentos = 1 WHERE NotCodigo = 4;

-- B10. Estado inexistente -> ck_not_estado (o ck_not_coherencia)
UPDATE Notificacion SET NotEstado = 'LEIDO' WHERE NotCodigo = 4;
