import { Link } from 'react-router'
import EncabezadoPagina from '../componentes/comun/EncabezadoPagina.jsx'
import EstadoError from '../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../componentes/comun/EstadoSinPermiso.jsx'
import InsigniaEstado from '../componentes/comun/InsigniaEstado.jsx'
import ResumenCifras from '../componentes/comun/ResumenCifras.jsx'
import TablaOTarjetas from '../componentes/comun/TablaOTarjetas.jsx'
import TarjetaSeccion from '../componentes/comun/TarjetaSeccion.jsx'
import ActividadReciente from '../componentes/ActividadReciente.jsx'
import AnilloInventario from '../componentes/AnilloInventario.jsx'
import Bienvenida, { useBienvenida } from '../componentes/Bienvenida.jsx'
import GraficoMovimiento from '../componentes/GraficoMovimiento.jsx'
import GraficoVentas from '../componentes/GraficoVentas.jsx'
import { useDatos } from '../hooks/useDatos.js'
import { api } from '../servicios/api.js'
import { NUMERO, PESOS, fechaCorta, pesosAbreviados } from '../servicios/formato.js'
import { estadoDeCarga } from '../servicios/estadosCarga.js'
import { saludoSegunHora } from '../servicios/saludo.js'
import { esAdministrador, leerSesion } from '../servicios/sesion.js'
import '../estilos/panel.css'

/**
 * Panel de indicadores (P-02).
 *
 * «Dar en una sola vista el estado del inventario y las alertas que
 * exigen decisión. Es la primera pantalla tras el acceso del
 * administrador.» Eso último manda sobre todo lo demás: lo que esté
 * arriba es lo que va a decidir la jornada.
 *
 * Cubre RF-35, RF-49, RF-50 y RF-57 en su parte de lectura, con CU-24
 * como caso de uso.
 *
 * ## Qué muestra y qué no
 *
 * Solo lo que `GET /api/v1/panel` entrega: existencias, capital al
 * costo, la última carga de precios, los cruces del umbral y el
 * movimiento de inventario, más la gráfica de ventas y la actividad
 * reciente, que piden sus propios datos. El diseño de referencia
 * (pantalla 08) trae además caja y reportes; el backend no los tiene
 * todavía y aquí no se fingen.
 *
 * El panel es del administrador: trae el capital al costo, que los
 * demás roles no ven. Por eso quien no lo es recibe «sin permiso» sin
 * que la pantalla llegue a pedir nada.
 *
 * ## Los tres estados que el mockup pide
 *
 *   · Cargando: esqueletos en el sitio de los números, no un «cargando»
 *     centrado, para que el contenido aparezca dentro de una silueta
 *     que ya está y la pantalla no salte.
 *   · Sin datos: todo en cero y un mensaje que orienta. No es un error.
 *   · Sin cargas de precios: la tarjeta invita a configurar un
 *     proveedor en lugar de mostrar una tarjeta vacía.
 *
 * ## Las dos reglas de interfaz
 *
 *   · Importes en pesos con separador de miles de punto (`PESOS`).
 *   · Agotadas en rojo corporativo y críticas en ámbar, y las dos con
 *     el rótulo escrito: esos colores son casi el mismo gris —ver la
 *     nota de `tokens.css`— y una cifra que solo se distinga por el tono
 *     no comunica nada a quien no lo distinga.
 */

/** Cuántas unidades pendientes empiezan a merecer su propia línea. */
const PENDIENTES_VISIBLES = 1

const SUBTITULO = 'Esto es lo que está pasando con tu negocio hoy.'

/** Puerta del panel: solo el administrador lo ve; los demás roles reciben «sin permiso» sin pedir nada al servidor. */
export default function Panel() {
  const [darBienvenida, ocultarBienvenida] = useBienvenida()
  if (!esAdministrador()) {
    return (
      <div className="contenido panel-pagina">
        <EncabezadoPagina titulo="Panel" />
        <EstadoSinPermiso />
      </div>
    )
  }
  return (
    <>
      {darBienvenida && <Bienvenida alCerrar={ocultarBienvenida} />}
      <PanelAdministrador darBienvenida={darBienvenida} />
    </>
  )
}

/** Pide `GET /panel` en una sola llamada y pinta los tres estados: cargando (esqueleto), error/sin permiso y datos (o vacío). */
function PanelAdministrador({ darBienvenida }) {
  const { datos: panel, cargando, error, sinPermiso, recargar } = useDatos(() => api.panel())

  if (cargando && !panel) return <Esqueleto />

  if (sinPermiso || error) {
    return (
      <div className="contenido panel-pagina">
        <EncabezadoPagina etiqueta="Resumen general" titulo="Panel" subtitulo={SUBTITULO} />
        {sinPermiso
          ? <EstadoSinPermiso />
          : <EstadoError error={error} alReintentar={recargar} />}
      </div>
    )
  }

  // Con datos: se separan las cinco partes de la respuesta (cifras, críticas, última carga, cruces del umbral y movimientos).
  const { cifras, criticas, ultimaCarga, cruces, movimientos } = panel
  const vacio = cifras.referenciasActivas === 0

  return (
    <div className="contenido panel-pagina">
      <EncabezadoPagina
        etiqueta="Resumen general"
        titulo={saludoSegunHora(new Date(), leerSesion()?.nombre)}
        subtitulo={SUBTITULO}
      />

      {/* La bienvenida ya invita a agregar productos: los dos avisos a la vez dirían lo mismo. */}
      {vacio && !darBienvenida && (
        <p className="aviso" role="status">
          Todavía no hay referencias en el catálogo. En cuanto registres la
          primera, aquí verás su existencia, su valor y su movimiento.{' '}
          <Link to="/catalogo">Ir al catálogo</Link>
        </p>
      )}

      <ResumenCifras
        etiqueta="Indicadores"
        cifras={[
          {
            rotulo: 'Referencias activas', icono: 'box', tonoIcono: 'morado', valor: NUMERO.format(cifras.referenciasActivas),
            pie: cifras.altasDeLaSemana > 0
              ? `${NUMERO.format(cifras.altasDeLaSemana)} esta semana`
              : 'sin altas esta semana',
          },
          {
            rotulo: 'Existencia crítica', icono: 'trend', tonoIcono: 'naranja', valor: NUMERO.format(cifras.enExistenciaCritica),
            tono: 'aviso', pie: 'Requieren reposición',
          },
          {
            rotulo: 'Agotadas', icono: 'close', tonoIcono: 'naranja', valor: NUMERO.format(cifras.agotadas),
            tono: 'peligro', pie: 'Sin unidades disponibles',
          },
          {
            rotulo: 'Capital en inventario', icono: 'cash', tonoIcono: 'verde', valor: pesosAbreviados(cifras.capitalAlCosto),
            pie: `Al costo · ${PESOS.format(cifras.capitalAlCosto)}`,
          },
        ]}
      />

      {cifras.unidadesPendientes >= PENDIENTES_VISIBLES && (
        <p className="aviso" role="status">
          El capital no incluye{' '}
          <strong>{NUMERO.format(cifras.unidadesPendientes)} unidades</strong>{' '}
          comprometidas en ventas sin existencia: una referencia en negativo
          vale cero, no menos que cero, y su deuda se cuenta aparte.
        </p>
      )}

      <div className="panel-fila-principal">
        <GraficoVentas />
        <AnilloInventario cifras={cifras} />
      </div>

      <div className="panel-rejilla">
        <TarjetaSeccion
          className="panel-criticas"
          titulo="Existencia crítica"
          acciones={criticas.length > 0 && (
            // Sin nada por debajo del mínimo no hay «todas» que ver: el enlace llevaría a un catálogo
            // filtrado y vacío. El nombre accesible empieza por el texto visible (WCAG 2.5.3).
            <Link to="/catalogo?estado=CRITICO" aria-label="Ver todas las existencias críticas">Ver todas</Link>
          )}
        >
          {criticas.length === 0 ? (
            <p className="vacio-tarjeta">
              Ninguna referencia por debajo de su mínimo.{' '}
              {vacio ? 'Aún no hay catálogo que vigilar.' : 'Nada que reponer hoy.'}
            </p>
          ) : (
            <TablaOTarjetas
              etiqueta="Referencias por debajo de su mínimo"
              filas={criticas}
              claveFila={(p) => p.productoId}
              columnas={COLUMNAS_CRITICAS}
            />
          )}
        </TarjetaSeccion>

        <TarjetaSeccion titulo="Última carga de precios">

          {!ultimaCarga ? (
            <p className="vacio-tarjeta">
              Sin cargas de precios registradas. Para importar una lista hace
              falta un proveedor con su correspondencia de columnas.{' '}
              <Link to="/importar">Configurar un proveedor</Link>
            </p>
          ) : (
            <>
              <p className="carga-proveedor">{ultimaCarga.proveedor}</p>
              <p className="carga-detalle">
                {fechaCorta(ultimaCarga.fecha)}
                {' · '}
                {NUMERO.format(ultimaCarga.leidos)}{' '}
                {ultimaCarga.leidos === 1 ? 'registro' : 'registros'}
              </p>
              <p>
                <InsigniaEstado tono={estadoDeCarga(ultimaCarga.estado).tono}>
                  {estadoDeCarga(ultimaCarga.estado).rotulo}
                </InsigniaEstado>
              </p>

              <dl className="carga-cifras">
                <div>
                  <dt>aplicados</dt>
                  <dd className="numero">{NUMERO.format(ultimaCarga.aceptados)}</dd>
                </div>
                <div>
                  <dt>rechazados</dt>
                  <dd className="numero">{NUMERO.format(ultimaCarga.rechazados)}</dd>
                </div>
                <div>
                  <dt>cruzaron el umbral</dt>
                  <dd className="numero">{NUMERO.format(cruces.length)}</dd>
                </div>
              </dl>

              {ultimaCarga.estado === 'VALIDADA' && (
                <p className="aviso" role="status">
                  Esta carga está validada y sin aplicar: no ha cambiado ningún
                  costo todavía. <Link to="/importar">Revisarla y decidir</Link>
                </p>
              )}

              {cruces.length > 0 && <Cruces cruces={cruces} />}
            </>
          )}
        </TarjetaSeccion>
      </div>

      <TarjetaSeccion titulo="Movimiento de inventario" descripcion="Últimos 30 días">
        <GraficoMovimiento dias={movimientos} />
      </TarjetaSeccion>

      <ActividadReciente />
    </div>
  )
}

/**
 * La tabla corta de lo que hay que reponer. En celular cada fila pasa
 * a tarjeta con el rótulo de cada dato, que es lo que permite leerla sin
 * desplazarse de lado.
 */
const COLUMNAS_CRITICAS = [
  {
    clave: 'nombre', titulo: 'Producto', principal: true,
    render: (p) => (
      <>
        <Link to={`/catalogo?producto=${p.productoId}`}>{p.nombre}</Link>
        <span className="codigo">{p.codigo}</span>
      </>
    ),
  },
  { clave: 'existencia', titulo: 'Existencia', numerica: true, render: (p) => NUMERO.format(p.existencia) },
  { clave: 'existenciaMinima', titulo: 'Mínimo', numerica: true, render: (p) => NUMERO.format(p.existenciaMinima) },
  {
    clave: 'estadoStock', titulo: 'Estado',
    render: (p) => (
      <InsigniaEstado tono={p.estadoStock === 'AGOTADO' ? 'peligro' : 'aviso'}>
        {p.estadoStock === 'AGOTADO' ? 'Agotado' : 'Crítico'}
      </InsigniaEstado>
    ),
  },
  {
    clave: 'proveedor', titulo: 'Proveedor',
    render: (p) => (
      <>
        {p.proveedor}
        {p.contactoProveedor && <span className="codigo">{p.contactoProveedor}</span>}
      </>
    ),
  },
]

/**
 * El aviso de las referencias que cambiaron de tratamiento tributario
 * (RF-35).
 *
 * Va en ámbar y no en rojo: cruzar el umbral no es un error, es una
 * consecuencia legítima de un costo que subió, y el artículo 424 es
 * quien decide. Lleva el precio de antes y el de después porque es lo
 * que permite decidir si el salto compensa.
 */
function Cruces({ cruces }) {
  return (
    <div className="aviso umbral-aviso" role="status">
      <p>
        <strong>
          {NUMERO.format(cruces.length)}{' '}
          {cruces.length === 1 ? 'referencia' : 'referencias'}
        </strong>{' '}
        {cruces.length === 1 ? 'cambió' : 'cambiaron'} de tratamiento tributario
        tras esta carga.
      </p>
      <ul className="umbral-lista">
        {cruces.map((c) => (
          <li key={c.productoId}>
            <span className="codigo-inline">{c.codigo}</span> {c.nombre}
            {': '}
            {PESOS.format(c.precioAntes)} → {PESOS.format(c.precioDespues)}
            {', '}
            {c.tratamientoAntes === 'EXCLUIDO'
              ? 'ahora se factura con IVA'
              : 'ahora se factura excluido'}
          </li>
        ))}
      </ul>
    </div>
  )
}

/**
 * La pantalla mientras llega la respuesta.
 *
 * Repite la silueta —cuatro tarjetas de cifra y dos bloques—. `aria-busy`
 * y el texto oculto son para quien no ve los esqueletos: un bloque gris
 * no anuncia que algo está en camino.
 */
function Esqueleto() {
  return (
    <div className="contenido panel-pagina" aria-busy="true">
      <EncabezadoPagina etiqueta="Resumen general" titulo="Panel" subtitulo={SUBTITULO} />
      <p className="oculto-visualmente" role="status">Cargando los indicadores…</p>

      <ResumenCifras
        aria-hidden="true"
        cifras={[0, 1, 2, 3].map(() => ({
          rotulo: <span className="hueso hueso-rotulo" />,
          valor: <span className="hueso hueso-cifra" />,
          pie: <span className="hueso hueso-pie" />,
        }))}
      />

      <div className="panel-fila-principal" aria-hidden="true">
        <section className="tarjeta">
          <span className="hueso hueso-titulo" />
          <span className="hueso hueso-grafica" />
        </section>
        <section className="tarjeta">
          <span className="hueso hueso-titulo" />
          <span className="hueso hueso-grafica" />
        </section>
      </div>

      <div className="panel-rejilla" aria-hidden="true">
        <section className="tarjeta">
          <span className="hueso hueso-titulo" />
          <span className="hueso hueso-fila" />
          <span className="hueso hueso-fila" />
          <span className="hueso hueso-fila" />
        </section>
        <section className="tarjeta">
          <span className="hueso hueso-titulo" />
          <span className="hueso hueso-fila" />
          <span className="hueso hueso-fila" />
        </section>
      </div>

      <section className="tarjeta" aria-hidden="true">
        <span className="hueso hueso-titulo" />
        <span className="hueso hueso-actividad" />
      </section>
    </div>
  )
}
