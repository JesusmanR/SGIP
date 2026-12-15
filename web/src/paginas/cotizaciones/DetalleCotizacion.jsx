import { useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import Confirmacion from '../../componentes/comun/Confirmacion.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { api, ErrorApi } from '../../servicios/api.js'
import { fechaDia } from '../../servicios/fechas.js'
import { PESOS } from '../../servicios/formato.js'
import { esAdministrador, leerSesion } from '../../servicios/sesion.js'
import { esImpuestoAlConsumo, tarifaComoTexto } from '../impuestos/tributos.js'
import '../../estilos/caja.css'
import '../../estilos/cotizaciones.css'
import EstadoCotizacion from './EstadoCotizacion.jsx'

// Detalle de una cotización: líneas con precios congelados, PDF y anulación (con motivo).
const MOTIVO_MAXIMO = 200 // el límite del servidor

/** El administrador anula cualquiera; el vendedor, solo las que creó. El servidor lo vuelve a decidir. */
function puedeAnular(cotizacion) {
  if (cotizacion.estado !== 'VIGENTE' && cotizacion.estado !== 'VENCIDA') return false
  return esAdministrador() || cotizacion.usuarioId === leerSesion()?.usuarioId
}

/** Si la línea lleva impuesto al consumo (clase INC con impuesto): se rotula «INC 8 %» en vez de «19 %». */
const esInc = (l) => esImpuestoAlConsumo(l.claseImpuesto, l.tarifaIva)

/**
 * Columnas de la tabla; si la cotización venció se agrega el precio de hoy de cada producto para comparar.
 * La columna del impuesto se llama «IVA» salvo que alguna línea lleve INC: entonces «Impuesto», como el PDF.
 */
function columnasDe(vencida, conInc) {
  const base = [
    {
      clave: 'producto', titulo: 'Producto', principal: true,
      render: (l) => (
        <span className="caja-producto">
          <strong>{l.nombre}</strong>
          <span className="sub-linea">{l.codigo}</span>
          {!vencida && !l.disponible && <span className="caja-falta">No disponible</span>}
        </span>
      ),
    },
    { clave: 'cantidad', titulo: 'Cantidad', numerica: true, render: (l) => l.cantidad },
    { clave: 'precio', titulo: 'Precio (sin impuestos)', numerica: true, render: (l) => PESOS.format(l.precioUnitario) },
    {
      clave: 'iva', titulo: conInc ? 'Impuesto' : 'IVA', numerica: true,
      render: (l) => (
        <span>
          {PESOS.format(l.valorIva)}
          <span className="sub-linea">{`${esInc(l) ? 'INC ' : ''}${tarifaComoTexto(l.tarifaIva)}`}</span>
        </span>
      ),
    },
    { clave: 'total', titulo: 'Total', numerica: true, render: (l) => PESOS.format(Number(l.subtotal) + Number(l.valorIva)) },
  ]
  if (!vencida) return base
  return [...base, {
    clave: 'hoy', titulo: 'Precio de hoy', numerica: true,
    render: (l) => (l.disponible && l.precioHoy != null
      ? PESOS.format(l.precioHoy)
      : <span className="caja-falta">No disponible</span>),
  }]
}

/** Una cotización con sus líneas y totales (los del servidor), el PDF y, si corresponde, la anulación. */
export default function DetalleCotizacion() {
  const { id } = useParams()
  // Se lee la cotización por el id de la URL; `anulada` guarda la versión devuelta tras anularla para mostrarla sin recargar.
  const lectura = useDatos(() => api.cotizacion(id), [id])
  const [anulada, setAnulada] = useState(null)
  const [anulando, setAnulando] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [motivo, setMotivo] = useState('')
  const [errorMotivo, setErrorMotivo] = useState('')
  const [bajando, setBajando] = useState(false)
  const [fallo, setFallo] = useState(null)
  const raiz = useRef(null)
  const botonAnular = useRef(null)
  const campoMotivo = useRef(null)

  if (lectura.cargando && !lectura.datos) return <div className="contenido seccion-caja seccion-cotizaciones"><EstadoCarga mensaje="Cargando la cotización…" /></div>
  if (lectura.sinPermiso) return <div className="contenido seccion-caja seccion-cotizaciones"><EstadoSinPermiso /></div>
  if (lectura.error && !lectura.datos) {
    return (
      <div className="contenido seccion-caja seccion-cotizaciones">
        <EstadoError error={lectura.error} alReintentar={lectura.recargar} />
        <p><Link to="/cotizaciones">Volver a cotizaciones</Link></p>
      </div>
    )
  }

  // Con datos: se muestra la cotización leída (o la recién anulada).
  const c = anulada?.id === lectura.datos.id ? anulada : lectura.datos
  const vencida = c.estado === 'VENCIDA'

  /** Descarga el PDF de la cotización con el token de la sesión. */
  async function descargar() {
    setBajando(true)
    setFallo(null)
    try {
      await api.descargarCotizacionPdf(c.id)
    } catch (error) {
      // Un fallo de red trae el texto del navegador (en inglés): solo se muestra lo que dijo el servidor.
      setFallo(error instanceof ErrorApi && error.message ? error.message : 'No se pudo descargar la cotización.')
    } finally {
      setBajando(false)
    }
  }

  /** Anula la cotización: exige un motivo, llama a la API y muestra la versión anulada; si falla, recarga el estado real. */
  async function anular() {
    const texto = motivo.trim()
    if (!texto) {
      setErrorMotivo('Escribe el motivo de la anulación.')
      campoMotivo.current?.focus()
      return
    }
    setEnviando(true)
    setFallo(null)
    try {
      setAnulada(await api.anularCotizacion(c.id, texto))
      setAnulando(false)
      setMotivo('')
    } catch (error) {
      setFallo(error.message || 'No se pudo anular la cotización.')
      setAnulando(false)
      // El estado pudo cambiar desde otra caja: se vuelve a leer para mostrar lo vigente.
      setAnulada(null)
      lectura.recargar()
    } finally {
      setEnviando(false)
    }
  }

  const acciones = (
    <>
      <button type="button" className="boton secundario" disabled={bajando} onClick={descargar}>Descargar PDF</button>
      {puedeAnular(c) && !anulando && (
        <button
          ref={botonAnular} type="button" className="boton secundario cotizacion-anular"
          onClick={() => { setAnulando(true); setErrorMotivo(''); setFallo(null) }}
        >
          Anular cotización
        </button>
      )}
      <Link to="/cotizaciones" className="boton secundario">Volver</Link>
    </>
  )

  return (
    <div className="contenido seccion-caja seccion-cotizaciones" ref={raiz} tabIndex={-1}>
      <EncabezadoPagina
        titulo={`Cotización ${c.numero}`}
        subtitulo={`Emitida el ${fechaDia(c.fechaEmision)}. Vence: ${fechaDia(c.fechaVencimiento)}.`}
        acciones={acciones}
      />

      <div className="cotizacion-estado-fila">
        <EstadoCotizacion estado={c.estado} />
        {vencida && (
          <p className="nota">Esta cotización venció. Al cobrarla en la caja se usan los precios de hoy.</p>
        )}
        {c.estado === 'CONVERTIDA' && <p className="nota">Ya se cobró en la caja y no se puede usar otra vez.</p>}
      </div>

      <div aria-live="polite">
        {anulada && !fallo && <Aviso tipo="exito">Cotización anulada.</Aviso>}
        {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}
      </div>

      {anulando && (
        <Confirmacion
          pregunta={`¿Anular la cotización ${c.numero}?`}
          detalle="Ya no se podrá cobrar en la caja. Para cotizar otra vez hay que crear una nueva."
          textoConfirmar="Sí, anular" textoCancelar="Cancelar" enviando={enviando}
          alConfirmar={anular} alCancelar={() => setAnulando(false)} focoEstable={raiz}
          volverA={(accion) => (accion === 'cancelar' ? botonAnular.current : undefined)}
        >
          <Campo etiqueta="Motivo de la anulación" motivo={errorMotivo} rol="alert">
            <input
              ref={campoMotivo} type="text" maxLength={MOTIVO_MAXIMO} autoComplete="off" value={motivo} disabled={enviando}
              onChange={(e) => { setMotivo(e.target.value); setErrorMotivo('') }}
            />
          </Campo>
        </Confirmacion>
      )}

      <section className="cotizacion-ficha" aria-label="Datos de la cotización">
        <dl>
          <div>
            <dt>Cliente</dt>
            <dd>
              {c.clienteNombre}
              {c.clienteIdentificacion && <span className="sub-linea">{c.clienteIdentificacion}</span>}
            </dd>
          </div>
          <div><dt>Creada por</dt><dd>{c.creadaPor}</dd></div>
          {c.observaciones && <div><dt>Observaciones</dt><dd>{c.observaciones}</dd></div>}
          {c.estado === 'CONVERTIDA' && c.ventaNumero && <div><dt>Cobrada en</dt><dd>{`Venta ${c.ventaNumero}`}</dd></div>}
          {c.estado === 'ANULADA' && <div><dt>Motivo de la anulación</dt><dd>{c.motivoAnulacion}</dd></div>}
        </dl>
      </section>

      <TablaOTarjetas etiqueta="Productos de la cotización" columnas={columnasDe(vencida, c.lineas.some(esInc))} filas={c.lineas} claveFila={(l) => l.productoId} />

      <dl className="cotizacion-totales">
        <div><dt>Subtotal</dt><dd className="cifra" data-testid="subtotal-cotizacion">{PESOS.format(c.subtotal)}</dd></div>
        {/* El servidor ya separa: `iva` es solo el IVA e `inc` el impuesto al consumo (nulo si no hay). */}
        <div><dt>IVA</dt><dd className="cifra" data-testid="iva-cotizacion">{PESOS.format(c.iva)}</dd></div>
        {Number(c.inc) > 0 && (
          <div><dt>Impuesto al consumo</dt><dd className="cifra" data-testid="inc-cotizacion">{PESOS.format(c.inc)}</dd></div>
        )}
        <div className="cotizacion-total"><dt>Total</dt><dd className="cifra" data-testid="total-cotizacion">{PESOS.format(c.total)}</dd></div>
      </dl>
    </div>
  )
}
