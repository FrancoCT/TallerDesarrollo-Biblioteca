-- =====================================================================
--  Rediseño (fase 3): registro por cuenta propia
--
--  PadronUniversitario: copia local del padrón del sistema académico de la UNU (alumnos matriculados y
--  docentes en actividad del periodo). En la vida real la universidad lo entrega cada ciclo; aquí se
--  simula con estos datos. Es el mismo principio de microservicios: ms-usuarios no consulta en vivo a otro
--  sistema, valida contra su propia copia.
--
--  Verificacion: código de 6 dígitos enviado al correo institucional (registro) o al correo de la cuenta
--  (recuperación de contraseña). Solo se guarda su hash BCrypt.
-- =====================================================================

CREATE TABLE IF NOT EXISTS PadronUniversitario (
  PadCodigoUniversitario CHAR(10)      NOT NULL,
  PadDni                 CHAR(8)       NOT NULL,
  PadNombres             VARCHAR(60)   NOT NULL,
  PadApellidos           VARCHAR(80)   NOT NULL,
  PadCorreoInstitucional VARCHAR(100)  NOT NULL,
  PadTipo                VARCHAR(15)   NOT NULL COMMENT 'ALUMNO o DOCENTE',
  PadVigente             TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = matriculado (alumno) o en actividad (docente)',
  PadPeriodo             CHAR(7)       NOT NULL COMMENT 'Periodo académico, ej. 2026-II',

  CONSTRAINT pk_padron           PRIMARY KEY (PadCodigoUniversitario),
  CONSTRAINT uk_pad_dni          UNIQUE (PadDni),
  CONSTRAINT uk_pad_correo       UNIQUE (PadCorreoInstitucional),
  CONSTRAINT ck_pad_codigo       CHECK (REGEXP_LIKE(PadCodigoUniversitario, '^[0-9]{10}$')),
  CONSTRAINT ck_pad_dni          CHECK (REGEXP_LIKE(PadDni, '^[0-9]{8}$')),
  CONSTRAINT ck_pad_tipo         CHECK (PadTipo IN ('ALUMNO','DOCENTE')),
  CONSTRAINT ck_pad_vigente      CHECK (PadVigente IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Padrón de alumnos y docentes de la UNU (copia del sistema académico)';

CREATE TABLE IF NOT EXISTS Verificacion (
  UsuCodigo        INT          NOT NULL,
  VerProposito     VARCHAR(12)  NOT NULL COMMENT 'REGISTRO o RECUPERACION',
  VerCodigoHash    CHAR(60)     NOT NULL COMMENT 'Hash BCrypt del código de 6 dígitos',
  VerExpira        DATETIME     NOT NULL,
  VerIntentos      TINYINT      NOT NULL DEFAULT 0 COMMENT 'Códigos incorrectos ingresados (máx. 5)',
  VerEnviado       DATETIME     NOT NULL COMMENT 'Último envío (para no reenviar antes de 60 s)',

  -- Un solo código pendiente por usuario: el de registro (cuenta sin verificar) o el de recuperación
  CONSTRAINT pk_verificacion     PRIMARY KEY (UsuCodigo),
  CONSTRAINT fk_ver_usuario      FOREIGN KEY (UsuCodigo) REFERENCES Usuario (UsuCodigo) ON DELETE CASCADE,
  CONSTRAINT ck_ver_proposito    CHECK (VerProposito IN ('REGISTRO','RECUPERACION')),
  CONSTRAINT ck_ver_hash         CHECK (VerCodigoHash LIKE '$2_$%'),
  CONSTRAINT ck_ver_intentos     CHECK (VerIntentos BETWEEN 0 AND 5)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Códigos de verificación de correo y de recuperación de contraseña';

-- Padrón de prueba (periodo 2026-II). Los 7 primeros ya tienen cuenta (bd-usuarios/02_datos_prueba.sql);
-- los demás son para probar el registro. INSERT IGNORE: se puede volver a ejecutar sin duplicar.
INSERT IGNORE INTO PadronUniversitario (PadCodigoUniversitario, PadDni, PadNombres, PadApellidos,
                                        PadCorreoInstitucional, PadTipo, PadVigente, PadPeriodo) VALUES
('2021000002', '70000002', 'Ana',    'Ríos',            'ana.rios@unu.edu.pe',      'ALUMNO',  1, '2026-II'),
('2020000003', '70000003', 'Luis',   'Paz',             'luis.paz@unu.edu.pe',      'DOCENTE', 1, '2026-II'),
('2021000004', '70000004', 'Carlos', 'Soto',            'carlos.soto@unu.edu.pe',   'ALUMNO',  1, '2026-II'),
('2021000005', '70000005', 'María',  'León',            'maria.leon@unu.edu.pe',    'ALUMNO',  1, '2026-II'),
('2021000006', '70000006', 'Jorge',  'Ruiz',            'jorge.ruiz@unu.edu.pe',    'ALUMNO',  1, '2026-II'),
('2020000007', '70000007', 'Elena',  'Cruz',            'elena.cruz@unu.edu.pe',    'DOCENTE', 1, '2026-II'),
('2021000008', '70000008', 'Pedro',  'Gómez',           'pedro.gomez@unu.edu.pe',   'ALUMNO',  1, '2026-II'),
-- Sin cuenta todavía: pueden registrarse
('2026000101', '71000101', 'Lucía',  'Mendoza Ruiz',    'lucia.mendoza@unu.edu.pe', 'ALUMNO',  1, '2026-II'),
('2026000102', '71000102', 'Diego',  'Flores Huamán',   'diego.flores@unu.edu.pe',  'ALUMNO',  1, '2026-II'),
('2019000103', '71000103', 'Carmen', 'Torres Vela',     'carmen.torres@unu.edu.pe', 'DOCENTE', 1, '2026-II'),
-- Figura en el padrón pero NO está matriculado este periodo: el registro se rechaza
('2018000104', '71000104', 'Hugo',   'Ramírez Salas',   'hugo.ramirez@unu.edu.pe',  'ALUMNO',  0, '2026-II');
