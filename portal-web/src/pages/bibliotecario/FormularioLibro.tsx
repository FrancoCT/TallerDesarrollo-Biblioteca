import { useState, type FormEvent } from 'react';
import { actualizarLibro, registrarLibro } from '../../api/servicios';
import type { Categoria, LibroCatalogo, LibroRequest } from '../../api/tipos';
import { Alerta, Boton, CampoTexto, PanelLateral, Selector } from '../../components/ui';
import { hayErrores, repartirError, type Errores } from '../../utils/errores';
import { hoyLima, plural } from '../../utils/formato';
import { errorIsbn, soloDigitos } from '../../utils/validacion';
import estilos from './Gestion.module.css';

const CAMPOS = ['isbn', 'titulo', 'autor', 'editorial', 'anio', 'catCodigo', 'stockTotal', 'ubicacion'] as const;
type Campo = (typeof CAMPOS)[number];
type Formulario = Record<Campo, string>;

// Códigos de negocio de ms-libros que corresponden a un campo
const POR_CODIGO: Partial<Record<string, Campo>> = {
  ISBN_INVALIDO: 'isbn',
  ISBN_DUPLICADO: 'isbn',
  ANIO_INVALIDO: 'anio',
  UBICACION_INVALIDA: 'ubicacion',
  CATEGORIA_INACTIVA: 'catCodigo',
  CATEGORIA_NO_ENCONTRADA: 'catCodigo',
  RN08: 'stockTotal',
};

const UBICACION = /^[A-Z0-9-]{3,20}$/;

function desde(libro: LibroCatalogo | null): Formulario {
  return {
    isbn: libro?.isbn ?? '',
    titulo: libro?.titulo ?? '',
    autor: libro?.autor ?? '',
    editorial: libro?.editorial ?? '',
    anio: libro ? String(libro.anio) : '',
    catCodigo: libro ? String(libro.catCodigo) : '',
    stockTotal: libro ? String(libro.stockTotal) : '1',
    ubicacion: libro?.ubicacion ?? '',
  };
}

// Mismas reglas que LibroRequest y LibroGestionService de ms-libros
function validar(f: Formulario, minimoStock: number): Errores<Campo> {
  const anioActual = Number(hoyLima().slice(0, 4));
  const anio = Number(f.anio);
  const stock = Number(f.stockTotal);
  return {
    isbn: errorIsbn(f.isbn),
    titulo: !f.titulo.trim() ? 'El título es obligatorio' : f.titulo.trim().length > 150 ? 'El título admite hasta 150 caracteres' : undefined,
    autor: !f.autor.trim() ? 'El autor es obligatorio' : f.autor.trim().length > 100 ? 'El autor admite hasta 100 caracteres' : undefined,
    editorial: f.editorial.trim().length > 80 ? 'La editorial admite hasta 80 caracteres' : undefined,
    anio: !f.anio ? 'El año es obligatorio' : anio < 1900 || anio > anioActual ? `El año debe estar entre 1900 y ${anioActual}` : undefined,
    catCodigo: !f.catCodigo ? 'La categoría es obligatoria' : undefined,
    stockTotal: !f.stockTotal
      ? 'El stock total es obligatorio'
      : stock < 1 || stock > 999
        ? 'El stock total debe estar entre 1 y 999'
        : stock < minimoStock
          ? `No puede ser menor que los ${minimoStock} ejemplares prestados o reservados`
          : undefined,
    ubicacion: f.ubicacion && !UBICACION.test(f.ubicacion)
      ? 'La ubicación debe tener de 3 a 20 caracteres en mayúsculas, dígitos o guiones (ej. EST-04-B)'
      : undefined,
  };
}

interface Props {
  abierto: boolean;
  /** null = registrar; un libro = editar */
  libro: LibroCatalogo | null;
  categorias: Categoria[];
  alCerrar: () => void;
  alGuardar: (libro: LibroCatalogo, nuevo: boolean) => void;
}

export default function FormularioLibro({ abierto, libro, categorias, alCerrar, alGuardar }: Props) {
  const [f, setF] = useState<Formulario>(() => desde(libro));
  const [errores, setErrores] = useState<Errores<Campo>>({});
  const [general, setGeneral] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);
  const prestados = libro ? libro.stockTotal - libro.stockDisponible : 0;

  // Solo las categorías activas; al editar se conserva la actual aunque esté inactiva
  const opciones = categorias
    .filter((c) => c.estado || c.catCodigo === libro?.catCodigo)
    .map((c) => ({ valor: String(c.catCodigo), texto: c.estado ? c.nombre : `${c.nombre} (inactiva)` }));

  const cambiar = (campo: Campo, valor: string) => {
    setF((actual) => ({ ...actual, [campo]: valor }));
    setErrores((e) => ({ ...e, [campo]: undefined }));
  };

  async function guardar(e?: FormEvent) {
    e?.preventDefault();
    if (guardando) return;
    const nuevos = validar(f, prestados);
    setErrores(nuevos);
    setGeneral(null);
    if (hayErrores(nuevos)) return;

    const datos: LibroRequest = {
      isbn: f.isbn,
      titulo: f.titulo.trim(),
      autor: f.autor.trim(),
      editorial: f.editorial.trim() || null,
      anio: Number(f.anio),
      catCodigo: Number(f.catCodigo),
      stockTotal: Number(f.stockTotal),
      ubicacion: f.ubicacion || null,
    };
    setGuardando(true);
    try {
      const guardado = libro ? await actualizarLibro(libro.libCodigo, datos) : await registrarLibro(datos);
      alGuardar(guardado, !libro);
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
      titulo={libro ? 'Editar libro' : 'Registrar libro'}
      descripcion={libro ? libro.titulo : 'Los campos con * son obligatorios.'}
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
        {general && <Alerta tipo="error" titulo="No se pudo guardar">{general}</Alerta>}
        <CampoTexto
          etiqueta="ISBN *"
          inputMode="numeric"
          placeholder="13 dígitos"
          value={f.isbn}
          onChange={(e) => cambiar('isbn', soloDigitos(e.target.value, 13))}
          error={errores.isbn}
          ayuda="ISBN-13: se comprueba el dígito verificador."
        />
        <CampoTexto etiqueta="Título *" maxLength={150} value={f.titulo} onChange={(e) => cambiar('titulo', e.target.value)} error={errores.titulo} />
        <CampoTexto etiqueta="Autor *" maxLength={100} value={f.autor} onChange={(e) => cambiar('autor', e.target.value)} error={errores.autor} />
        <CampoTexto etiqueta="Editorial" maxLength={80} value={f.editorial} onChange={(e) => cambiar('editorial', e.target.value)} error={errores.editorial} />
        <div className={estilos.dosColumnas}>
          <CampoTexto
            etiqueta="Año *"
            inputMode="numeric"
            placeholder={hoyLima().slice(0, 4)}
            value={f.anio}
            onChange={(e) => cambiar('anio', soloDigitos(e.target.value, 4))}
            error={errores.anio}
          />
          <CampoTexto
            etiqueta="Stock total *"
            inputMode="numeric"
            value={f.stockTotal}
            onChange={(e) => cambiar('stockTotal', soloDigitos(e.target.value, 3))}
            error={errores.stockTotal}
            ayuda={
              libro
                ? `Hay ${plural(prestados, 'ejemplar prestado o reservado', 'ejemplares prestados o reservados')}; el total no puede ser menor.`
                : 'Entre 1 y 999. Al registrar, todos quedan disponibles.'
            }
          />
        </div>
        <Selector
          etiqueta="Categoría *"
          vacio="Elige una categoría"
          opciones={opciones}
          value={f.catCodigo}
          onChange={(e) => cambiar('catCodigo', e.target.value)}
          error={errores.catCodigo}
          ayuda="Solo se muestran las categorías activas."
        />
        <CampoTexto
          etiqueta="Ubicación"
          placeholder="EST-04-B"
          value={f.ubicacion}
          onChange={(e) => cambiar('ubicacion', e.target.value.toUpperCase().replace(/\s/g, '').slice(0, 20))}
          error={errores.ubicacion}
          ayuda="Estante: mayúsculas, dígitos y guiones (3 a 20)."
        />
      </form>
    </PanelLateral>
  );
}
