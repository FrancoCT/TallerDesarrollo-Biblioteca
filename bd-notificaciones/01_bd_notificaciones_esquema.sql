-- =====================================================================
--  Sistema de Biblioteca Universitaria - ms-notificaciones (puerto 8084)
--  Base de datos: bd_notificaciones   |   Motor: MySQL 8.0 (InnoDB)
--  Tabla: Notificacion (diccionario de datos 2.4, con 2 ajustes)
--
--  Ajustes respecto al informe (actualizar el diccionario de datos):
--  * PreCodigo pasa a NULL: los eventos RESERVA_REGISTRADA y RESERVA_VENCIDA
--    no tienen préstamo asociado.
--  * Se agrega ResNumero (CHAR(8), NULL): código de la reserva (R-000123)
--    para esos dos eventos.
--
--  Notas de diseño:
--  * NotEventoId UNIQUE = idempotencia (RNF09, CP-16): un evento repetido
--    no genera un segundo correo.
--  * Máximo 3 intentos de envío; si sigue fallando queda FALLIDO y el
--    mensaje pasa a la cola notificaciones.dlq (CP-17).
--  * UsuCodigo y PreCodigo son FK LÓGICAS (vienen en el evento).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 0. Crear la base (solo al ejecutarlo a mano). Si luego usas Flyway,
--    BORRA estas 3 líneas.
-- ---------------------------------------------------------------------
CREATE DATABASE IF NOT EXISTS bd_notificaciones
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE bd_notificaciones;

CREATE TABLE Notificacion (
  NotCodigo        INT           NOT NULL AUTO_INCREMENT,
  NotEventoId      CHAR(36)      NOT NULL COMMENT 'UUID del evento recibido (idempotencia)',
  UsuCodigo        INT           NOT NULL COMMENT 'FK lógica -> ms-usuarios (lector notificado)',
  PreCodigo        INT           NULL     COMMENT 'FK lógica -> ms-prestamos (eventos de préstamo)',
  ResNumero        CHAR(8)       NULL     COMMENT 'Código de reserva R-000123 (eventos de reserva)',
  NotTipo          VARCHAR(30)   NOT NULL,
  NotCorreo        VARCHAR(100)  NOT NULL COMMENT 'Correo de destino',
  NotAsunto        VARCHAR(150)  NOT NULL,
  NotMensaje       VARCHAR(500)  NOT NULL COMMENT 'Cuerpo del correo (texto)',
  NotEstado        VARCHAR(10)   NOT NULL DEFAULT 'PENDIENTE',
  NotIntentos      TINYINT       NOT NULL DEFAULT 0 COMMENT 'Intentos de envío realizados (0 a 3)',
  NotFechaCreacion DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Fecha en que se recibió el evento',
  NotFechaEnvio    DATETIME      NULL,

  CONSTRAINT pk_notificacion      PRIMARY KEY (NotCodigo),
  CONSTRAINT uk_not_evento_id     UNIQUE (NotEventoId),   -- CP-16: un evento = un correo

  CONSTRAINT ck_not_evento_id     CHECK (REGEXP_LIKE(NotEventoId,
                                         '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$', 'c')),
  CONSTRAINT ck_not_usuario       CHECK (UsuCodigo > 0),
  CONSTRAINT ck_not_tipo          CHECK (NotTipo IN ('PRESTAMO_REGISTRADO','PRESTAMO_POR_VENCER','DEVOLUCION_REGISTRADA',
                                                     'SANCION_GENERADA','RESERVA_REGISTRADA','RESERVA_VENCIDA')),
  -- Eventos de préstamo llevan PreCodigo; eventos de reserva llevan ResNumero
  CONSTRAINT ck_not_referencia    CHECK (
       (NotTipo IN ('PRESTAMO_REGISTRADO','PRESTAMO_POR_VENCER','DEVOLUCION_REGISTRADA','SANCION_GENERADA')
            AND PreCodigo IS NOT NULL AND ResNumero IS NULL)
    OR (NotTipo IN ('RESERVA_REGISTRADA','RESERVA_VENCIDA')
            AND ResNumero IS NOT NULL AND PreCodigo IS NULL)
  ),
  CONSTRAINT ck_not_res_numero    CHECK (ResNumero IS NULL OR REGEXP_LIKE(ResNumero, '^R-[0-9]{6}$', 'c')),
  CONSTRAINT ck_not_correo        CHECK (REGEXP_LIKE(NotCorreo, '^[^@[:space:]]+@[^@[:space:]]+[.][^@[:space:]]+$')),
  CONSTRAINT ck_not_asunto        CHECK (CHAR_LENGTH(TRIM(NotAsunto)) > 0),
  CONSTRAINT ck_not_mensaje       CHECK (CHAR_LENGTH(TRIM(NotMensaje)) > 0),
  CONSTRAINT ck_not_estado        CHECK (NotEstado IN ('PENDIENTE','ENVIADO','FALLIDO')),
  CONSTRAINT ck_not_intentos      CHECK (NotIntentos BETWEEN 0 AND 3),
  -- Coherencia: solo ENVIADO tiene fecha de envío; FALLIDO agotó los 3 intentos
  CONSTRAINT ck_not_coherencia    CHECK (
       (NotEstado = 'ENVIADO'   AND NotFechaEnvio IS NOT NULL AND NotIntentos BETWEEN 1 AND 3)
    OR (NotEstado = 'PENDIENTE' AND NotFechaEnvio IS NULL)
    OR (NotEstado = 'FALLIDO'   AND NotFechaEnvio IS NULL     AND NotIntentos = 3)
  )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Historial de notificaciones por correo (RF11)';

-- Historial de un lector (más recientes primero)
CREATE INDEX idx_not_usuario_fecha ON Notificacion (UsuCodigo, NotFechaCreacion);
-- Seguimiento por estado (pendientes / fallidas)
CREATE INDEX idx_not_estado_fecha  ON Notificacion (NotEstado, NotFechaCreacion);
