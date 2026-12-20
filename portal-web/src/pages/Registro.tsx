import { useEffect, useState, type FormEvent } from 'react';
import { Link, Navigate, useSearchParams } from 'react-router-dom';
import { BadgeCheck, Eye, EyeOff, IdCard, LockKeyhole, MailCheck, RotateCcw, UserPlus } from 'lucide-react';
import { ErrorApi, mensajeDe } from '../api/cliente';
import { reenviarCodigo, registrarme, verificarCuenta } from '../api/servicios';
import { rutaInicio, useAuth } from '../auth/AuthContext';
import { Alerta, Boton, CampoTexto } from '../components/ui';
import { errorContrasena, esCodigoUniversitario, esCodigoVerificacion, esDni, soloDigitos } from '../utils/validacion';
import estilos from './Acceso.module.css';
import PantallaAcceso from './PantallaAcceso';

// Autorregistro (rediseño, fase 3). Nadie de la biblioteca interviene:
//  1. el alumno o docente escribe su código universitario y su DNI; ms-usuarios los compara con el padrón de la UNU
//     y envía un código de 6 dígitos a su correo INSTITUCIONAL (los nombres y el correo vienen del padrón);
//  2. con ese código la cuenta queda activa y se inicia sesión.
// Los mensajes de error del backend ya están redactados para el lector (NO_FIGURA_EN_PADRON, NO_VIGENTE, ...).

interface Errores {
  codigoUniversitario?: string;
  dni?: string;
  password?: string;
  confirmacion?: string;
  codigo?: string;
}

export default function Registro() {
  const { sesion, iniciar } = useAuth();
  const [params] = useSearchParams();
  // ?paso=codigo: llega desde Ingresar con un registro sin verificar
  const [paso, setPaso] = useState<'datos' | 'codigo'>(params.get('paso') === 'codigo' ? 'codigo' : 'datos');
  const [codigoUniversitario, setCodigoUniversitario] = useState('');
  const [dni, setDni] = useState('');
  const [password, setPassword] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [verPassword, setVerPassword] = useState(false);
  const [codigo, setCodigo] = useState('');
  /** Correo enmascarado y vigencia que devolvió el registro (null si se llegó directo al paso 2) */
  const [envio, setEnvio] = useState<{ correo: string; minutos: number } | null>(null);
  const [errores, setErrores] = useState<Errores>({});
  const [problema, setProblema] = useState<string | null>(null);
  const [nota, setNota] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [reenviando, setReenviando] = useState(false);
  const [destino, setDestino] = useState<string | null>(null);

  useEffect(() => {
    document.title = 'Crear cuenta · Biblioteca Universitaria';
  }, []);

  if (sesion) return <Navigate to={destino ?? rutaInicio(sesion.usuario.rol)} replace />;

  function mostrarError(error: unknown) {
    if (error instanceof ErrorApi && error.tieneCampos) {
      setErrores({
        codigoUniversitario: error.campos.codigoUniversitario,
        dni: error.campos.dni,
        password: error.campos.password,
        codigo: error.campos.codigo,
      });
    } else if (error instanceof ErrorApi && error.codigo === 'CODIGO_INCORRECTO') {
      setErrores({ codigo: error.message });
    } else {
      setProblema(mensajeDe(error));
    }
  }

  async function enviarDatos(e: FormEvent) {
    e.preventDefault();
    const nuevos: Errores = {};
    if (!esCodigoUniversitario(codigoUniversitario)) nuevos.codigoUniversitario = 'El código universitario tiene 10 dígitos';
    if (!esDni(dni)) nuevos.dni = 'El DNI tiene 8 dígitos';
    nuevos.password = errorContrasena(password);
    if (confirmacion !== password) nuevos.confirmacion = 'Las contraseñas no coinciden';
    setErrores(nuevos);
    setProblema(null);
    if (Object.values(nuevos).some(Boolean)) return;

    setEnviando(true);
    try {
      const r = await registrarme(codigoUniversitario, dni, password);
      setEnvio({ correo: r.correo, minutos: r.minutosVigencia });
      setPaso('codigo');
      setPassword('');
      setConfirmacion('');
    } catch (error) {
      mostrarError(error);
    } finally {
      setEnviando(false);
    }
  }

  async function enviarCodigo(e: FormEvent) {
    e.preventDefault();
    const nuevos: Errores = {};
    if (!esCodigoUniversitario(codigoUniversitario)) nuevos.codigoUniversitario = 'El código universitario tiene 10 dígitos';
    if (!esCodigoVerificacion(codigo)) nuevos.codigo = 'Escribe los 6 dígitos que llegaron a tu correo';
    setErrores(nuevos);
    setProblema(null);
    setNota(null);
    if (Object.values(nuevos).some(Boolean)) return;

    setEnviando(true);
    try {
      const respuesta = await verificarCuenta(codigoUniversitario, codigo);
      const ir = iniciar(respuesta);
      if (ir) setDestino(ir);
      else setProblema('La sesión recibida no es válida. Ingresa con tu correo y contraseña.');
    } catch (error) {
      mostrarError(error);
      setCodigo('');
    } finally {
      setEnviando(false);
    }
  }

  async function pedirOtroCodigo() {
    if (!esCodigoUniversitario(codigoUniversitario)) {
      setErrores({ codigoUniversitario: 'Escribe tu código universitario para enviarte otro código' });
      return;
    }
    setReenviando(true);
    setProblema(null);
    setNota(null);
    try {
      const r = await reenviarCodigo(codigoUniversitario);
      setEnvio({ correo: r.correo, minutos: r.minutosVigencia });
      setNota(`Te enviamos un código nuevo a ${r.correo}. El anterior ya no sirve.`);
    } catch (error) {
      mostrarError(error);   // 409 ESPERE: pidió otro hace menos de un minuto
    } finally {
      setReenviando(false);
    }
  }

  const tipoPassword = verPassword ? 'text' : 'password';

  return (
    <PantallaAcceso>
      <p className={estilos.paso}>Paso {paso === 'datos' ? 1 : 2} de 2</p>

      {paso === 'datos' ? (
        <>
          <h1>Crea tu cuenta</h1>
          <p className="texto-secundario">
            Para alumnos y docentes de la UNU. Comprobamos tus datos con el padrón de la universidad y te enviamos un
            código a tu correo institucional.
          </p>
          {problema && <Alerta tipo="error" titulo="No pudimos crear tu cuenta">{problema}</Alerta>}

          <form onSubmit={enviarDatos} noValidate className={estilos.campos}>
            <CampoTexto
              etiqueta="Código universitario"
              inputMode="numeric"
              autoComplete="username"
              placeholder="10 dígitos"
              icono={<IdCard />}
              value={codigoUniversitario}
              onChange={(e) => setCodigoUniversitario(soloDigitos(e.target.value, 10))}
              error={errores.codigoUniversitario}
              autoFocus
            />
            <CampoTexto
              etiqueta="DNI"
              inputMode="numeric"
              placeholder="8 dígitos"
              icono={<IdCard />}
              value={dni}
              onChange={(e) => setDni(soloDigitos(e.target.value, 8))}
              error={errores.dni}
            />
            <CampoTexto
              etiqueta="Contraseña"
              type={tipoPassword}
              autoComplete="new-password"
              icono={<LockKeyhole />}
              ayuda="Entre 8 y 72 caracteres, con al menos una letra y un número"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              error={errores.password}
              accesorio={
                <button
                  type="button"
                  className={estilos.ver}
                  onClick={() => setVerPassword((v) => !v)}
                  aria-pressed={verPassword}
                  aria-label={verPassword ? 'Ocultar contraseñas' : 'Mostrar contraseñas'}
                >
                  {verPassword ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}
                </button>
              }
            />
            <CampoTexto
              etiqueta="Repite la contraseña"
              type={tipoPassword}
              autoComplete="new-password"
              icono={<LockKeyhole />}
              value={confirmacion}
              onChange={(e) => setConfirmacion(e.target.value)}
              error={errores.confirmacion}
            />
            <Boton type="submit" bloque cargando={enviando} icono={<UserPlus aria-hidden="true" />}>
              {enviando ? 'Comprobando…' : 'Continuar'}
            </Boton>
          </form>
        </>
      ) : (
        <>
          <h1>Revisa tu correo</h1>
          <p className="texto-secundario">
            {envio
              ? `Enviamos un código de 6 dígitos a ${envio.correo}. Vence en ${envio.minutos} minutos.`
              : 'Escribe tu código universitario y el código de 6 dígitos que enviamos a tu correo institucional.'}
          </p>
          {nota && <Alerta tipo="exito">{nota}</Alerta>}
          {problema && <Alerta tipo="error" titulo="No pudimos verificar tu cuenta">{problema}</Alerta>}

          <form onSubmit={enviarCodigo} noValidate className={estilos.campos}>
            {!envio && (
              <CampoTexto
                etiqueta="Código universitario"
                inputMode="numeric"
                placeholder="10 dígitos"
                icono={<IdCard />}
                value={codigoUniversitario}
                onChange={(e) => setCodigoUniversitario(soloDigitos(e.target.value, 10))}
                error={errores.codigoUniversitario}
                autoFocus
              />
            )}
            <CampoTexto
              etiqueta="Código de verificación"
              inputMode="numeric"
              autoComplete="one-time-code"
              placeholder="000000"
              className={estilos.codigo}
              icono={<MailCheck />}
              value={codigo}
              onChange={(e) => setCodigo(soloDigitos(e.target.value, 6))}
              error={errores.codigo}
              autoFocus={envio !== null}
            />
            <Boton type="submit" bloque cargando={enviando} icono={<BadgeCheck aria-hidden="true" />}>
              {enviando ? 'Verificando…' : 'Activar mi cuenta'}
            </Boton>
          </form>
          <Boton variante="terciario" cargando={reenviando} icono={<RotateCcw aria-hidden="true" />} onClick={pedirOtroCodigo}>
            Enviarme otro código
          </Boton>
        </>
      )}

      <div className={estilos.enlaces}>
        <span>
          ¿Ya tienes cuenta? <Link to="/ingresar">Ingresar</Link>
        </span>
      </div>
    </PantallaAcceso>
  );
}
