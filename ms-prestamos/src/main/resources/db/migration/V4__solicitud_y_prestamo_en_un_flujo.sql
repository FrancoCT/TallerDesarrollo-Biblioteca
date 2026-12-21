-- =====================================================================
--  Rediseño, fase 4: reserva y préstamo son un solo flujo de autoservicio
--
--   lector solicita en el portal      SOLICITADO  (ejemplar apartado 48 h, código de recojo R-000123)
--     ├─ recoge en el mostrador  ──►  ACTIVO      (el bibliotecario verifica código + documento)
--     │    └─ devuelve           ──►  DEVUELTO / DEVUELTO_CON_RETRASO
--     ├─ cancela                 ──►  CANCELADO
--     └─ no recoge en 48 h       ──►  EXPIRADO
--
--  La tabla Reserva se integra en Prestamo y se elimina. Ya no existe el préstamo directo en
--  mostrador: todo préstamo empieza con la solicitud del lector.
--  Los préstamos antiguos hechos en el mostrador quedan sin código de recojo (NULL).
-- =====================================================================

-- 1. Quitar las reglas que dependen de las columnas que cambian
ALTER TABLE Prestamo DROP CHECK ck_pre_ids;
ALTER TABLE Prestamo DROP CHECK ck_pre_estado;
ALTER TABLE Prestamo DROP CHECK ck_pre_plazo;
ALTER TABLE Prestamo DROP CHECK ck_pre_fecha_dev;
ALTER TABLE Prestamo DROP CHECK ck_pre_coherencia;
DROP INDEX uk_pre_activo_lector_libro ON Prestamo;

-- 2. Columnas nuevas; la entrega (fecha de préstamo, vencimiento, bibliotecario) ahora es opcional
ALTER TABLE Prestamo
  ADD COLUMN PreCodigoRecojo      CHAR(8)  NULL COMMENT 'Código que presenta el lector al recoger, ej. R-000123' AFTER PreCodigo,
  ADD COLUMN PreFechaSolicitud    DATETIME NULL COMMENT 'Cuándo lo pidió el lector' AFTER UsuCodigoBibliotecario,
  ADD COLUMN PreFechaLimiteRecojo DATETIME NULL COMMENT 'PreFechaSolicitud + 48 horas (RN09)' AFTER PreFechaSolicitud,
  MODIFY COLUMN UsuCodigoBibliotecario INT  NULL COMMENT 'FK lógica -> bibliotecario que entregó el libro',
  MODIFY COLUMN PreFechaPrestamo       DATETIME NULL COMMENT 'Entrega del libro en el mostrador',
  MODIFY COLUMN PreFechaVencimiento    DATE NULL COMMENT 'RN02: entrega + 7 días ALUMNO, + 14 días DOCENTE',
  MODIFY COLUMN PreEstado              VARCHAR(25) NOT NULL DEFAULT 'SOLICITADO';

-- 3. Datos: los préstamos antiguos se "solicitaron" en el mismo momento en que se entregaron
UPDATE Prestamo SET PreFechaSolicitud = PreFechaPrestamo;

-- Reservas ya entregadas: su préstamo hereda el código y las fechas de la reserva
UPDATE Prestamo p JOIN Reserva r ON r.PreCodigo = p.PreCodigo
   SET p.PreCodigoRecojo = r.ResNumero,
       p.PreFechaSolicitud = r.ResFechaReserva,
       p.PreFechaLimiteRecojo = r.ResFechaLimite;

-- Reservas que no llegaron a entregarse: pasan a ser solicitudes
INSERT INTO Prestamo (PreCodigoRecojo, UsuCodigo, LibCodigo, PreFechaSolicitud, PreFechaLimiteRecojo, PreEstado, PreDiasRetraso)
SELECT ResNumero, UsuCodigo, LibCodigo, ResFechaReserva, ResFechaLimite,
       CASE ResEstado WHEN 'PENDIENTE' THEN 'SOLICITADO' WHEN 'CANCELADA' THEN 'CANCELADO' ELSE 'EXPIRADO' END, 0
  FROM Reserva
 WHERE ResEstado <> 'ENTREGADA'
 ORDER BY ResCodigo;

DROP TABLE Reserva;

ALTER TABLE Prestamo MODIFY COLUMN PreFechaSolicitud DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- 4. Reglas del nuevo flujo
ALTER TABLE Prestamo
  ADD CONSTRAINT uk_pre_codigo_recojo UNIQUE (PreCodigoRecojo),
  ADD CONSTRAINT ck_pre_ids           CHECK (UsuCodigo > 0 AND LibCodigo > 0
                                             AND (UsuCodigoBibliotecario IS NULL OR UsuCodigoBibliotecario > 0)),
  ADD CONSTRAINT ck_pre_estado        CHECK (PreEstado IN ('SOLICITADO','ACTIVO','DEVUELTO','DEVUELTO_CON_RETRASO',
                                                           'CANCELADO','EXPIRADO')),
  ADD CONSTRAINT ck_pre_codigo_recojo CHECK (PreCodigoRecojo IS NULL OR REGEXP_LIKE(PreCodigoRecojo, '^R-[0-9]{6}$', 'c')),
  -- RN09: el plazo de recojo es exactamente 48 horas
  ADD CONSTRAINT ck_pre_plazo_recojo  CHECK (PreFechaLimiteRecojo IS NULL
                                             OR PreFechaLimiteRecojo = PreFechaSolicitud + INTERVAL 48 HOUR),
  -- RN02: el plazo de devolución solo puede ser 7 (alumno) o 14 (docente) días desde la entrega
  ADD CONSTRAINT ck_pre_plazo         CHECK (PreFechaVencimiento IS NULL
                                             OR DATEDIFF(PreFechaVencimiento, DATE(PreFechaPrestamo)) IN (7, 14)),
  ADD CONSTRAINT ck_pre_fecha_entrega CHECK (PreFechaPrestamo IS NULL OR PreFechaPrestamo >= PreFechaSolicitud),
  ADD CONSTRAINT ck_pre_fecha_dev     CHECK (PreFechaDevolucion IS NULL OR PreFechaDevolucion >= PreFechaPrestamo),
  -- Coherencia: qué datos tiene cada estado
  ADD CONSTRAINT ck_pre_coherencia    CHECK (
       (PreEstado IN ('SOLICITADO','CANCELADO','EXPIRADO')
            AND PreCodigoRecojo IS NOT NULL AND PreFechaLimiteRecojo IS NOT NULL
            AND PreFechaPrestamo IS NULL AND PreFechaVencimiento IS NULL AND UsuCodigoBibliotecario IS NULL
            AND PreFechaDevolucion IS NULL AND PreDiasRetraso = 0)
    OR (PreEstado IN ('ACTIVO','DEVUELTO','DEVUELTO_CON_RETRASO')
            AND PreFechaPrestamo IS NOT NULL AND PreFechaVencimiento IS NOT NULL AND UsuCodigoBibliotecario IS NOT NULL
            AND (   (PreEstado = 'ACTIVO'               AND PreFechaDevolucion IS NULL     AND PreDiasRetraso = 0)
                 OR (PreEstado = 'DEVUELTO'             AND PreFechaDevolucion IS NOT NULL AND PreDiasRetraso = 0)
                 OR (PreEstado = 'DEVUELTO_CON_RETRASO' AND PreFechaDevolucion IS NOT NULL AND PreDiasRetraso > 0)))
  );

-- RN06: un lector no puede tener dos solicitudes/préstamos EN CURSO del mismo libro
-- (también protege contra el doble clic)
CREATE UNIQUE INDEX uk_pre_en_curso_lector_libro ON Prestamo (
  (CASE WHEN PreEstado IN ('SOLICITADO','ACTIVO') THEN UsuCodigo END),
  (CASE WHEN PreEstado IN ('SOLICITADO','ACTIVO') THEN LibCodigo END)
);

-- Tarea cada hora (RN09): solicitudes cuyo plazo de recojo pasó
CREATE INDEX idx_pre_estado_limite_recojo ON Prestamo (PreEstado, PreFechaLimiteRecojo);
