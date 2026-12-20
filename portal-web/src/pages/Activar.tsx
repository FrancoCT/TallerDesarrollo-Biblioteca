import { useEffect, useState, type FormEvent } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { BadgeCheck, Eye, EyeOff, IdCard, LockKeyhole, MailCheck, RotateCcw } from 'lucide-react';
import { ErrorApi, mensajeDe } from '../api/cliente';
import { activarCuenta, reenviarCodigo } from '../api/servicios';
import { rutaInicio, useAuth } from '../auth/AuthContext';
import { Alerta, Boton, CampoTexto } from '../components/ui';
import { errorContrasena, esCodigoUniversitario, esCodigoVerificacion, soloDigitos } from '../utils/validacion';
import estilos from './Acceso.module.css';
import PantallaAcceso from './PantallaAcceso';

// Activación de la cuenta de un bibliotecario (fase 3). Otro bibliotecario lo dio de alta desde el padrón de
// personal; aquí crea su propia contraseña con el código que llegó a su correo institucional.

interface Errores {
  codigoUniversitario?: string;
  codigo?: string;
  password?: string;
  confirmacion?: string;
}

export default function Activar() {
  const { sesion, iniciar } = useAuth();
  const [codigoUniversitario, setCodigoUniversitario] = useState('');
  const [codigo, setCodigo] = useState('');
  const [password, setPassword] = useState('');
  const [confirmacion, setConfirmacion] = useState('');
  const [ver, setVer] = useState(false);
  const [errores, setErrores] = useState<Errores>({});
  const [problema, setProblema] = useState<string | null>(null);
  const [nota, setNota] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  const [reenviando, setReenviando] = useState(false);
  const [destino, setDestino] = useState<string | null>(null);

  useEffect(() => {
    document.title = 'Activar cuenta · Biblioteca Universitaria';
  }, []);

  if (sesion) return <Navigate to={destino ?? rutaInicio(sesion.usuario.rol)} replace />;

  function mostrarError(error: unknown) {
    if (error instanceof ErrorApi && error.tieneCampos) {
      setErrores({ codigoUniversitario: error.campos.codigoUniversitario, codigo: error.campos.codigo, password: error.campos.password });
    } else if (error instanceof ErrorApi && error.codigo === 'CODIGO_INCORRECTO') {
      setErrores({ codigo: error.message });
    } else {
      setProblema(mensajeDe(error));
    }
  }

  async function enviar(e: FormEvent) {
    e.preventDefault();
    const nuevos: Errores = {};
    if (!esCodigoUniversitario(codigoUniversitario)) nuevos.codigoUniversitario = 'Tu código tiene 10 dígitos';
    if (!esCodigoVerificacion(codigo)) nuevos.codigo = 'Escribe los 6 dígitos que llegaron a tu correo';
    nuevos.password = errorContrasena(password);
    if (confirmacion !== password) nuevos.confirmacion = 'Las contraseñas no coinciden';
    setErrores(nuevos);
    setProblema(null);
    setNota(null);
    if (Object.values(nuevos).some(Boolean)) return;

    setEnviando(true);
    try {
      const ir = iniciar(await activarCuenta(codigoUniversitario, codigo, password));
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
      setErrores({ codigoUniversitario: 'Escribe tu código para enviarte otro código' });
      return;
    }
    setReenviando(true);
    setProblema(null);
    setNota(null);
    try {
      const r = await reenviarCodigo(codigoUniversitario);
      setNota(`Te enviamos un código nuevo a ${r.correo}. El anterior ya no sirve.`);
    } catch (error) {
      mostrarError(error);
    } finally {
      setReenviando(false);
    }
  }

  const tipo = ver ? 'text' : 'password';

  return (
    <PantallaAcceso>
      <h1>Activa tu cuenta</h1>
      <p className="texto-secundario">
        Para bibliotecarios dados de alta por la biblioteca. Usa el código que llegó a tu correo institucional y
        crea tu contraseña.
      </p>
      {nota && <Alerta tipo="exito">{nota}</Alerta>}
      {problema && <Alerta tipo="error" titulo="No pudimos activar tu cuenta">{problema}</Alerta>}

      <form onSubmit={enviar} noValidate className={estilos.campos}>
        <CampoTexto
          etiqueta="Tu código"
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
          etiqueta="Código del correo"
          inputMode="numeric"
          autoComplete="one-time-code"
          placeholder="000000"
          className={estilos.codigo}
          icono={<MailCheck />}
          value={codigo}
          onChange={(e) => setCodigo(soloDigitos(e.target.value, 6))}
          error={errores.codigo}
        />
        <CampoTexto
          etiqueta="Contraseña"
          type={tipo}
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
              onClick={() => setVer((v) => !v)}
              aria-pressed={ver}
              aria-label={ver ? 'Ocultar contraseñas' : 'Mostrar contraseñas'}
            >
              {ver ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}
            </button>
          }
        />
        <CampoTexto
          etiqueta="Repite la contraseña"
          type={tipo}
          autoComplete="new-password"
          icono={<LockKeyhole />}
          value={confirmacion}
          onChange={(e) => setConfirmacion(e.target.value)}
          error={errores.confirmacion}
        />
        <Boton type="submit" bloque cargando={enviando} icono={<BadgeCheck aria-hidden="true" />}>
          {enviando ? 'Activando…' : 'Activar mi cuenta'}
        </Boton>
      </form>
      <Boton variante="terciario" cargando={reenviando} icono={<RotateCcw aria-hidden="true" />} onClick={pedirOtroCodigo}>
        Enviarme otro código
      </Boton>

      <div className={estilos.enlaces}>
        <Link to="/ingresar">Volver a ingresar</Link>
      </div>
    </PantallaAcceso>
  );
}
