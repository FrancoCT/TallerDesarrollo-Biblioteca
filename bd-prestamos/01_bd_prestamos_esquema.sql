-- =====================================================================
--  Sistema de Biblioteca Universitaria - ms-prestamos (puerto 8083)
--  Base de datos: bd_prestamos   |   Motor: MySQL 8.0 (InnoDB)
--  Responsable: Cardenas Tang Franco Alonso
--  Tablas: Prestamo, Sancion, Reserva (según el diccionario de datos 2.4)
--          + Lector (copia local de ms-usuarios)
--
--  Notas de diseño:
--  * Patrón "base de datos por servicio": UsuCodigo, LibCodigo y
--    UsuCodigoBibliotecario son FK LÓGICAS (solo el id).
--  * Rediseño: los datos del lector salen de la tabla Lector, una COPIA
--    LOCAL que llenan los eventos usuario.* de ms-usuarios y el JWT.
--    ms-prestamos ya no llama a ms-usuarios.
--  * Las únicas FK físicas son internas: Sancion -> Prestamo y
--    Reserva -> Prestamo.
--  * Respeta EXACTAMENTE las mayúsculas de tablas y columnas (Prestamo,
--    PreCodigo...). En Docker/Linux MySQL distingue mayúsculas en los
--    nombres de tabla.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 0. Crear la base (solo al ejecutarlo a mano en Workbench).
--    Si luego usas Flyway, BORRA estas 3 líneas: Flyway ya se conecta
--    a bd_prestamos.
-- ---------------------------------------------------------------------
CREATE DATABASE IF NOT EXISTS bd_prestamos
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE bd_prestamos;

-- ---------------------------------------------------------------------
-- 1. Tabla Prestamo
-- ---------------------------------------------------------------------
CREATE TABLE Prestamo (
  PreCodigo              INT          NOT NULL AUTO_INCREMENT,
  UsuCodigo              INT          NOT NULL COMMENT 'FK lógica -> ms-usuarios (lector)',
  LibCodigo              INT          NOT NULL COMMENT 'FK lógica -> ms-libros',
  UsuCodigoBibliotecario INT          NOT NULL COMMENT 'FK lógica -> ms-usuarios (bibliotecario)',
  PreFechaPrestamo       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PreFechaVencimiento    DATE         NOT NULL COMMENT 'RN02: +7 días ALUMNO, +14 días DOCENTE',
  PreFechaDevolucion     DATETIME     NULL,
  PreDiasRetraso         SMALLINT     NOT NULL DEFAULT 0,
  PreEstado              VARCHAR(25)  NOT NULL DEFAULT 'ACTIVO',

  CONSTRAINT pk_prestamo PRIMARY KEY (PreCodigo),

  CONSTRAINT ck_pre_ids          CHECK (UsuCodigo > 0 AND LibCodigo > 0 AND UsuCodigoBibliotecario > 0),
  CONSTRAINT ck_pre_estado       CHECK (PreEstado IN ('ACTIVO','DEVUELTO','DEVUELTO_CON_RETRASO')),
  CONSTRAINT ck_pre_dias_retraso CHECK (PreDiasRetraso >= 0),
  -- RN02: el plazo solo puede ser 7 (alumno) o 14 (docente) días
  CONSTRAINT ck_pre_plazo        CHECK (DATEDIFF(PreFechaVencimiento, DATE(PreFechaPrestamo)) IN (7, 14)),
  CONSTRAINT ck_pre_fecha_dev    CHECK (PreFechaDevolucion IS NULL OR PreFechaDevolucion >= PreFechaPrestamo),
  -- Coherencia entre estado, fecha de devolución y días de retraso
  CONSTRAINT ck_pre_coherencia   CHECK (
       (PreEstado = 'ACTIVO'               AND PreFechaDevolucion IS NULL     AND PreDiasRetraso = 0)
    OR (PreEstado = 'DEVUELTO'             AND PreFechaDevolucion IS NOT NULL AND PreDiasRetraso = 0)
    OR (PreEstado = 'DEVUELTO_CON_RETRASO' AND PreFechaDevolucion IS NOT NULL AND PreDiasRetraso > 0)
  )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Préstamos a domicilio';

-- RN06: un lector no puede tener dos préstamos ACTIVOS del mismo libro.
-- Índice único funcional: para préstamos no activos las expresiones dan
-- NULL y MySQL no compara NULLs, así que el historial no choca.
-- También protege contra dos peticiones simultáneas (doble clic).
CREATE UNIQUE INDEX uk_pre_activo_lector_libro ON Prestamo (
  (CASE WHEN PreEstado = 'ACTIVO' THEN UsuCodigo END),
  (CASE WHEN PreEstado = 'ACTIVO' THEN LibCodigo END)
);

-- RN01 / RN04 / CU-03: préstamos de un lector por estado
CREATE INDEX idx_pre_usuario_estado     ON Prestamo (UsuCodigo, PreEstado);
-- CU-08 vencidos y tarea diaria 8:00 (prestamo.por-vencer)
CREATE INDEX idx_pre_estado_vencimiento ON Prestamo (PreEstado, PreFechaVencimiento);
-- CU-09 reporte de libros más prestados por rango de fechas
CREATE INDEX idx_pre_fecha_libro        ON Prestamo (PreFechaPrestamo, LibCodigo);

-- ---------------------------------------------------------------------
-- 2. Tabla Sancion
-- ---------------------------------------------------------------------
CREATE TABLE Sancion (
  SanCodigo      INT           NOT NULL AUTO_INCREMENT,
  PreCodigo      INT           NOT NULL COMMENT 'Préstamo que originó la sanción',
  UsuCodigo      INT           NOT NULL COMMENT 'FK lógica -> ms-usuarios (lector sancionado)',
  SanFechaInicio DATE          NOT NULL COMMENT 'Fecha de devolución',
  SanFechaFin    DATE          NOT NULL COMMENT 'Día en que vuelve a estar habilitado (RN07)',
  SanMotivo      VARCHAR(200)  NOT NULL,
  SanEstado      VARCHAR(10)   NOT NULL DEFAULT 'VIGENTE',

  CONSTRAINT pk_sancion          PRIMARY KEY (SanCodigo),
  CONSTRAINT uk_san_prestamo     UNIQUE (PreCodigo),   -- 1 préstamo => máx. 1 sanción
  CONSTRAINT fk_san_prestamo     FOREIGN KEY (PreCodigo) REFERENCES Prestamo (PreCodigo)
                                 ON UPDATE RESTRICT ON DELETE RESTRICT,

  CONSTRAINT ck_san_usuario      CHECK (UsuCodigo > 0),
  CONSTRAINT ck_san_fechas       CHECK (SanFechaFin > SanFechaInicio),
  CONSTRAINT ck_san_estado       CHECK (SanEstado IN ('VIGENTE','CUMPLIDA')),
  CONSTRAINT ck_san_motivo       CHECK (CHAR_LENGTH(TRIM(SanMotivo)) > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Suspensiones por devolución con retraso (RN07)';

-- RN05: ¿el lector tiene sanción vigente? (SanFechaFin > hoy)
CREATE INDEX idx_san_usuario_fin ON Sancion (UsuCodigo, SanFechaFin);

-- ---------------------------------------------------------------------
-- 3. Tabla Reserva
-- ---------------------------------------------------------------------
CREATE TABLE Reserva (
  ResCodigo              INT          NOT NULL AUTO_INCREMENT,
  ResNumero              CHAR(8)      NOT NULL COMMENT 'Código visible para el lector, ej. R-000123',
  UsuCodigo              INT          NOT NULL COMMENT 'FK lógica -> ms-usuarios (lector)',
  LibCodigo              INT          NOT NULL COMMENT 'FK lógica -> ms-libros',
  ResFechaReserva        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  ResFechaLimite         DATETIME     NOT NULL COMMENT 'ResFechaReserva + 48 horas (RN09)',
  ResEstado              VARCHAR(12)  NOT NULL DEFAULT 'PENDIENTE',
  PreCodigo              INT          NULL     COMMENT 'Préstamo generado en la entrega (RN10)',
  UsuCodigoBibliotecario INT          NULL     COMMENT 'FK lógica -> bibliotecario que entregó',
  ResFechaEntrega        DATETIME     NULL,

  CONSTRAINT pk_reserva          PRIMARY KEY (ResCodigo),
  CONSTRAINT uk_res_numero       UNIQUE (ResNumero),
  CONSTRAINT uk_res_prestamo     UNIQUE (PreCodigo),   -- 1 reserva => máx. 1 préstamo
  CONSTRAINT fk_res_prestamo     FOREIGN KEY (PreCodigo) REFERENCES Prestamo (PreCodigo)
                                 ON UPDATE RESTRICT ON DELETE RESTRICT,

  CONSTRAINT ck_res_ids          CHECK (UsuCodigo > 0 AND LibCodigo > 0),
  CONSTRAINT ck_res_numero       CHECK (REGEXP_LIKE(ResNumero, '^R-[0-9]{6}$', 'c')),
  CONSTRAINT ck_res_estado       CHECK (ResEstado IN ('PENDIENTE','ENTREGADA','CANCELADA','VENCIDA')),
  -- RN09: el plazo de recojo es exactamente 48 horas
  CONSTRAINT ck_res_plazo        CHECK (ResFechaLimite = ResFechaReserva + INTERVAL 48 HOUR),
  -- RN10: solo una reserva ENTREGADA tiene préstamo, bibliotecario y fecha de entrega
  CONSTRAINT ck_res_coherencia   CHECK (
       (ResEstado =  'ENTREGADA' AND PreCodigo IS NOT NULL AND UsuCodigoBibliotecario IS NOT NULL AND ResFechaEntrega IS NOT NULL)
    OR (ResEstado <> 'ENTREGADA' AND PreCodigo IS NULL     AND UsuCodigoBibliotecario IS NULL     AND ResFechaEntrega IS NULL)
  ),
  CONSTRAINT ck_res_fecha_entrega CHECK (ResFechaEntrega IS NULL
                                         OR ResFechaEntrega BETWEEN ResFechaReserva AND ResFechaLimite)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Reservas en línea con recojo en 48 horas';

-- RN06: un lector no puede tener dos reservas PENDIENTES del mismo libro
CREATE UNIQUE INDEX uk_res_pendiente_lector_libro ON Reserva (
  (CASE WHEN ResEstado = 'PENDIENTE' THEN UsuCodigo END),
  (CASE WHEN ResEstado = 'PENDIENTE' THEN LibCodigo END)
);

-- Tarea cada hora: reservas PENDIENTES cuyo plazo pasó
CREATE INDEX idx_res_estado_limite  ON Reserva (ResEstado, ResFechaLimite);
-- RN01 (las pendientes cuentan en el límite) y "Mis reservas"
CREATE INDEX idx_res_usuario_estado ON Reserva (UsuCodigo, ResEstado);

-- ---------------------------------------------------------------------
-- 4. Tabla Lector (copia local de ms-usuarios; mismo DDL que V3__lector.sql)
-- ---------------------------------------------------------------------
CREATE TABLE Lector (
  UsuCodigo              INT           NOT NULL COMMENT 'Mismo id que en ms-usuarios',
  LecCodigoUniversitario CHAR(10)      NOT NULL,
  LecDni                 CHAR(8)       NULL     COMMENT 'Llega solo por evento; el JWT no lo trae',
  LecNombres             VARCHAR(60)   NOT NULL,
  LecApellidos           VARCHAR(80)   NOT NULL,
  LecCorreo              VARCHAR(100)  NOT NULL,
  LecTipo                VARCHAR(15)   NOT NULL COMMENT 'ALUMNO, DOCENTE o BIBLIOTECARIO',
  LecActivo              TINYINT       NOT NULL DEFAULT 1,
  LecActualizadoEn       DATETIME      NOT NULL COMMENT 'Fecha del último evento o token aplicado',

  CONSTRAINT pk_lector        PRIMARY KEY (UsuCodigo),
  CONSTRAINT ck_lec_tipo      CHECK (LecTipo IN ('ALUMNO','DOCENTE','BIBLIOTECARIO')),
  CONSTRAINT ck_lec_activo    CHECK (LecActivo IN (0, 1)),
  -- Préstamo en mostrador: el bibliotecario busca al lector por su código universitario
  INDEX idx_lec_codigo_univ (LecCodigoUniversitario)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Copia local de los usuarios de ms-usuarios';
