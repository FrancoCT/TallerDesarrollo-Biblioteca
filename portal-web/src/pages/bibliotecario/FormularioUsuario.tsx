import { useState, type FormEvent } from 'react';
import { actualizarUsuario, registrarUsuario } from '../../api/servicios';
import type { TipoUsuario, Usuario, UsuarioCreado, UsuarioRequest } from '../../api/tipos';
import { Alerta, Boton, CampoTexto, PanelLateral, Selector } from '../../components/ui';
import { hayErrores, repartirError, type Errores } from '../../utils/errores';
import { soloDigitos } from '../../utils/validacion';
import estilos from './Gestion.module.css';

const CAMPOS = ['codigoUniversitario', 'dni', 'nombres', 'apellidos', 'correo', 'tipo'] as const;
type Campo = (typeof CAMPOS)[number];
type Formulario = Record<Campo, string>;

// Códigos de ms-usuarios que van a un campo; ULTIMO_BIBLIOTECARIO y RN08 se muestran como mensaje general
const POR_CODIGO: Partial<Record<string, Campo>> = {
  CODIGO_DUPLICADO: 'codigoUniversitario',
  DNI_DUPLICADO: 'dni',
  CORREO_DUPLICADO: 'correo',
  NOMBRES_INVALIDOS: 'nombres',
  APELLIDOS_INVALIDOS: 'apellidos',
  NO_PUEDE_CAMBIAR_SU_TIPO: 'tipo',
};

export const TIPOS_USUARIO: { valor: TipoUsuario; texto: string }[] = [
  { valor: 'ALUMNO', texto: 'Alumno' },
  { valor: 'DOCENTE', texto: 'Docente' },
  { valor: 'BIBLIOTECARIO', texto: 'Bibliotecario' },
];

const AYUDA_TIPO: Record<TipoUsuario, string> = {
  ALUMNO: 'Hasta 3 préstamos por 7 días.',
  DOCENTE: 'Hasta 5 préstamos por 14 días.',
  BIBLIOTECARIO: 'Gestiona préstamos, libros y usuarios; no recibe préstamos.',
};

// Mismas reglas que UsuarioRequest y GestionUsuarioService de ms-usuarios
const NOMBRES = /^[\p{L} ]{2,60}$/u;
const APELLIDOS = /^[\p{L} ]{2,80}$/u;
const CORREO = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const letras = (v: string) => v.replace(/\s/g, '').length;

function validar(f: Formulario): Errores<Campo> {
  return {
    codigoUniversitario: !/^\d{10}$/.test(f.codigoUniversitario) ? 'El código universitario debe tener exactamente 10 dígitos' : undefined,
    dni: !/^\d{8}$/.test(f.dni) ? 'El DNI debe tener exactamente 8 dígitos' : undefined,
    nombres: !f.nombres.trim()
      ? 'Los nombres son obligatorios'
      : !NOMBRES.test(f.nombres.trim()) || letras(f.nombres) < 2
        ? 'Los nombres deben tener entre 2 y 60 letras (solo letras y espacios)'
        : undefined,
    apellidos: !f.apellidos.trim()
      ? 'Los apellidos son obligatorios'
      : !APELLIDOS.test(f.apellidos.trim()) || letras(f.apellidos) < 2
        ? 'Los apellidos deben tener entre 2 y 80 letras (solo letras y espacios)'
        : undefined,
    correo: !f.correo.trim()
      ? 'El correo es obligatorio'
      : f.correo.trim().length > 100
        ? 'El correo no puede superar 100 caracteres'
        : !CORREO.test(f.correo.trim())
          ? 'El correo debe tener un dominio válido (ej. nombre@gmail.com)'
          : undefined,
    tipo: !f.tipo ? 'El tipo es obligatorio' : undefined,
  };
}

interface Props {
  abierto: boolean;
  usuario: Usuario | null;
  /** El usuario que se edita es quien tiene la sesión: no puede cambiar su propio tipo */
  esPropio: boolean;
  alCerrar: () => void;
  alRegistrar: (creado: UsuarioCreado) => void;
  alActualizar: (u: Usuario) => void;
}

export default function FormularioUsuario({ abierto, usuario, esPropio, alCerrar, alRegistrar, alActualizar }: Props) {
  const [f, setF] = useState<Formulario>({
    codigoUniversitario: usuario?.codigoUniversitario ?? '',
    dni: usuario?.dni ?? '',
    nombres: usuario?.nombres ?? '',
    apellidos: usuario?.apellidos ?? '',
    correo: usuario?.correo ?? '',
    tipo: usuario?.tipo ?? 'ALUMNO',
  });
  const [errores, setErrores] = useState<Errores<Campo>>({});
  const [general, setGeneral] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);

  const cambiar = (campo: Campo, valor: string) => {
    setF((x) => ({ ...x, [campo]: valor }));
    setErrores((e) => ({ ...e, [campo]: undefined }));
  };

  // Alerta cuando el usuario pasará a ser bibliotecario (al registrar o al cambiarle el tipo)
  const nuevoBibliotecario = f.tipo === 'BIBLIOTECARIO' && usuario?.tipo !== 'BIBLIOTECARIO';
  const dejaDeSerBibliotecario = usuario?.tipo === 'BIBLIOTECARIO' && f.tipo !== 'BIBLIOTECARIO';

  async function guardar(e?: FormEvent) {
    e?.preventDefault();
    if (guardando) return;
    const nuevos = validar(f);
    setErrores(nuevos);
    setGeneral(null);
    if (hayErrores(nuevos)) return;
    const datos: UsuarioRequest = {
      codigoUniversitario: f.codigoUniversitario,
      dni: f.dni,
      nombres: f.nombres.trim().replace(/\s+/g, ' '),
      apellidos: f.apellidos.trim().replace(/\s+/g, ' '),
      correo: f.correo.trim(),
      tipo: f.tipo as TipoUsuario,
    };
    setGuardando(true);
    try {
      if (usuario) alActualizar(await actualizarUsuario(usuario.usuCodigo, datos));
      else alRegistrar(await registrarUsuario(datos));
    } catch (err) {
      const r = repartirError(err, CAMPOS, POR_CODIGO);
      setErrores(r.campos);
      setGeneral(r.general);
    } finally {
      setGuardando(false);
    }
  }

  return (
    <PanelLateral
      abierto={abierto}
      titulo={usuario ? 'Editar usuario' : 'Registrar usuario'}
      descripcion={usuario ? `${usuario.nombres} ${usuario.apellidos}${esPropio ? ' (tú)' : ''}` : 'Todos los campos son obligatorios.'}
      alCerrar={alCerrar}
      bloqueado={guardando}
      acciones={
        <>
          <Boton variante="secundario" onClick={alCerrar} disabled={guardando}>Cancelar</Boton>
          <Boton onClick={() => guardar()} cargando={guardando}>{guardando ? 'Guardando…' : 'Guardar'}</Boton>
        </>
      }
    >
      <form onSubmit={guardar} noValidate className={estilos.formulario}>
        {!usuario && (
          <Alerta tipo="info" titulo="Contraseña inicial">
            Al registrar, el sistema genera una contraseña aleatoria de 10 caracteres (letras y números). Se mostrará una sola vez
            para que se la entregues al usuario, que deberá cambiarla en su primer ingreso.
          </Alerta>
        )}
        {general && <Alerta tipo="error" titulo="No se pudo guardar">{general}</Alerta>}
        <div className={estilos.dosColumnas}>
          <CampoTexto
            etiqueta="Código universitario"
            inputMode="numeric"
            placeholder="10 dígitos"
            value={f.codigoUniversitario}
            onChange={(e) => cambiar('codigoUniversitario', soloDigitos(e.target.value, 10))}
            error={errores.codigoUniversitario}
          />
          <CampoTexto
            etiqueta="DNI"
            inputMode="numeric"
            placeholder="8 dígitos"
            value={f.dni}
            onChange={(e) => cambiar('dni', soloDigitos(e.target.value, 8))}
            error={errores.dni}
          />
        </div>
        <CampoTexto etiqueta="Nombres" maxLength={60} value={f.nombres} onChange={(e) => cambiar('nombres', e.target.value)} error={errores.nombres} ayuda="Solo letras y espacios." />
        <CampoTexto etiqueta="Apellidos" maxLength={80} value={f.apellidos} onChange={(e) => cambiar('apellidos', e.target.value)} error={errores.apellidos} ayuda="Solo letras y espacios." />
        <CampoTexto etiqueta="Correo" type="email" maxLength={100} placeholder="nombre@gmail.com" value={f.correo} onChange={(e) => cambiar('correo', e.target.value)} error={errores.correo} />
        <Selector
          etiqueta="Tipo de usuario"
          opciones={TIPOS_USUARIO}
          value={f.tipo}
          onChange={(e) => cambiar('tipo', e.target.value)}
          error={errores.tipo}
          disabled={esPropio}
          ayuda={esPropio ? 'No puedes cambiar tu propio tipo de usuario.' : AYUDA_TIPO[f.tipo as TipoUsuario]}
        />
        {nuevoBibliotecario && (
          <Alerta tipo="aviso" titulo="Bibliotecario">Tendrá acceso completo a la gestión de la biblioteca.</Alerta>
        )}
        {dejaDeSerBibliotecario && (
          <Alerta tipo="info">
            Dejará de ser bibliotecario. Solo es posible si no tiene préstamos activos ni reservas pendientes y si queda al menos otro
            bibliotecario activo.
          </Alerta>
        )}
      </form>
    </PanelLateral>
  );
}
