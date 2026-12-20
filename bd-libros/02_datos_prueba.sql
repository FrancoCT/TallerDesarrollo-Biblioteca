-- =====================================================================
--  bd_libros - DATOS DE PRUEBA (solo desarrollo)
--
--  IMPORTANTE (integración): los LibCodigo 1–6 y su stock disponible
--  coinciden con bd_prestamos (Franco) y con el perfil "simulado" de
--  ms-prestamos. El stock disponible ya descuenta los préstamos activos
--  y las reservas pendientes de 02_datos_prueba.sql de bd_prestamos.
--
--   LibCodigo  ISBN           Título                  Total Disp  Por qué
--   ---------  -------------  ----------------------  ----- ----  -----------------------------
--   1          9786071503145  Ingeniería del software   3     1   2 préstamos activos
--   2          9780132350884  Clean Code                3     1   2 préstamos activos
--   3          9780201633610  Design Patterns           3     2   1 préstamo activo
--   4          9780134685991  Effective Java            3     2   1 préstamo activo
--   5          9780137081073  The Clean Coder           3     3   libre
--   6          9780321125217  Domain-Driven Design      2     0   2 reservas pendientes (sin stock)
--   7          9780262046305  Introduction to Algorithms 1    1   DADO DE BAJA (estado 0)
--   8          9780134757599  Refactoring               2     2   libre
--
--  Categoría 5 (Redes) está INACTIVA: sirve para probar que no se pueden
--  registrar libros en una categoría inactiva.
-- =====================================================================
USE bd_libros;

INSERT INTO Categoria (CatCodigo, CatNombre, CatDescripcion, CatEstado) VALUES
(1, 'Ingeniería de Software',  'Procesos, metodologías y calidad de software', 1),
(2, 'Programación',            'Lenguajes y buenas prácticas de código',       1),
(3, 'Arquitectura y Diseño',   'Patrones y arquitectura de software',          1),
(4, 'Algoritmos',              'Algoritmos y estructuras de datos',            1),
(5, 'Redes',                   'Redes de computadoras',                        0);

INSERT INTO Libro (LibCodigo, CatCodigo, LibIsbn, LibTitulo, LibAutor, LibEditorial, LibAnio,
                   LibStockTotal, LibStockDisponible, LibUbicacion, LibEstado) VALUES
(1, 1, '9786071503145', 'Ingeniería del software',    'Roger S. Pressman',  'McGraw-Hill',     2010, 3, 1, 'EST-01-A', 1),
(2, 2, '9780132350884', 'Clean Code',                 'Robert C. Martin',   'Prentice Hall',   2008, 3, 1, 'EST-01-B', 1),
(3, 3, '9780201633610', 'Design Patterns',            'Gamma, Helm, Johnson y Vlissides', 'Addison-Wesley', 1994, 3, 2, 'EST-02-A', 1),
(4, 2, '9780134685991', 'Effective Java',             'Joshua Bloch',       'Addison-Wesley',  2018, 3, 2, 'EST-02-B', 1),
(5, 1, '9780137081073', 'The Clean Coder',            'Robert C. Martin',   'Prentice Hall',   2011, 3, 3, 'EST-03-A', 1),
(6, 3, '9780321125217', 'Domain-Driven Design',       'Eric Evans',         'Addison-Wesley',  2003, 2, 0, 'EST-03-B', 1),
(7, 4, '9780262046305', 'Introduction to Algorithms', 'Thomas H. Cormen',   'MIT Press',       2022, 1, 1, 'EST-04-A', 0),
(8, 2, '9780134757599', 'Refactoring',                'Martin Fowler',      'Addison-Wesley',  2018, 2, 2, 'EST-04-B', 1);
