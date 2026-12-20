import { useEffect, useState, type FormEvent } from 'react';
import { Navigate } from 'react-router-dom';
import { Eye, EyeOff, LogIn, Mail, LockKeyhole } from 'lucide-react';
import { ErrorApi, mensajeDe } from '../api/cliente';
import { ingresar } from '../api/servicios';
import { rutaInicio, useAuth } from '../auth/AuthContext';
import IlustracionLibros from '../components/IlustracionLibros';
import Logo from '../components/Logo';
import { Alerta, Boton, CampoTexto } from '../components/ui';
import type { TipoAlerta } from '../components/ui/Alerta';
import estilos from './Ingresar.module.css';

interface Problema {
  tipo: TipoAlerta;
  titulo?: string;
  mensaje: string;
}

// Errores del login en ms-usuarios: 401 NO_AUTENTICADO ("Correo o contraseña incorrectos"),
// 401 CUENTA_BLOQUEADA (con la hora de desbloqueo) y 403 CUENTA_DESACTIVADA
function problemaDe(e: unknown): Problema {
  if (!(e instanceof ErrorApi)) return { tipo: 'error', mensaje: mensajeDe(e) };
  switch (e.codigo) {
    case 'NO_AUTENTICADO':
      return { tipo: 'error', titulo: 'No pudimos ingresar', mensaje: e.message };
    case 'CUENTA_BLOQUEADA':
      return { tipo: 'error', titulo: 'Cuenta bloqueada temporalmente', mensaje: e.message };
    case 'CUENTA_DESACTIVADA':
      return { tipo: 'aviso', titulo: 'Cuenta inactiva', mensaje: e.message };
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
    <div className={estilos.pantalla}>
      <section className={estilos.panel} aria-hidden="true">
        <Logo />
        {/* Título, texto y estante en un solo bloque centrado verticalmente */}
        <div className={estilos.bloque}>
          <div className={estilos.panelTexto}>
            <p className={estilos.lema}>Tu biblioteca, a un clic</p>
            <p className={estilos.descripcion}>
              Consulta el catálogo, reserva libros y revisa tus préstamos desde cualquier lugar.
            </p>
          </div>
          <IlustracionLibros />
        </div>
      </section>

      <main className={estilos.lado}>
        <div className={estilos.formulario}>
          <div className={estilos.logoMovil}>
            <Logo />
          </div>
          <h1>Ingresar</h1>
          <p className="texto-secundario">Usa tu correo y la contraseña que te dio la biblioteca.</p>

          {aviso && <Alerta tipo="aviso" alCerrar={limpiarAviso}>{aviso}</Alerta>}
          {problema && (
            <Alerta tipo={problema.tipo} titulo={problema.titulo}>
              {problema.mensaje}
            </Alerta>
          )}

          <form onSubmit={enviar} noValidate className={estilos.campos}>
            <CampoTexto
              etiqueta="Correo"
              type="email"
              autoComplete="username"
              inputMode="email"
              placeholder="nombre@gmail.com"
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

          <p className={estilos.pie}>¿Olvidaste tu contraseña? Acércate al mostrador de la biblioteca.</p>
        </div>
      </main>
    </div>
  );
}
