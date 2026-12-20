-- =====================================================================
--  Sistema de Biblioteca Universitaria - ms-usuarios (puerto 8081)
--  Base de datos: bd_usuarios   |   Motor: MySQL 8.0 (InnoDB)
--  Responsable: Vasquez Arbildo Bianca Arlett
--  Tabla: Usuario (según el diccionario de datos 2.4)
--
--  Notas de diseño:
--  * Base de datos propia (RNF06): ningún otro servicio accede a ella.
--  * La contraseña se guarda SOLO como hash BCrypt (RNF05); un CHECK
--    impide guardar una contraseña en texto plano por error.
--  * La collation utf8mb4_0900_ai_ci hace que el UNIQUE del correo no
--    distinga mayúsculas: Ana@Gmail.com y ana@gmail.com son el mismo correo.
--  * Respeta EXACTAMENTE las mayúsculas de tabla y columnas (Usuario,
--    UsuCodigo...). En Docker/Linux MySQL distingue mayúsculas.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 0. Crear la base (solo al ejecutarlo a mano). Si luego usas Flyway,
--    BORRA estas 3 líneas.
-- ---------------------------------------------------------------------
CREATE DATABASE IF NOT EXISTS bd_usuarios
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE bd_usuarios;

-- ---------------------------------------------------------------------
-- 1. Tabla Usuario
-- ---------------------------------------------------------------------
CREATE TABLE Usuario (
  UsuCodigo              INT           NOT NULL AUTO_INCREMENT,
  UsuCodigoUniversitario CHAR(10)      NOT NULL COMMENT 'Código universitario o de personal: 10 dígitos',
  UsuDni                 CHAR(8)       NOT NULL COMMENT 'DNI: 8 dígitos',
  UsuNombres             VARCHAR(60)   NOT NULL,
  UsuApellidos           VARCHAR(80)   NOT NULL,
  UsuCorreo              VARCHAR(100)  NOT NULL COMMENT 'Cualquier dominio (personal o institucional)',
  UsuPassword            VARCHAR(100)  NOT NULL COMMENT 'Hash BCrypt (nunca texto plano)',
  UsuTipo                VARCHAR(15)   NOT NULL COMMENT 'ALUMNO, DOCENTE o BIBLIOTECARIO',
  UsuEstado              TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = activo, 0 = inactivo',
  UsuDebeCambiarPassword TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = debe cambiar la contraseña inicial',
  UsuIntentosFallidos    TINYINT       NOT NULL DEFAULT 0 COMMENT 'Intentos fallidos consecutivos (0 a 5)',
  UsuBloqueadoHasta      DATETIME      NULL     COMMENT 'Bloqueo de 15 minutos tras 5 intentos fallidos',
  UsuFechaRegistro       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,

  CONSTRAINT pk_usuario              PRIMARY KEY (UsuCodigo),
  CONSTRAINT uk_usu_codigo_univ      UNIQUE (UsuCodigoUniversitario),
  CONSTRAINT uk_usu_dni              UNIQUE (UsuDni),
  CONSTRAINT uk_usu_correo           UNIQUE (UsuCorreo),

  -- Matriz de validaciones (RNF03)
  CONSTRAINT ck_usu_codigo_univ      CHECK (REGEXP_LIKE(UsuCodigoUniversitario, '^[0-9]{10}$')),
  CONSTRAINT ck_usu_dni              CHECK (REGEXP_LIKE(UsuDni, '^[0-9]{8}$')),
  CONSTRAINT ck_usu_nombres          CHECK (CHAR_LENGTH(TRIM(UsuNombres)) BETWEEN 2 AND 60
                                            AND REGEXP_LIKE(UsuNombres, '^[[:alpha:] ]+$')),
  CONSTRAINT ck_usu_apellidos        CHECK (CHAR_LENGTH(TRIM(UsuApellidos)) BETWEEN 2 AND 80
                                            AND REGEXP_LIKE(UsuApellidos, '^[[:alpha:] ]+$')),
  CONSTRAINT ck_usu_correo           CHECK (REGEXP_LIKE(UsuCorreo, '^[^@[:space:]]+@[^@[:space:]]+[.][^@[:space:]]+$')),
  CONSTRAINT ck_usu_password_bcrypt  CHECK (CHAR_LENGTH(UsuPassword) = 60 AND UsuPassword LIKE '$2_$%'),
  CONSTRAINT ck_usu_tipo             CHECK (UsuTipo IN ('ALUMNO','DOCENTE','BIBLIOTECARIO')),
  CONSTRAINT ck_usu_estado           CHECK (UsuEstado IN (0, 1)),
  CONSTRAINT ck_usu_debe_cambiar     CHECK (UsuDebeCambiarPassword IN (0, 1)),
  CONSTRAINT ck_usu_intentos         CHECK (UsuIntentosFallidos BETWEEN 0 AND 5)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Lectores (alumnos y docentes) y bibliotecarios';

-- Listado por tipo (GET /api/usuarios?tipo=)
CREATE INDEX idx_usu_tipo_estado ON Usuario (UsuTipo, UsuEstado);
-- Búsqueda por apellidos y nombres (GET /api/usuarios?q=)
CREATE INDEX idx_usu_apellidos_nombres ON Usuario (UsuApellidos, UsuNombres);
