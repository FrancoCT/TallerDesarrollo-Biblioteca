-- =====================================================================
--  Sistema de Biblioteca Universitaria - ms-libros (puerto 8082)
--  Base de datos: bd_libros   |   Motor: MySQL 8.0 (InnoDB)
--  Responsable: Ramirez Navarro Pablo Felipe
--  Tablas: Categoria, Libro (según el diccionario de datos 2.4)
--
--  Notas de diseño:
--  * Base de datos propia (RNF06): ningún otro servicio accede a ella.
--    ms-prestamos consulta libros y descuenta/repone stock por la API REST.
--  * El dígito verificador del ISBN-13 se valida también en la BD (CP-08).
--  * El stock disponible nunca baja de 0 ni supera el total (RN03): lo
--    garantiza un CHECK y el UPDATE condicional del servicio (CP-13).
--  * El año máximo (año actual) lo valida el servicio: un CHECK de MySQL no
--    puede usar CURDATE(); aquí se limita a un rango razonable.
--  * Respeta EXACTAMENTE las mayúsculas de tablas y columnas.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 0. Crear la base (solo al ejecutarlo a mano). Si luego usas Flyway,
--    BORRA estas 3 líneas.
-- ---------------------------------------------------------------------
CREATE DATABASE IF NOT EXISTS bd_libros
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE bd_libros;

-- ---------------------------------------------------------------------
-- 1. Tabla Categoria
-- ---------------------------------------------------------------------
CREATE TABLE Categoria (
  CatCodigo      INT           NOT NULL AUTO_INCREMENT,
  CatNombre      VARCHAR(50)   NOT NULL COMMENT 'Ej. Ingeniería de Software',
  CatDescripcion VARCHAR(200)  NULL,
  CatEstado      TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = activa, 0 = inactiva',

  CONSTRAINT pk_categoria        PRIMARY KEY (CatCodigo),
  CONSTRAINT uk_cat_nombre       UNIQUE (CatNombre),   -- sin distinguir mayúsculas ni tildes
  CONSTRAINT ck_cat_nombre       CHECK (CHAR_LENGTH(TRIM(CatNombre)) >= 3),
  CONSTRAINT ck_cat_estado       CHECK (CatEstado IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Categorías del catálogo';

-- ---------------------------------------------------------------------
-- 2. Tabla Libro
-- ---------------------------------------------------------------------
CREATE TABLE Libro (
  LibCodigo          INT           NOT NULL AUTO_INCREMENT,
  CatCodigo          INT           NOT NULL,
  LibIsbn            CHAR(13)      NOT NULL COMMENT 'ISBN-13 con dígito verificador válido',
  LibTitulo          VARCHAR(150)  NOT NULL,
  LibAutor           VARCHAR(100)  NOT NULL,
  LibEditorial       VARCHAR(80)   NULL,
  LibAnio            SMALLINT      NOT NULL COMMENT '1900 hasta el año actual (el servicio valida el máximo)',
  LibStockTotal      SMALLINT      NOT NULL COMMENT '1 a 999 ejemplares',
  LibStockDisponible SMALLINT      NOT NULL COMMENT '0 <= disponible <= total (RN03)',
  LibUbicacion       VARCHAR(20)   NULL     COMMENT 'Estante, ej. EST-04-B',
  LibEstado          TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = activo, 0 = dado de baja',

  CONSTRAINT pk_libro            PRIMARY KEY (LibCodigo),
  CONSTRAINT uk_lib_isbn         UNIQUE (LibIsbn),
  CONSTRAINT fk_lib_categoria    FOREIGN KEY (CatCodigo) REFERENCES Categoria (CatCodigo)
                                 ON UPDATE RESTRICT ON DELETE RESTRICT,

  -- CP-08: 13 dígitos y dígito verificador ISBN-13 correcto
  CONSTRAINT ck_lib_isbn         CHECK (
       REGEXP_LIKE(LibIsbn, '^[0-9]{13}$')
   AND MOD(10 - MOD(
         1*CAST(SUBSTRING(LibIsbn,1,1) AS UNSIGNED)  + 3*CAST(SUBSTRING(LibIsbn,2,1) AS UNSIGNED)
       + 1*CAST(SUBSTRING(LibIsbn,3,1) AS UNSIGNED)  + 3*CAST(SUBSTRING(LibIsbn,4,1) AS UNSIGNED)
       + 1*CAST(SUBSTRING(LibIsbn,5,1) AS UNSIGNED)  + 3*CAST(SUBSTRING(LibIsbn,6,1) AS UNSIGNED)
       + 1*CAST(SUBSTRING(LibIsbn,7,1) AS UNSIGNED)  + 3*CAST(SUBSTRING(LibIsbn,8,1) AS UNSIGNED)
       + 1*CAST(SUBSTRING(LibIsbn,9,1) AS UNSIGNED)  + 3*CAST(SUBSTRING(LibIsbn,10,1) AS UNSIGNED)
       + 1*CAST(SUBSTRING(LibIsbn,11,1) AS UNSIGNED) + 3*CAST(SUBSTRING(LibIsbn,12,1) AS UNSIGNED), 10), 10)
       = CAST(SUBSTRING(LibIsbn,13,1) AS UNSIGNED)
  ),
  CONSTRAINT ck_lib_titulo       CHECK (CHAR_LENGTH(TRIM(LibTitulo)) > 0),
  CONSTRAINT ck_lib_autor        CHECK (CHAR_LENGTH(TRIM(LibAutor)) > 0),
  CONSTRAINT ck_lib_anio         CHECK (LibAnio BETWEEN 1900 AND 2100),
  CONSTRAINT ck_lib_stock_total  CHECK (LibStockTotal BETWEEN 1 AND 999),
  CONSTRAINT ck_lib_stock_disp   CHECK (LibStockDisponible BETWEEN 0 AND LibStockTotal),   -- RN03
  CONSTRAINT ck_lib_ubicacion    CHECK (LibUbicacion IS NULL OR REGEXP_LIKE(LibUbicacion, '^[A-Z0-9-]{3,20}$', 'c')),
  CONSTRAINT ck_lib_estado       CHECK (LibEstado IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Catálogo de libros con control de stock';

-- CU-02: búsqueda de libros activos por categoría
CREATE INDEX idx_lib_categoria_estado ON Libro (CatCodigo, LibEstado);
-- CU-02: búsqueda por título y autor (ordenamiento del catálogo)
CREATE INDEX idx_lib_titulo ON Libro (LibTitulo);
CREATE INDEX idx_lib_autor  ON Libro (LibAutor);
