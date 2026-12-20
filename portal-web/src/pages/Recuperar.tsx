import { useEffect, useState, type FormEvent } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { Eye, EyeOff, KeyRound, LockKeyhole, Mail, MailCheck, Send } from 'lucide-react';
import { ErrorApi, mensajeDe } from '../api/cliente';
import { pedirRecuperacion, restablecerContrasena } from '../api/servicios';
import { rutaInicio, useAuth } from '../auth/AuthContext';
import { Alerta, Boton, CampoTexto } from '../components/ui';
import { errorContrasena, esCodigoVerificacion, soloDigitos } from '../utils/validacion';
import estilos from './Acceso.module.css';
import PantallaAcceso from './PantallaAcceso';

// Recuperar la contraseña sin ir al mostrador (rediseño, fase 3): código de 6 dígitos al correo de la cuenta.
// ms-usuarios responde lo mismo exista o no el correo, para no revelar quién tiene cuenta.

interface Errores {
  correo?: string;
  codigo?: string;
  password?: string;
  confirmacion?: string;
}

export default function Recuperar() {
  const { sesion } = useAuth();
  const [paso, setPaso] = useState<'correo' | 'codigo' | 'listo'>('correo');
  const [correo, setCorreo] = useState('');
  const [codigo, setCodigo] = useState('');
  const [password, setPassword] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [verPassword, setVerPassword] = useState(false);
  const [errores, setErrores] = useState<Errores>({});
  const [problema, setProblema] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  useEffect(() => {
    document.title = 'Recuperar contraseña · Biblioteca Universitaria';
  }, []);

  if (sesion) return <Navigate to={rutaInicio(sesion.usuario.rol)} replace />;

  function mostrarError(error: unknown) {
    if (error instanceof ErrorApi && error.tieneCampos) {
      setErrores({ correo: error.campos.correo, codigo: error.campos.codigo, password: error.campos.passwordNueva });
    } else if (error instanceof ErrorApi && error.codigo === 'CODIGO_INCORRECTO') {
      setErrores({ codigo: error.message });
    } else {
      setProblema(mensajeDe(error));
    }
  }

  async function enviarCorreo(e: FormEvent) {
    e.preventDefault();
    setProblema(null);
    if (!correo.trim()) {
      setErrores({ correo: 'El correo es obligatorio' });
      return;
    }
    setErrores({});
    setEnviando(true);
    try {
      await pedirRecuperacion(correo.trim());
      setPaso('codigo');
    } catch (error) {
      mostrarError(error);
    } finally {
      setEnviando(false);
    }
  }

  async function enviarNueva(e: FormEvent) {
    e.preventDefault();
    const nuevos: Errores = {};
    if (!esCodigoVerificacion(codigo)) nuevos.codigo = 'Escribe los 6 dígitos que llegaron a tu correo';
    nuevos.password = errorContrasena(password);
    if (confirmacion !== password) nuevos.confirmacion = 'Las contraseñas no coinciden';
    setErrores(nuevos);
    setProblema(null);
    if (Object.values(nuevos).some(Boolean)) return;

    setEnviando(true);
    try {
      await restablecerContrasena(correo.trim(), codigo, password);
      setPaso('listo');
    } catch (error) {
      mostrarError(error);
      setCodigo('');
    } finally {
      setEnviando(false);
    }
  }

  const tipoPassword = verPassword ? 'text' : 'password';

  return (
    <PantallaAcceso>
      {paso === 'correo' && (
        <>
          <h1>Recupera tu contraseña</h1>
          <p className="texto-secundario">Escribe el correo de tu cuenta y te enviaremos un código de 6 dígitos.</p>
          {problema && <Alerta tipo="error">{problema}</Alerta>}
          <form onSubmit={enviarCorreo} noValidate className={estilos.campos}>
            <CampoTexto
              etiqueta="Correo"
              type="email"
              inputMode="email"
              autoComplete="username"
              placeholder="nombre@unu.edu.pe"
              icono={<Mail />}
              value={correo}
              onChange={(e) => setCorreo(e.target.value)}
              error={errores.correo}
              autoFocus
            />
            <Boton type="submit" bloque cargando={enviando} icono={<Send aria-hidden="true" />}>
              {enviando ? 'Enviando…' : 'Enviarme un código'}
            </Boton>
          </form>
        </>
      )}

      {paso === 'codigo' && (
        <>
          <h1>Crea una contraseña nueva</h1>
          <p className="texto-secundario">
            Si {correo.trim()} tiene una cuenta, te llegó un código que vence en 15 minutos.
          </p>
          {problema && <Alerta tipo="error" titulo="No pudimos cambiar la contraseña">{problema}</Alerta>}
          <form onSubmit={enviarNueva} noValidate className={estilos.campos}>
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
              autoFocus
            />
            <CampoTexto
              etiqueta="Nueva contraseña"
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
              etiqueta="Repite la nueva contraseña"
              type={tipoPassword}
              autoComplete="new-password"
              icono={<LockKeyhole />}
              value={confirmacion}
              onChange={(e) => setConfirmacion(e.target.value)}
              error={errores.confirmacion}
            />
            <Boton type="submit" bloque cargando={enviando} icono={<KeyRound aria-hidden="true" />}>
              {enviando ? 'Guardando…' : 'Guardar contraseña'}
            </Boton>
          </form>
          <Boton variante="terciario" onClick={() => { setPaso('correo'); setProblema(null); setErrores({}); }}>
            Usar otro correo o pedir otro código
          </Boton>
        </>
      )}

      {paso === 'listo' && (
        <>
          <h1>Contraseña actualizada</h1>
          <Alerta tipo="exito" titulo="Listo">Ya puedes ingresar con tu nueva contraseña.</Alerta>
          <Boton a="/ingresar" bloque>Ir a ingresar</Boton>
        </>
      )}

      {paso !== 'listo' && (
        <div className={estilos.enlaces}>
          <Link to="/ingresar">Volver a ingresar</Link>
        </div>
      )}
    </PantallaAcceso>
  );
}
