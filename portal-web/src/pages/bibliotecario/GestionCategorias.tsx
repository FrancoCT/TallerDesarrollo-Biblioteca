import { useState, type FormEvent } from 'react';
import { Pencil, Plus, Power, PowerOff, RotateCcw, Tags } from 'lucide-react';
import { mensajeDe } from '../../api/cliente';
import { actualizarCategoria, cambiarEstadoCategoria, listarCategorias, registrarCategoria } from '../../api/servicios';
import type { Categoria } from '../../api/tipos';
import { Alerta, Boton, CampoArea, CampoTexto, Cargando, EstadoVacio, Insignia, Modal, PanelLateral, Tabla, type Columna } from '../../components/ui';
import { hayErrores, repartirError, type Errores } from '../../utils/errores';
import { useAviso } from '../../utils/useAviso';
import { useCarga } from '../../utils/useCarga';
import estilos from './Gestion.module.css';

const CAMPOS = ['nombre', 'descripcion'] as const;
type Campo = (typeof CAMPOS)[number];

// CategoriaRequest de ms-libros: nombre 3–50, descripción hasta 200
function validar(nombre: string, descripcion: string): Errores<Campo> {
  const n = nombre.trim();
  return {
    nombre: !n ? 'El nombre es obligatorio' : n.length < 3 || n.length > 50 ? 'El nombre debe tener entre 3 y 50 caracteres' : undefined,
    descripcion: descripcion.trim().length > 200 ? 'La descripción admite hasta 200 caracteres' : undefined,
  };
}

const NOTA_INACTIVA = 'Una categoría inactiva no admite libros nuevos; los libros que ya tiene se mantienen.';

export default function GestionCategorias() {
  const { datos, error, cargando, recargar } = useCarga(() => listarCategorias(false), []);
  const { aviso, mostrar } = useAviso();

  const [editando, setEditando] = useState<Categoria | null>(null);
  const [abierto, setAbierto] = useState(false);
  const [nombre, setNombre] = useState('');
  const [descripcion, setDescripcion] = useState('');
  const [errores, setErrores] = useState<Errores<Campo>>({});
  const [general, setGeneral] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);

  const [cambio, setCambio] = useState<Categoria | null>(null);
  const [cambiando, setCambiando] = useState(false);
  const [errorCambio, setErrorCambio] = useState<string | null>(null);

  function abrir(c: Categoria | null) {
    setEditando(c);
    setNombre(c?.nombre ?? '');
    setDescripcion(c?.descripcion ?? '');
    setErrores({});
    setGeneral(null);
    setAbierto(true);
  }

  async function guardar(e?: FormEvent) {
    e?.preventDefault();
    if (guardando) return;
    const nuevos = validar(nombre, descripcion);
    setErrores(nuevos);
    setGeneral(null);
    if (hayErrores(nuevos)) return;
    setGuardando(true);
    const cuerpo = { nombre: nombre.trim(), descripcion: descripcion.trim() || null };
    try {
      const c = editando ? await actualizarCategoria(editando.catCodigo, cuerpo) : await registrarCategoria(cuerpo);
      setAbierto(false);
      mostrar('exito', editando ? 'Cambios guardados' : 'Categoría registrada', <>«{c.nombre}».</>);
      recargar();
    } catch (err) {
      // 409 CATEGORIA_DUPLICADA va en el campo nombre (la BD no distingue mayúsculas ni tildes)
      const r = repartirError(err, CAMPOS, { CATEGORIA_DUPLICADA: 'nombre' });
      setErrores(r.campos);
      setGeneral(r.general);
    } finally {
      setGuardando(false);
    }
  }

  async function confirmarCambio() {
    if (!cambio || cambiando) return;
    setCambiando(true);
    setErrorCambio(null);
    try {
      const c = await cambiarEstadoCategoria(cambio.catCodigo, !cambio.estado);
      setCambio(null);
      mostrar('exito', c.estado ? 'Categoría activada' : 'Categoría desactivada', <>«{c.nombre}».{!c.estado && <> {NOTA_INACTIVA}</>}</>);
      recargar();
    } catch (e) {
      setErrorCambio(mensajeDe(e));
    } finally {
      setCambiando(false);
    }
  }

  const columnas: Columna<Categoria>[] = [
    { clave: 'nombre', titulo: 'Nombre', principal: true, celda: (c) => c.nombre },
    { clave: 'descripcion', titulo: 'Descripción', celda: (c) => c.descripcion || <span className="texto-secundario">—</span> },
    { clave: 'estado', titulo: 'Estado', celda: (c) => (c.estado ? <Insignia tono="verde">Activa</Insignia> : <Insignia tono="marron">Inactiva</Insignia>) },
    {
      clave: 'acciones',
      titulo: 'Acciones',
      alinear: 'derecha',
      celda: (c) => (
        <span className={estilos.acciones}>
          <Boton tamano="sm" variante="terciario" icono={<Pencil aria-hidden="true" />} onClick={() => abrir(c)} aria-label={`Editar ${c.nombre}`}>Editar</Boton>
          <Boton
            tamano="sm"
            variante="terciario"
            icono={c.estado ? <PowerOff aria-hidden="true" /> : <Power aria-hidden="true" />}
            onClick={() => {
              setErrorCambio(null);
              setCambio(c);
            }}
            aria-label={`${c.estado ? 'Desactivar' : 'Activar'} ${c.nombre}`}
          >
            {c.estado ? 'Desactivar' : 'Activar'}
          </Boton>
        </span>
      ),
    },
  ];

  return (
    <div className={estilos.pagina}>
      <div className={estilos.barra}>
        <p className={estilos.introduccion}>{NOTA_INACTIVA}</p>
        <Boton className={estilos.accionPrincipal} icono={<Plus aria-hidden="true" />} onClick={() => abrir(null)}>Registrar categoría</Boton>
      </div>

      {aviso}

      {cargando && !datos && <Cargando tipo="filas" cantidad={4} etiqueta="Cargando categorías…" />}
      {error && (
        <Alerta tipo="error" titulo="No pudimos cargar las categorías" accion={<Boton tamano="sm" variante="secundario" icono={<RotateCcw aria-hidden="true" />} onClick={recargar}>Reintentar</Boton>}>
          {error}
        </Alerta>
      )}
      {datos && datos.length === 0 && <EstadoVacio icono={<Tags />} titulo="Aún no hay categorías" />}
      {datos && datos.length > 0 && <Tabla descripcion="Categorías" columnas={columnas} filas={datos} claveFila={(c) => c.catCodigo} />}

      <PanelLateral
        abierto={abierto}
        titulo={editando ? 'Editar categoría' : 'Registrar categoría'}
        alCerrar={() => setAbierto(false)}
        bloqueado={guardando}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setAbierto(false)} disabled={guardando}>Cancelar</Boton>
            <Boton onClick={() => guardar()} cargando={guardando}>{guardando ? 'Guardando…' : 'Guardar'}</Boton>
          </>
        }
      >
        <form onSubmit={guardar} noValidate className={estilos.formulario}>
          {general && <Alerta tipo="error" titulo="No se pudo guardar">{general}</Alerta>}
          <CampoTexto
            etiqueta="Nombre *"
            maxLength={50}
            value={nombre}
            onChange={(e) => {
              setNombre(e.target.value);
              setErrores((x) => ({ ...x, nombre: undefined }));
            }}
            error={errores.nombre}
            ayuda="Entre 3 y 50 caracteres. No se distingue entre mayúsculas ni tildes."
            autoFocus
          />
          <CampoArea
            etiqueta="Descripción"
            maxLength={200}
            value={descripcion}
            onChange={(e) => {
              setDescripcion(e.target.value);
              setErrores((x) => ({ ...x, descripcion: undefined }));
            }}
            error={errores.descripcion}
          />
        </form>
      </PanelLateral>

      <Modal
        abierto={cambio !== null}
        titulo={cambio?.estado ? 'Desactivar categoría' : 'Activar categoría'}
        icono={cambio?.estado ? <PowerOff /> : <Power />}
        alCerrar={() => setCambio(null)}
        bloqueado={cambiando}
        acciones={
          <>
            <Boton variante="secundario" onClick={() => setCambio(null)} disabled={cambiando}>Cancelar</Boton>
            <Boton variante={cambio?.estado ? 'peligro' : 'principal'} onClick={confirmarCambio} cargando={cambiando}>
              {cambiando ? 'Guardando…' : cambio?.estado ? 'Desactivar' : 'Activar'}
            </Boton>
          </>
        }
      >
        {cambio && (
          <>
            <p>{cambio.estado ? '¿Desactivar' : '¿Activar'} la categoría <strong>{cambio.nombre}</strong>?</p>
            <p className="texto-secundario">{NOTA_INACTIVA}</p>
            {errorCambio && <Alerta tipo="error" titulo="No se pudo cambiar el estado">{errorCambio}</Alerta>}
          </>
        )}
      </Modal>
    </div>
  );
}
