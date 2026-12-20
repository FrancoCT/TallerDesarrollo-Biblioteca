import { useEffect, useState, type FormEvent } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { Eye, EyeOff, LogIn, Mail, LockKeyhole } from 'lucide-react';
import { ErrorApi, mensajeDe } from '../api/cliente';
import { ingresar } from '../api/servicios';
import { rutaInicio, useAuth } from '../auth/AuthContext';
import { Alerta, Boton, CampoTexto } from '../components/ui';
import type { TipoAlerta } from '../components/ui/Alerta';
import estilos from './Acceso.module.css';
import PantallaAcceso from './PantallaAcceso';

interface Problema {
  tipo: TipoAlerta;
  titulo?: string;
  mensaje: string;
  /** Registro a medias: se ofrece ir a ingresar el código */
  verificar?: boolean;
}

// Errores del login en ms-usuarios: 401 NO_AUTENTICADO ("Correo o contraseña incorrectos"),
// 401 CUENTA_BLOQUEADA (con la hora de desbloqueo), 403 CUENTA_DESACTIVADA y 403 CUENTA_NO_VERIFICADA
function problemaDe(e: unknown): Problema {
  if (!(e instanceof ErrorApi)) return { tipo: 'error', mensaje: mensajeDe(e) };
  switch (e.codigo) {
    case 'NO_AUTENTICADO':
      return { tipo: 'error', titulo: 'No pudimos ingresar', mensaje: e.message };
    case 'CUENTA_BLOQUEADA':
      return { tipo: 'error', titulo: 'Cuenta bloqueada temporalmente', mensaje: e.message };
    case 'CUENTA_DESACTIVADA':
      return { tipo: 'aviso', titulo: 'Cuenta inactiva', mensaje: e.message };
    case 'CUENTA_NO_VERIFICADA':
      return { tipo: 'aviso', titulo: 'Falta verificar tu cuenta', mensaje: e.message, verificar: true };
    default:
      return { tipo: 'error', mensaje: e.message };
  }
}

export default function Ingresar() {
  const { sesion, aviso, iniciar, limpiarAviso } = useAuth();
  const [correo, setCorreo] = useState('');
  const [password, setPassword] = useState('');
  const [verPassword, setVerPassword] = useState(false);
  const [errores, setErrores] = useState<{ correo?: string; password?: string }>({});
  const [problema, setProblema] = useState<Problema | null>(null);
  const [enviando, setEnviando] = useState(false);
  /** Destino que decidió AuthContext al ingresar: el inicio del rol, o la página donde expiró su sesión */
  const [destino, setDestino] = useState<string | null>(null);

  useEffect(() => {
    document.title = 'Ingresar · Biblioteca Universitaria';
  }, []);

  // Con sesión iniciada no se queda aquí: primer ingreso → cambio de contraseña; si no, al destino o a su inicio
  if (sesion) {
    const ir = sesion.debeCambiarPassword ? '/cambiar-contrasena' : destino ?? rutaInicio(sesion.usuario.rol);
    return <Navigate to={ir} replace />;
  }

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const nuevos: typeof errores = {};
    if (!correo.trim()) nuevos.correo = 'El correo es obligatorio';
    if (!password) nuevos.password = 'La contraseña es obligatoria';
    setErrores(nuevos);
    setProblema(null);
    limpiarAviso();
    if (nuevos.correo || nuevos.password) return;

    setEnviando(true);
    try {
      const respuesta = await ingresar(correo.trim(), password);
      const ir = iniciar(respuesta);
      if (ir) setDestino(ir);
      else setProblema({ tipo: 'error', mensaje: 'La sesión recibida no es válida. Intenta nuevamente.' });
    } catch (error) {
      if (error instanceof ErrorApi && error.tieneCampos) {
        setErrores({ correo: error.campos.correo, password: error.campos.password });
      } else {
        setProblema(problemaDe(error));
      }
      setPassword('');
    } finally {
      setEnviando(false);
    }
  }

  return (
    <PantallaAcceso>
      <h1>Ingresar</h1>
      <p className="texto-secundario">Usa el correo de tu cuenta y tu contraseña.</p>

      {aviso && <Alerta tipo="aviso" alCerrar={limpiarAviso}>{aviso}</Alerta>}
      {problema && (
        <Alerta
          tipo={problema.tipo}
          titulo={problema.titulo}
          accion={problema.verificar ? <Boton tamano="sm" variante="secundario" a="/registro?paso=codigo">Ingresar el código</Boton> : undefined}
        >
          {problema.mensaje}
        </Alerta>
      )}

      <form onSubmit={enviar} noValidate className={estilos.campos}>
        <CampoTexto
          etiqueta="Correo"
          type="email"
          autoComplete="username"
          inputMode="email"
          placeholder="nombre@unu.edu.pe"
          icono={<Mail />}
          value={correo}
          onChange={(e) => setCorreo(e.target.value)}
          error={errores.correo}
          autoFocus
        />
        <CampoTexto
          etiqueta="Contraseña"
          type={verPassword ? 'text' : 'password'}
          autoComplete="current-password"
          icono={<LockKeyhole />}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          error={errores.password}
          accesorio={
            <button
              type="button"
              className={estilos.ver}
              onClick={() => setVerPassword((v) => !v)}
              aria-pressed={verPassword}
              aria-label={verPassword ? 'Ocultar contraseña' : 'Mostrar contraseña'}
            >
              {verPassword ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}
            </button>
          }
        />
        <Boton type="submit" bloque cargando={enviando} icono={<LogIn aria-hidden="true" />}>
          {enviando ? 'Ingresando…' : 'Ingresar'}
        </Boton>
      </form>

      <div className={estilos.enlaces}>
        <Link to="/recuperar">¿Olvidaste tu contraseña?</Link>
        <span>
          ¿Eres alumno o docente de la UNU y no tienes cuenta? <Link to="/registro">Crea tu cuenta</Link>
        </span>
        <span>
          ¿La biblioteca te dio de alta como bibliotecario? <Link to="/activar">Activa tu cuenta</Link>
        </span>
      </div>
    </PantallaAcceso>
  );
}
