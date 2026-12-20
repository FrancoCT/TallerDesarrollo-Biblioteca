-- Rediseño, fase 3: un bibliotecario da de alta a otro y este recibe un código para activar su cuenta
ALTER TABLE Notificacion DROP CHECK ck_not_tipo;
ALTER TABLE Notificacion DROP CHECK ck_not_referencia;

ALTER TABLE Notificacion
  ADD CONSTRAINT ck_not_tipo CHECK (NotTipo IN ('PRESTAMO_REGISTRADO','PRESTAMO_POR_VENCER','DEVOLUCION_REGISTRADA',
                                                'SANCION_GENERADA','RESERVA_REGISTRADA','RESERVA_VENCIDA',
                                                'CODIGO_VERIFICACION','CODIGO_RECUPERACION','CODIGO_ACTIVACION')),
  ADD CONSTRAINT ck_not_referencia CHECK (
       (NotTipo IN ('PRESTAMO_REGISTRADO','PRESTAMO_POR_VENCER','DEVOLUCION_REGISTRADA','SANCION_GENERADA')
            AND PreCodigo IS NOT NULL AND ResNumero IS NULL)
    OR (NotTipo IN ('RESERVA_REGISTRADA','RESERVA_VENCIDA')
            AND ResNumero IS NOT NULL AND PreCodigo IS NULL)
    OR (NotTipo IN ('CODIGO_VERIFICACION','CODIGO_RECUPERACION','CODIGO_ACTIVACION')
            AND PreCodigo IS NULL AND ResNumero IS NULL)
  );
