import { useEffect, useState, type ReactNode } from 'react';
import { Bookmark, BookMarked, ChartBar, Library, LogIn, Mail, SearchX, Trash2 } from 'lucide-react';
import type { PrestamoItem } from '../api/tipos';
import { InsigniaPrestamo, InsigniaRol } from '../components/Estados';
import Logo from '../components/Logo';
import Portada from '../components/Portada';
import {
  Alerta, Boton, CampoArea, CampoTexto, Cargando, DURACION_EXITO, EstadoVacio, GraficoBarras, Insignia, Modal, Paginacion,
  PanelLateral, Selector, Tabla, Tarjeta, type Columna,
} from '../components/ui';
import { fecha } from '../utils/formato';
import estilos from './GuiaEstilo.module.css';

// Paleta de tokens.css: nombre, valor, uso y contraste del texto que va encima
const PALETA = [
  { token: '--verde-900', hex: '#1F4D36', uso: 'Títulos, texto sobre verde claro, menú activo', texto: '--blanco', contraste: '9,7:1' },
  { token: '--verde-700', hex: '#2F7A55', uso: 'Botón principal, enlaces, foco', texto: '--blanco', contraste: '5,2:1' },
  { token: '--verde-300', hex: '#A8D5BA', uso: 'Bordes activos, anillo de foco, ilustraciones', texto: '--verde-900', contraste: '5,9:1' },
  { token: '--verde-100', hex: '#DCEFE3', uso: 'Insignias Disponible / Activo, fondos de sección', texto: '--verde-900', contraste: '8,1:1' },
  { token: '--verde-50', hex: '#F3F9F5', uso: 'Fondo general de la aplicación', texto: '--negro', contraste: '15,6:1' },
  { token: '--blanco', hex: '#FFFFFF', uso: 'Tarjetas, barra lateral, formularios', texto: '--negro', contraste: '16,7:1' },
  { token: '--amarillo-200', hex: '#F7E7A6', uso: 'Avisos: vence pronto, libro por recoger', texto: '--amarillo-600', contraste: '5,0:1' },
  { token: '--amarillo-600', hex: '#7A5C00', uso: 'Texto o icono sobre amarillo (afinado desde #B8860B)', texto: '--blanco', contraste: '6,3:1' },
  { token: '--marron-100', hex: '#EFE4D6', uso: 'Ubicación, etiquetas, estado Devuelto', texto: '--marron-600', contraste: '5,2:1' },
  { token: '--marron-600', hex: '#7A5634', uso: 'Botón terciario, acentos, iconos de libro', texto: '--blanco', contraste: '6,5:1' },
  { token: '--negro', hex: '#1E1E1E', uso: 'Texto principal', texto: '--blanco', contraste: '16,7:1' },
  { token: '--gris-600', hex: '#5B6460', uso: 'Texto secundario', texto: '--blanco', contraste: '6,1:1' },
  { token: '--borde', hex: '#DDE8E1', uso: 'Bordes de tarjetas y tablas', texto: '--negro', contraste: '13,3:1' },
  { token: '--rojo-100', hex: '#F8DEDA', uso: 'Fondo de errores y "Vencido"', texto: '--rojo-700', contraste: '4,9:1' },
  { token: '--rojo-700', hex: '#A63D2F', uso: 'Errores, "Vencido", botón de peligro', texto: '--blanco', contraste: '6,3:1' },
];

const PRESTAMOS_EJEMPLO: PrestamoItem[] = [
  { preCodigo: 1, codigoRecojo: 'R-000011', libCodigo: 2, titulo: 'Clean Code', estado: 'ACTIVO', fechaSolicitud: '2026-10-27T18:00:00', fechaLimiteRecojo: '2026-10-29T18:00:00', fechaPrestamo: '2026-10-28T10:00:00', fechaVencimiento: '2026-11-20', fechaDevolucion: null, diasRetraso: 0, vencido: false },
  { preCodigo: 2, codigoRecojo: 'R-000012', libCodigo: 5, titulo: 'The Clean Coder', estado: 'ACTIVO', fechaSolicitud: '2026-10-19T12:00:00', fechaLimiteRecojo: '2026-10-21T12:00:00', fechaPrestamo: '2026-10-20T09:30:00', fechaVencimiento: '2026-10-31', fechaDevolucion: null, diasRetraso: 0, vencido: false },
  { preCodigo: 3, codigoRecojo: 'R-000013', libCodigo: 3, titulo: 'Refactoring', estado: 'ACTIVO', fechaSolicitud: '2026-10-09T08:00:00', fechaLimiteRecojo: '2026-10-11T08:00:00', fechaPrestamo: '2026-10-10T16:00:00', fechaVencimiento: '2026-10-17', fechaDevolucion: null, diasRetraso: 0, vencido: true },
  { preCodigo: 4, codigoRecojo: null, libCodigo: 4, titulo: 'Domain-Driven Design', estado: 'DEVUELTO', fechaSolicitud: '2026-09-01T11:00:00', fechaLimiteRecojo: null, fechaPrestamo: '2026-09-01T11:00:00', fechaVencimiento: '2026-09-08', fechaDevolucion: '2026-09-07T12:00:00', diasRetraso: 0, vencido: false },
];

const COLUMNAS: Columna<PrestamoItem>[] = [
  { clave: 'libro', titulo: 'Libro', celda: (p) => p.titulo, principal: true },
  { clave: 'prestamo', titulo: 'Fecha de préstamo', celda: (p) => (p.fechaPrestamo ? fecha(p.fechaPrestamo) : '—') },
  { clave: 'vencimiento', titulo: 'Vencimiento', celda: (p) => (p.fechaVencimiento ? fecha(p.fechaVencimiento) : '—') },
  { clave: 'estado', titulo: 'Estado', celda: (p) => <InsigniaPrestamo prestamo={p} /> },
];

function Seccion({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <section className={estilos.seccion}>
      <h2>{titulo}</h2>
      {children}
    </section>
  );
}

export default function GuiaEstilo() {
  const [pagina, setPagina] = useState(1);
  const [modal, setModal] = useState(false);
  const [panel, setPanel] = useState(false);
  const [temporal, setTemporal] = useState(0);
  const [categoria, setCategoria] = useState('');
  const [descripcion, setDescripcion] = useState('Libros de diseño y buenas prácticas.');

  useEffect(() => {
    document.title = 'Guía de estilo · Biblioteca Universitaria';
  }, []);

  return (
    <div className={estilos.pantalla}>
      <header className={estilos.cabecera}>
        <Logo />
        <div>
          <h1>Guía de estilo</h1>
          <p className="texto-secundario">Paleta, tipografía y componentes del portal. Predominan el verde y el blanco.</p>
        </div>
      </header>

      <Seccion titulo="Paleta">
        <div className={estilos.paleta}>
          {PALETA.map((c) => (
            <div key={c.token} className={estilos.color}>
              <div className={estilos.muestra} style={{ background: `var(${c.token})`, color: `var(${c.texto})` }}>
                Aa
              </div>
              <div className={estilos.colorDatos}>
                <code>{c.token}</code>
                <span className={estilos.hex}>{c.hex}</span>
                <span className="texto-secundario">{c.uso}</span>
                <span className={estilos.contraste}>Texto {c.texto.slice(2)}: {c.contraste}</span>
              </div>
            </div>
          ))}
        </div>
      </Seccion>

      <Seccion titulo="Tipografía">
        <Tarjeta>
          <div className={estilos.tipografia}>
            <p className={estilos.muestraTitulo1}>Lora · Título de página</p>
            <h2>Lora · Título de sección</h2>
            <h3>Lora · Título de tarjeta</h3>
            <p>Inter · Texto normal. Consulta el catálogo, solicita libros y revisa tus préstamos desde cualquier lugar.</p>
            <p className="texto-secundario">Inter · Texto secundario para fechas, ayudas y descripciones.</p>
            <p><a href="#tipografia">Enlace de ejemplo</a></p>
          </div>
        </Tarjeta>
      </Seccion>

      <Seccion titulo="Botones">
        <Tarjeta>
          <div className={estilos.fila}>
            <Boton icono={<LogIn aria-hidden="true" />}>Principal</Boton>
            <Boton variante="secundario">Secundario</Boton>
            <Boton variante="terciario">Terciario</Boton>
            <Boton variante="peligro" icono={<Trash2 aria-hidden="true" />}>Peligro</Boton>
          </div>
          <div className={estilos.fila}>
            <Boton disabled>Deshabilitado</Boton>
            <Boton variante="secundario" disabled>Deshabilitado</Boton>
            <Boton cargando>Guardando…</Boton>
            <Boton tamano="sm" icono={<Bookmark aria-hidden="true" />}>Pequeño</Boton>
            <Boton tamano="sm" variante="secundario">Pequeño</Boton>
          </div>
          <p className="texto-secundario">Usa Tab para ver el anillo de foco verde 300.</p>
        </Tarjeta>
      </Seccion>

      <Seccion titulo="Insignias de estado">
        <Tarjeta>
          <div className={estilos.fila}>
            <Insignia tono="verde">Activo</Insignia>
            <Insignia tono="verde">2 de 3 disponibles</Insignia>
            <Insignia tono="amarillo">Vence pronto</Insignia>
            <Insignia tono="amarillo">Pendiente</Insignia>
            <Insignia tono="rojo">Vencido</Insignia>
            <Insignia tono="rojo">Agotado</Insignia>
            <Insignia tono="marron">Devuelto</Insignia>
          </div>
        </Tarjeta>
      </Seccion>

      <Seccion titulo="Insignias de rol">
        <Tarjeta>
          <div className={estilos.fila}>
            <InsigniaRol rol="ALUMNO" />
            <InsigniaRol rol="DOCENTE" />
            <InsigniaRol rol="BIBLIOTECARIO" />
          </div>
          <p className="texto-secundario">Se usan en la ficha del usuario de la barra superior; son distintas de las de estado.</p>
        </Tarjeta>
      </Seccion>

      <Seccion titulo="Alertas">
        <div className={estilos.columna}>
          <Alerta tipo="exito" titulo="Solicitud registrada">Recoge tu libro antes del 01/11/2026 04:30 p. m.</Alerta>
          <Alerta tipo="aviso" titulo="Tienes una sanción activa">Podrás pedir préstamos nuevamente desde el 02/11/2026.</Alerta>
          <Alerta tipo="error" titulo="No pudimos ingresar">Correo o contraseña incorrectos.</Alerta>
          <Alerta tipo="info">Servicio no disponible, intente nuevamente en unos minutos.</Alerta>
        </div>
      </Seccion>

      <Seccion titulo="Formulario con error">
        <Tarjeta className={estilos.formulario}>
          <CampoTexto etiqueta="Correo" icono={<Mail />} defaultValue="ana.rios@" error="El correo no tiene un formato válido" />
          <CampoTexto etiqueta="Contraseña" type="password" defaultValue="secreto1" ayuda="Entre 8 y 72 caracteres, con al menos una letra y un número." />
          <CampoTexto etiqueta="Campo deshabilitado" disabled defaultValue="2021000002" />
          <Boton bloque>Guardar</Boton>
        </Tarjeta>
      </Seccion>

      <Seccion titulo="Tabla de ejemplo">
        <p className="texto-secundario">En el celular cada fila se convierte en una tarjeta apilada.</p>
        <Tabla descripcion="Préstamos de ejemplo" columnas={COLUMNAS} filas={PRESTAMOS_EJEMPLO} claveFila={(p) => p.preCodigo} />
        <Paginacion pagina={pagina} totalPaginas={4} alCambiar={setPagina} />
      </Seccion>

      <Seccion titulo="Tarjetas y portadas">
        <div className={estilos.tarjetas}>
          <Tarjeta titulo="Préstamos activos" icono={<BookMarked />}>
            <p className={estilos.numero}>2 <span className="texto-secundario">de 3</span></p>
          </Tarjeta>
          <Tarjeta titulo="Portadas generadas" icono={<Library />}>
            <div className={estilos.fila}>
              <Portada titulo="Clean Code" codigo={0} />
              <Portada titulo="The Clean Coder" codigo={1} />
              <Portada titulo="Refactoring" codigo={2} />
              <Portada titulo="Domain Driven Design" codigo={3} />
            </div>
          </Tarjeta>
        </div>
      </Seccion>

      <Seccion titulo="Cargando (esqueletos)">
        <Cargando tipo="libros" cantidad={2} />
      </Seccion>

      <Seccion titulo="Estado vacío y modal">
        <EstadoVacio
          icono={<SearchX />}
          titulo="No encontramos libros"
          mensaje="Prueba con otra palabra del título, el autor o el ISBN."
          accion={<Boton variante="secundario" onClick={() => setModal(true)}>Abrir modal de ejemplo</Boton>}
        />
        <Modal
          abierto={modal}
          titulo="Solicitar libro"
          icono={<Bookmark />}
          alCerrar={() => setModal(false)}
          acciones={
            <>
              <Boton variante="secundario" onClick={() => setModal(false)}>Cancelar</Boton>
              <Boton onClick={() => setModal(false)}>Confirmar solicitud</Boton>
            </>
          }
        >
          <p>Vas a solicitar <strong>Clean Code</strong>. Tendrás 48 horas para recogerlo.</p>
        </Modal>
      </Seccion>

      <Seccion titulo="Componentes de gestión (bibliotecario)">
        <Tarjeta className={estilos.formulario}>
          <Selector
            etiqueta="Categoría"
            vacio="Elige una categoría"
            opciones={[{ valor: '1', texto: 'Ingeniería de Software' }, { valor: '2', texto: 'Programación' }]}
            value={categoria}
            onChange={(e) => setCategoria(e.target.value)}
            ayuda="Solo se muestran las categorías activas."
          />
          <Selector etiqueta="Selector con error" vacio="Elige una opción" opciones={[]} error="La categoría es obligatoria" />
          <CampoArea etiqueta="Descripción" maxLength={200} value={descripcion} onChange={(e) => setDescripcion(e.target.value)} ayuda="Hasta 200 caracteres." />
          <div className={estilos.fila}>
            <Boton variante="secundario" onClick={() => setPanel(true)}>Abrir panel lateral</Boton>
            <Boton variante="secundario" onClick={() => setTemporal((n) => n + 1)}>Mostrar alerta que se cierra sola</Boton>
          </div>
          {temporal > 0 && (
            <Alerta key={temporal} tipo="exito" titulo="Préstamo N.º 12 registrado" duracion={DURACION_EXITO} alCerrar={() => setTemporal(0)}>
              Desaparece sola a los 5 segundos o al cerrarla.
            </Alerta>
          )}
        </Tarjeta>
        <Tarjeta titulo="Gráfico de barras (CSS)" icono={<ChartBar />}>
          <GraficoBarras
            descripcion="Ejemplo de libros más prestados"
            barras={[
              { clave: 1, etiqueta: 'Clean Code', valor: 8 },
              { clave: 2, etiqueta: 'Ingeniería del software', valor: 5 },
              { clave: 3, etiqueta: 'Design Patterns', valor: 3 },
              { clave: 4, etiqueta: 'Refactoring', valor: 1 },
            ]}
          />
        </Tarjeta>
        <PanelLateral
          abierto={panel}
          titulo="Registrar libro"
          descripcion="Panel lateral de ejemplo para formularios."
          alCerrar={() => setPanel(false)}
          acciones={
            <>
              <Boton variante="secundario" onClick={() => setPanel(false)}>Cancelar</Boton>
              <Boton onClick={() => setPanel(false)}>Guardar</Boton>
            </>
          }
        >
          <CampoTexto etiqueta="Título *" defaultValue="Clean Architecture" />
          <CampoTexto etiqueta="ISBN *" defaultValue="9780134494167" error="Ya existe un libro con el ISBN 9780134494167" />
        </PanelLateral>
      </Seccion>
    </div>
  );
}
