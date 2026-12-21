-- Copia local del catálogo (rediseño, fase 5): ms-prestamos ya no llama a ms-libros.
-- La mantienen los eventos libro.* que publica ms-libros (y que vuelve a publicar completos cada vez que arranca).
-- ms-prestamos es el dueño de cuántos ejemplares están en uso: disponibles = LibStockTotal - (SOLICITADO + ACTIVO).
CREATE TABLE IF NOT EXISTS LibroCopia (
  LibCodigo      INT           NOT NULL COMMENT 'Mismo id que en ms-libros',
  LibIsbn        CHAR(13)      NOT NULL,
  LibTitulo      VARCHAR(150)  NOT NULL,
  LibAutor       VARCHAR(100)  NOT NULL,
  LibUbicacion   VARCHAR(20)   NULL,
  LibStockTotal  SMALLINT      NOT NULL,
  LibEstado      TINYINT       NOT NULL DEFAULT 1 COMMENT '1 = activo, 0 = dado de baja',
  LibActualizado DATETIME(6)   NOT NULL COMMENT 'Fecha del último evento aplicado (descarta eventos viejos)',

  CONSTRAINT pk_libro_copia     PRIMARY KEY (LibCodigo),
  CONSTRAINT uk_lco_isbn        UNIQUE (LibIsbn),
  CONSTRAINT ck_lco_stock_total CHECK (LibStockTotal >= 0),
  CONSTRAINT ck_lco_estado      CHECK (LibEstado IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'Copia local de los libros de ms-libros';

-- Mismos datos de prueba que bd-libros/02 (en un despliegue real los llena el primer arranque de ms-libros)
INSERT IGNORE INTO LibroCopia (LibCodigo, LibIsbn, LibTitulo, LibAutor, LibUbicacion, LibStockTotal, LibEstado, LibActualizado) VALUES
(1, '9786071503145', 'Ingeniería del software',    'Roger S. Pressman',  'EST-01-A', 3, 1, '2000-01-01'),
(2, '9780132350884', 'Clean Code',                 'Robert C. Martin',   'EST-01-B', 3, 1, '2000-01-01'),
(3, '9780201633610', 'Design Patterns',            'Gamma, Helm, Johnson y Vlissides', 'EST-02-A', 3, 1, '2000-01-01'),
(4, '9780134685991', 'Effective Java',             'Joshua Bloch',       'EST-02-B', 3, 1, '2000-01-01'),
(5, '9780137081073', 'The Clean Coder',            'Robert C. Martin',   'EST-03-A', 3, 1, '2000-01-01'),
(6, '9780321125217', 'Domain-Driven Design',       'Eric Evans',         'EST-03-B', 2, 1, '2000-01-01'),
(7, '9780262046305', 'Introduction to Algorithms', 'Thomas H. Cormen',   'EST-04-A', 1, 0, '2000-01-01'),
(8, '9780134757599', 'Refactoring',                'Martin Fowler',      'EST-04-B', 2, 1, '2000-01-01');
