-- =====================================================================
--  bd_usuarios - DATOS DE PRUEBA (solo desarrollo)
--
--  IMPORTANTE (integración): los ids (UsuCodigo) coinciden con los datos
--  de prueba de bd_prestamos (Franco) y con el perfil "simulado" de
--  ms-prestamos. No cambiarlos sin avisar al equipo.
--
--  Contraseña de TODOS los usuarios de prueba: Clave2026
--  (guardada como hash BCrypt; nunca en texto plano)
--
--   UsuCodigo  Código univ.  DNI       Tipo           Escenario
--   ---------  ------------  --------  -------------  -------------------------------
--   1          2010000001    70000001  BIBLIOTECARIO  cuenta inicial del bibliotecario
--   2          2021000002    70000002  ALUMNO         préstamo activo + reserva pendiente
--   3          2020000003    70000003  DOCENTE        sin préstamos activos
--   4          2021000004    70000004  ALUMNO         3 préstamos activos (límite)
--   5          2021000005    70000005  ALUMNO         préstamo vencido
--   6          2021000006    70000006  ALUMNO         sanción por retraso
--   7          2020000007    70000007  DOCENTE        PRIMER INGRESO: debe cambiar contraseña
--   8          2021000008    70000008  ALUMNO         INACTIVO (no puede iniciar sesión)
-- =====================================================================
USE bd_usuarios;

SET @hash = '$2a$10$3q5lQ86pCBBxmMQ1D6mtOO1dbQldUI0X.iQ2sLZ9Ct.rK2uvbGA7u';   -- Clave2026

INSERT INTO Usuario (UsuCodigo, UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo,
                     UsuPassword, UsuTipo, UsuEstado, UsuDebeCambiarPassword) VALUES
(1, '2010000001', '70000001', 'Rosa',   'Vela', 'rosa.vela@gmail.com',    @hash, 'BIBLIOTECARIO', 1, 0),
(2, '2021000002', '70000002', 'Ana',    'Ríos', 'ana.rios@gmail.com',     @hash, 'ALUMNO',        1, 0),
(3, '2020000003', '70000003', 'Luis',   'Paz',  'luis.paz@gmail.com',     @hash, 'DOCENTE',       1, 0),
(4, '2021000004', '70000004', 'Carlos', 'Soto', 'carlos.soto@gmail.com',  @hash, 'ALUMNO',        1, 0),
(5, '2021000005', '70000005', 'María',  'León', 'maria.leon@gmail.com',   @hash, 'ALUMNO',        1, 0),
(6, '2021000006', '70000006', 'Jorge',  'Ruiz', 'jorge.ruiz@gmail.com',   @hash, 'ALUMNO',        1, 0),
(7, '2020000007', '70000007', 'Elena',  'Cruz', 'elena.cruz@unu.edu.pe',  @hash, 'DOCENTE',       1, 1),
(8, '2021000008', '70000008', 'Pedro',  'Gómez','pedro.gomez@hotmail.com',@hash, 'ALUMNO',        0, 0);
