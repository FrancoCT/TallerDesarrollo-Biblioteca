-- Rediseño (fase 5): el stock ya no lo descuenta ms-prestamos con PATCH /stock.
-- ms-prestamos es el dueño de los préstamos y publica cuántos ejemplares de cada libro están en uso
-- (evento ejemplares.actualizados). Aquí se guarda ese número para:
--   * mostrar "disponibles de total" en el catálogo (LibStockDisponible = total - en uso)
--   * aplicar RN08 (no bajar el total ni dar de baja con ejemplares en uso)
ALTER TABLE Libro
  ADD COLUMN LibEnUso           SMALLINT    NOT NULL DEFAULT 0 COMMENT 'Ejemplares solicitados o prestados (lo informa ms-prestamos)',
  ADD COLUMN LibEnUsoActualizado DATETIME(6) NULL     COMMENT 'Fecha del último evento ejemplares.* aplicado';

-- Hasta hoy el stock se descontaba aquí: lo que faltaba es lo que estaba en uso
UPDATE Libro SET LibEnUso = LibStockTotal - LibStockDisponible;

ALTER TABLE Libro ADD CONSTRAINT ck_lib_en_uso CHECK (LibEnUso >= 0);
