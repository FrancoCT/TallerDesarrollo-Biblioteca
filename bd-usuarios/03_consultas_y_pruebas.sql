-- =====================================================================
--  bd_usuarios - CONSULTAS DEL SERVICIO + PRUEBAS DE VALIDACIÓN
--  Parte A: consultas que luego usará ms-usuarios (repositorios JPA).
--  Parte B: operaciones que DEBEN FALLAR (prueban las restricciones).
--  Ejecuta después de 01 y 02.
-- =====================================================================
USE bd_usuarios;

-- =====================================================================
-- PARTE A. Consultas
-- =====================================================================

-- CU-01 Login: buscar por correo (sin importar mayúsculas)
SELECT UsuCodigo, UsuTipo, UsuEstado, UsuDebeCambiarPassword, UsuIntentosFallidos, UsuBloqueadoHasta
FROM Usuario WHERE UsuCorreo = 'ANA.RIOS@GMAIL.COM';

-- Contrato con ms-prestamos: GET /api/usuarios/codigo/{codigo}
SELECT UsuCodigo, UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuTipo, UsuEstado
FROM Usuario WHERE UsuCodigoUniversitario = '2021000002';

-- Contrato con ms-prestamos: GET /api/usuarios/{id}
SELECT UsuCodigo, UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuTipo, UsuEstado
FROM Usuario WHERE UsuCodigo = 7;

-- CU-05 Listar lectores por tipo: GET /api/usuarios?tipo=ALUMNO
SELECT UsuCodigo, UsuCodigoUniversitario, UsuApellidos, UsuNombres, UsuEstado
FROM Usuario WHERE UsuTipo = 'ALUMNO' ORDER BY UsuApellidos, UsuNombres;

-- CU-05 Buscar por texto (código, DNI, nombres o apellidos): GET /api/usuarios?q=rios
SET @q = 'rios';
SELECT UsuCodigo, UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos
FROM Usuario
WHERE UsuCodigoUniversitario LIKE CONCAT('%', @q, '%')
   OR UsuDni LIKE CONCAT('%', @q, '%')
   OR UsuNombres LIKE CONCAT('%', @q, '%')
   OR UsuApellidos LIKE CONCAT('%', @q, '%');   -- 'rios' encuentra 'Ríos' (collation sin acentos)

-- Registro: ¿qué dato está duplicado? (para responder 409 indicando cuál)
SELECT
  EXISTS (SELECT 1 FROM Usuario WHERE UsuCodigoUniversitario = '2021000002') AS codigo_existe,
  EXISTS (SELECT 1 FROM Usuario WHERE UsuDni = '70000099')                   AS dni_existe,
  EXISTS (SELECT 1 FROM Usuario WHERE UsuCorreo = 'Ana.Rios@gmail.com')      AS correo_existe;

-- Simulación del bloqueo: 5 intentos fallidos -> bloqueado 15 minutos
UPDATE Usuario SET UsuIntentosFallidos = 5, UsuBloqueadoHasta = NOW() + INTERVAL 15 MINUTE WHERE UsuCodigo = 6;
SELECT UsuCodigo, UsuIntentosFallidos, UsuBloqueadoHasta, (UsuBloqueadoHasta > NOW()) AS bloqueado
FROM Usuario WHERE UsuCodigo = 6;
-- Login correcto: se reinician los intentos
UPDATE Usuario SET UsuIntentosFallidos = 0, UsuBloqueadoHasta = NULL WHERE UsuCodigo = 6;

-- Usuarios que deben cambiar su contraseña inicial / inactivos
SELECT UsuCodigo, UsuCorreo, UsuDebeCambiarPassword, UsuEstado
FROM Usuario WHERE UsuDebeCambiarPassword = 1 OR UsuEstado = 0;


-- =====================================================================
-- PARTE B. Pruebas de restricciones: CADA UNA DEBE DAR ERROR.
-- En Workbench ejecútalas una por una (Ctrl+Enter).
-- =====================================================================
SET @hash = '$2a$10$3q5lQ86pCBBxmMQ1D6mtOO1dbQldUI0X.iQ2sLZ9Ct.rK2uvbGA7u';

-- B1. Código universitario repetido -> uk_usu_codigo_univ
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000002', '70000090', 'Rosa', 'Mena', 'r1@gmail.com', @hash, 'ALUMNO');

-- B2. CP-14: DNI repetido -> uk_usu_dni
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000090', '70000002', 'Rosa', 'Mena', 'r2@gmail.com', @hash, 'ALUMNO');

-- B3. Correo repetido aunque cambien mayúsculas -> uk_usu_correo
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000091', '70000091', 'Rosa', 'Mena', 'ANA.RIOS@GMAIL.COM', @hash, 'ALUMNO');

-- B4. Código universitario de 9 dígitos -> ck_usu_codigo_univ
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('202100009', '70000092', 'Rosa', 'Mena', 'r4@gmail.com', @hash, 'ALUMNO');

-- B5. DNI con letras -> ck_usu_dni
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000093', '7000009A', 'Rosa', 'Mena', 'r5@gmail.com', @hash, 'ALUMNO');

-- B6. Nombre con números -> ck_usu_nombres
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000094', '70000094', 'Rosa2', 'Mena', 'r6@gmail.com', @hash, 'ALUMNO');

-- B7. Correo sin @ -> ck_usu_correo
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000095', '70000095', 'Rosa', 'Mena', 'rosa.gmail.com', @hash, 'ALUMNO');

-- B8. Contraseña en texto plano -> ck_usu_password_bcrypt (RNF05)
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000096', '70000096', 'Rosa', 'Mena', 'r8@gmail.com', 'Clave2026', 'ALUMNO');

-- B9. Tipo inexistente -> ck_usu_tipo
INSERT INTO Usuario (UsuCodigoUniversitario, UsuDni, UsuNombres, UsuApellidos, UsuCorreo, UsuPassword, UsuTipo)
VALUES ('2021000097', '70000097', 'Rosa', 'Mena', 'r9@gmail.com', @hash, 'ADMIN');

-- B10. Más de 5 intentos fallidos -> ck_usu_intentos
UPDATE Usuario SET UsuIntentosFallidos = 6 WHERE UsuCodigo = 2;
