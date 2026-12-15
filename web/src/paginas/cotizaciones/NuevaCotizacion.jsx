import { useMemo, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import { api } from '../../servicios/api.js'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import '../../estilos/cotizaciones.css'
import BuscadorProducto from '../caja/BuscadorProducto.jsx'
import { calcularVistaPrevia } from '../caja/calculo.js'
import DatosCliente from '../caja/DatosCliente.jsx'
import {
  agregarProducto, CANTIDAD_MAXIMA, cantidadDe, lineasParaVista, nombreDe, precioDe,
} from '../caja/venta.js'

// Pantalla para crear una cotización: se eligen cliente y productos; el navegador NO manda precios, el servidor los toma y los congela.
const MAXIMO_DE_LINEAS = 200
const MAXIMO_DE_OBSERVACIONES = 400

/** Por qué todavía no se puede guardar, en palabras; null si nada lo impide. */
function bloqueoDe(lineas) {
  if (lineas.length === 0) return 'Agrega al menos un producto.'
  if (lineas.length > MAXIMO_DE_LINEAS) return `Una cotización admite hasta ${MAXIMO_DE_LINEAS} productos.`
  const mala = lineas.find((l) => Number.isNaN(cantidadDe(l)))
  if (mala) return `La cantidad de «${nombreDe(mala)}» debe ser un número entero de 1 a ${CANTIDAD_MAXIMA}.`
  return null
}

/**
 * Una cotización nueva: cliente, productos y observaciones. Los precios los pone el servidor al guardar y
 * se congelan; los totales de aquí son orientativos, hechos con el mismo cálculo de la caja. El servidor
 * también fija la vigencia: se ve en el detalle, al que se va al guardar.
 */
export default function NuevaCotizacion() {
  const navegar = useNavigate()
  const [cliente, setCliente] = useState(null)
  const [lineas, setLineas] = useState([])
  const [observaciones, setObservaciones] = useState('')
  const [guardando, setGuardando] = useState(false)
  const [fallo, setFallo] = useState(null)
  // El estado de React llega un cuadro tarde: este cerrojo frena el segundo clic del mismo instante.
  // `cerrojo` evita guardar dos veces si se pulsa el botón rápido (el estado tarda un render en cambiar).
  const cerrojo = useRef(false)
  const buscador = useRef(null)

  // Vista previa de totales con el mismo cálculo de la caja (`calculo.js`); el valor final lo fija el servidor.
  const vista = useMemo(() => calcularVistaPrevia(lineasParaVista(lineas)), [lineas])
  const bloqueo = bloqueoDe(lineas)

  const agregar = (producto) => setLineas((actuales) => agregarProducto(actuales, producto))
  const cambiarCantidad = (clave, cantidad) =>
    setLineas((actuales) => actuales.map((l) => (l.clave === clave ? { ...l, cantidad } : l)))
  const quitar = (clave) => {
    setLineas((actuales) => actuales.filter((l) => l.clave !== clave))
    buscador.current?.focus()
  }

  /** Guarda la cotización: manda cliente (opcional), productos con cantidades y observaciones, y navega a su detalle. */
  async function guardar() {
    if (cerrojo.current || bloqueo) return
    cerrojo.current = true
    setGuardando(true)
    setFallo(null)
    try {
      const creada = await api.crearCotizacion({
        clienteId: cliente?.id ?? null,
        lineas: lineas.map((l) => ({ productoId: l.producto.id, cantidad: cantidadDe(l) })),
        observaciones: observaciones.trim() || null,
      })
      navegar(`/cotizaciones/${creada.id}`)
    } catch (error) {
      setFallo(error.message || 'No se pudo guardar la cotización.')
      cerrojo.current = false
      setGuardando(false)
    }
  }

  const detalleDeLinea = (l) => vista.lineas.find((x) => x.clave === l.clave)
  const columnas = [
    {
      clave: 'producto', titulo: 'Producto', principal: true, clase: 'caja-linea-producto',
      render: (l) => (
        <span className="caja-producto">
          <strong>{nombreDe(l)}</strong>
          <span className="sub-linea">{l.producto.codigo}{l.producto.presentacion ? ` · ${l.producto.presentacion}` : ''}</span>
        </span>
      ),
    },
    {
      clave: 'cantidad', titulo: 'Cantidad', clase: 'caja-linea-cantidad',
      render: (l) => (
        <input
          type="text" inputMode="numeric" autoComplete="off" aria-label={`Cantidad de ${nombreDe(l)}`}
          value={l.cantidad} className="caja-entrada caja-cantidad"
          onChange={(e) => cambiarCantidad(l.clave, e.target.value)}
        />
      ),
    },
    { clave: 'precio', titulo: 'Precio (sin impuestos)', numerica: true, clase: 'caja-linea-precio', render: (l) => PESOS.format(precioDe(l)) },
    {
      clave: 'total', titulo: 'Total con impuestos', numerica: true, clase: 'caja-linea-total',
      render: (l) => (detalleDeLinea(l) ? PESOS.format(detalleDeLinea(l).total) : '—'),
    },
    {
      clave: 'quitar', titulo: 'Quitar', clase: 'caja-linea-quitar',
      render: (l) => (
        <button type="button" className="boton secundario menudo" aria-label={`Quitar ${nombreDe(l)}`} onClick={() => quitar(l.clave)}>
          Quitar
        </button>
      ),
    },
  ]

  return (
    <div className="contenido seccion-caja seccion-cotizaciones">
      <EncabezadoPagina
        titulo="Nueva cotización"
        subtitulo="Elige el cliente y los productos. Los precios se congelan al guardar."
        acciones={<Link to="/cotizaciones" className="boton secundario">Volver a cotizaciones</Link>}
      />

      <div className="caja-rejilla">
        <div className="caja-columna-principal">
          {/* Las tarjetas van en un div dentro del fieldset, no como hijas directas: ver H-1 en Caja.jsx. */}
          <fieldset className="caja-congelable" disabled={guardando}>
            <div className="caja-secciones">
              <DatosCliente
                cliente={cliente} alCambiarCliente={setCliente} conDomicilio={false}
                descripcion="Quién recibe la cotización. Sin cliente identificado queda a nombre de Consumidor final."
              />
              <TarjetaSeccion numero="02" titulo="Productos" descripcion="Busca por nombre o código y agrega lo que se cotiza.">
                <BuscadorProducto entradaRef={buscador} alAgregar={agregar} />
                {lineas.length === 0
                  ? <p className="caja-vacio">Busca un producto para empezar la cotización.</p>
                  : (
                    <div className="caja-carrito">
                      <TablaOTarjetas etiqueta="Productos de la cotización" columnas={columnas} filas={lineas} claveFila={(l) => l.clave} />
                    </div>
                  )}
              </TarjetaSeccion>
            </div>
          </fieldset>
        </div>

        <div className="caja-columna-resumen">
          <section className="caja-resumen cotizaciones-resumen" aria-labelledby="cotizacion-resumen">
            <h2 id="cotizacion-resumen" className="caja-resumen-titulo">Resumen</h2>
            <dl className="caja-desglose">
              <div><dt>Subtotal</dt><dd className="cifra">{PESOS.format(vista.subtotal)}</dd></div>
              {/* `vista.iva` es todo el impuesto; el INC va en su propia fila, solo cuando hay. */}
              <div><dt>IVA</dt><dd className="cifra">{PESOS.format(vista.iva - vista.inc)}</dd></div>
              {vista.inc > 0 && <div><dt>Impuesto al consumo</dt><dd className="cifra">{PESOS.format(vista.inc)}</dd></div>}
            </dl>
            <div className="caja-total">
              <p className="caja-total-rotulo">Total</p>
              <p className="caja-total-valor cifra" data-testid="total-cotizacion">{PESOS.format(vista.total)}</p>
            </div>
            <p className="nota">Los valores son aproximados; el servidor confirma los precios al guardar.</p>

            <Campo etiqueta="Observaciones" ayuda={`${observaciones.length} de ${MAXIMO_DE_OBSERVACIONES}`}>
              <textarea
                rows={3} maxLength={MAXIMO_DE_OBSERVACIONES} value={observaciones} disabled={guardando}
                onChange={(e) => setObservaciones(e.target.value)}
              />
            </Campo>

            <div role="status">
              {bloqueo && <p className="caja-total-mensaje">{bloqueo}</p>}
            </div>
            {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}
            <button type="button" className="boton caja-cobrar" disabled={Boolean(bloqueo) || guardando} onClick={guardar}>
              {guardando ? 'Guardando…' : 'Guardar cotización'}
            </button>
          </section>
        </div>
      </div>
    </div>
  )
}
