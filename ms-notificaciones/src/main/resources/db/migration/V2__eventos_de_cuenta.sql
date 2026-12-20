-- Rediseño, fase 3: ms-usuarios pide enviar códigos de verificación y de recuperación (eventos cuenta.*).
-- Estas notificaciones no tienen préstamo ni reserva asociados. El código se guarda oculto (******).
ALTER TABLE Notificacion DROP CHECK ck_not_tipo;
ALTER TABLE Notificacion DROP CHECK ck_not_referencia;

ALTER TABLE Notificacion
  ADD CONSTRAINT ck_not_tipo CHECK (NotTipo IN ('PRESTAMO_REGISTRADO','PRESTAMO_POR_VENCER','DEVOLUCION_REGISTRADA',
                                                'SANCION_GENERADA','RESERVA_REGISTRADA','RESERVA_VENCIDA',
                                                'CODIGO_VERIFICACION','CODIGO_RECUPERACION')),
  ADD CONSTRAINT ck_not_referencia CHECK (
       (NotTipo IN ('PRESTAMO_REGISTRADO','PRESTAMO_POR_VENCER','DEVOLUCION_REGISTRADA','SANCION_GENERADA')
            AND PreCodigo IS NOT NULL AND ResNumero IS NULL)
    OR (NotTipo IN ('RESERVA_REGISTRADA','RESERVA_VENCIDA')
            AND ResNumero IS NOT NULL AND PreCodigo IS NULL)
    OR (NotTipo IN ('CODIGO_VERIFICACION','CODIGO_RECUPERACION')
            AND PreCodigo IS NULL AND ResNumero IS NULL)
  );
