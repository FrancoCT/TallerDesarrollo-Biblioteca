-- Outbox de eventos (RNF09, CP-15): el evento se guarda en la misma transacción
-- que la operación de negocio y se envía a RabbitMQ después del commit.
CREATE TABLE EventoSalida (
  EvsCodigo        INT           NOT NULL AUTO_INCREMENT,
  EvsEventoId      CHAR(36)      NOT NULL COMMENT 'UUID del evento (idempotencia en ms-notificaciones)',
  EvsTipo          VARCHAR(30)   NOT NULL,
  EvsRoutingKey    VARCHAR(40)   NOT NULL,
  EvsPayload       VARCHAR(2000) NOT NULL COMMENT 'JSON del evento',
  EvsEstado        VARCHAR(10)   NOT NULL DEFAULT 'PENDIENTE',
  EvsIntentos      INT           NOT NULL DEFAULT 0,
  EvsFechaCreacion DATETIME      NOT NULL,
  EvsFechaEnvio    DATETIME      NULL,
  EvsUltimoError   VARCHAR(300)  NULL,

  CONSTRAINT pk_evento_salida       PRIMARY KEY (EvsCodigo),
  CONSTRAINT uk_evs_evento_id       UNIQUE (EvsEventoId),
  CONSTRAINT ck_evs_estado          CHECK (EvsEstado IN ('PENDIENTE','ENVIADO')),
  CONSTRAINT ck_evs_intentos        CHECK (EvsIntentos >= 0),
  CONSTRAINT ck_evs_envio           CHECK ((EvsEstado = 'ENVIADO' AND EvsFechaEnvio IS NOT NULL)
                                        OR (EvsEstado = 'PENDIENTE' AND EvsFechaEnvio IS NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Eventos pendientes o enviados a RabbitMQ';

CREATE INDEX idx_evs_estado_fecha ON EventoSalida (EvsEstado, EvsFechaCreacion);
