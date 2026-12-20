-- =====================================================================
--  Rediseño (fase 3): el padrón se separa según su fuente real
--
--  PadronAlumno:   viene del sistema académico (matrícula del periodo).
--  PadronPersonal: viene de RR.HH. (docentes, bibliotecarios y administrativos en actividad).
--
--  Quién crea su cuenta:
--   * alumnos matriculados y docentes en actividad: ellos mismos (/api/auth/registro);
--   * bibliotecarios: otro bibliotecario los da de alta y ellos crean su contraseña con el
--     código que llega a su correo institucional (propósito ACTIVACION).
-- =====================================================================

CREATE TABLE IF NOT EXISTS PadronAlumno (
  PalCodigoUniversitario CHAR(10)      NOT NULL,
  PalDni                 CHAR(8)       NOT NULL,
  PalNombres             VARCHAR(60)   NOT NULL,
  PalApellidos           VARCHAR(80)   NOT NULL,
  PalCorreoInstitucional VARCHAR(100)  NOT NULL,
  PalPeriodo             CHAR(7)       NOT NULL COMMENT 'Periodo académico, ej. 2026-II',
  PalMatriculado         TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = matriculado en el periodo',

  CONSTRAINT pk_padron_alumno    PRIMARY KEY (PalCodigoUniversitario),
  CONSTRAINT uk_pal_dni          UNIQUE (PalDni),
  CONSTRAINT uk_pal_correo       UNIQUE (PalCorreoInstitucional),
  CONSTRAINT ck_pal_codigo       CHECK (REGEXP_LIKE(PalCodigoUniversitario, '^[0-9]{10}$')),
  CONSTRAINT ck_pal_dni          CHECK (REGEXP_LIKE(PalDni, '^[0-9]{8}$')),
  CONSTRAINT ck_pal_matriculado  CHECK (PalMatriculado IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Padrón de alumnos de la UNU (copia del sistema académico)';

CREATE TABLE IF NOT EXISTS PadronPersonal (
  PpeCodigo              CHAR(10)      NOT NULL COMMENT 'Mismo formato que el código universitario',
  PpeDni                 CHAR(8)       NOT NULL,
  PpeNombres             VARCHAR(60)   NOT NULL,
  PpeApellidos           VARCHAR(80)   NOT NULL,
  PpeCorreoInstitucional VARCHAR(100)  NOT NULL,
  PpeCargo               VARCHAR(15)   NOT NULL COMMENT 'DOCENTE, BIBLIOTECARIO o ADMINISTRATIVO',
  PpeEnActividad         TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = labora actualmente en la UNU',

  CONSTRAINT pk_padron_personal  PRIMARY KEY (PpeCodigo),
  CONSTRAINT uk_ppe_dni          UNIQUE (PpeDni),
  CONSTRAINT uk_ppe_correo       UNIQUE (PpeCorreoInstitucional),
  CONSTRAINT ck_ppe_codigo       CHECK (REGEXP_LIKE(PpeCodigo, '^[0-9]{10}$')),
  CONSTRAINT ck_ppe_dni          CHECK (REGEXP_LIKE(PpeDni, '^[0-9]{8}$')),
  CONSTRAINT ck_ppe_cargo        CHECK (PpeCargo IN ('DOCENTE','BIBLIOTECARIO','ADMINISTRATIVO')),
  CONSTRAINT ck_ppe_actividad    CHECK (PpeEnActividad IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Padrón del personal de la UNU (copia de RR.HH.)';

-- Se copian los datos del padrón único de V2 y se elimina
INSERT IGNORE INTO PadronAlumno
SELECT PadCodigoUniversitario, PadDni, PadNombres, PadApellidos, PadCorreoInstitucional, PadPeriodo, PadVigente
  FROM PadronUniversitario WHERE PadTipo = 'ALUMNO';
INSERT IGNORE INTO PadronPersonal
SELECT PadCodigoUniversitario, PadDni, PadNombres, PadApellidos, PadCorreoInstitucional, 'DOCENTE', PadVigente
  FROM PadronUniversitario WHERE PadTipo = 'DOCENTE';
DROP TABLE IF EXISTS PadronUniversitario;

-- Personal de prueba
INSERT IGNORE INTO PadronPersonal (PpeCodigo, PpeDni, PpeNombres, PpeApellidos, PpeCorreoInstitucional, PpeCargo, PpeEnActividad) VALUES
('2010000001', '70000001', 'Rosa',  'Vela',          'rosa.vela@unu.edu.pe',    'BIBLIOTECARIO',  1),  -- ya tiene cuenta (semilla)
('2015000105', '71000105', 'Marco', 'Quispe Lazo',   'marco.quispe@unu.edu.pe', 'BIBLIOTECARIO',  1),  -- para darlo de alta
('2016000106', '71000106', 'Julia', 'Paredes Ramos', 'julia.paredes@unu.edu.pe','ADMINISTRATIVO', 1),  -- no es lector ni bibliotecario
('2012000107', '71000107', 'Raúl',  'Ching Soto',    'raul.ching@unu.edu.pe',   'DOCENTE',        0);  -- docente que ya no labora

-- Nuevo propósito: un bibliotecario dio de alta la cuenta y su dueño crea la contraseña con el código
ALTER TABLE Verificacion DROP CHECK ck_ver_proposito;
ALTER TABLE Verificacion ADD CONSTRAINT ck_ver_proposito CHECK (VerProposito IN ('REGISTRO','RECUPERACION','ACTIVACION'));
