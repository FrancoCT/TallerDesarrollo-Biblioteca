-- Copia local de los usuarios (rediseño: ms-prestamos ya no llama a ms-usuarios).
-- La llenan los eventos usuario.* y el JWT de cada petición.
-- IF NOT EXISTS: en Docker la tabla ya viene creada por bd-prestamos/01_bd_prestamos_esquema.sql
CREATE TABLE IF NOT EXISTS Lector (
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
