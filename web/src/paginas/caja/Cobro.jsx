import { useEffect, useId, useState } from 'react'
import Campo from '../../componentes/comun/Campo.jsx'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import { puedeCobrar } from './venta.js'

const ENTERO = /^\d{1,12}$/
// Contador para dar una clave única a cada pago agregado.
let consecutivo = 0

/** «Consumidor final» o «Nombre · CC 123»; el cliente de una cotización no trae el tipo de documento. */
function textoDelCliente(cliente) {
  if (!cliente) return 'Consumidor final'
  const documento = [cliente.tipoDocumento, cliente.identificacion].filter(Boolean).join(' ')
  return [cliente.nombre, documento].filter(Boolean).join(' · ')
}

/** Suma los montos de los pagos (opcionalmente solo los que cumplan el filtro). */
const sumar = (pagos, filtro = () => true) => pagos.filter(filtro).reduce((a, p) => a + p.monto, 0)

/**
 * El total y el cobro. Los importes son la vista previa; al registrar la venta el
 * servidor calcula los definitivos y el recibo usa esos.
 *
 * «Cobrar» solo se habilita cuando lo pagado es igual al total, o cuando, sin pagos agregados, el
 * formulario del medio cubre exactamente el total (entonces agrega ese pago y cobra). En contra entrega no
 * hay pagos: se registra para cobrar al entregar. Sin conexión no se cobra nada.
 *
 * Se reutiliza para cobrar un domicilio contra entrega: `titulo` y `rotulo` cambian el
 * encabezado, `desglose={false}` oculta subtotal/IVA/descuento (el saldo por cobrar no los
 * tiene) y `medioSaldoId` es el medio de sistema con el que se paga con saldo a favor.
 *
 * `vista.iva` es todo el impuesto, como en el servidor; la fila «IVA» muestra `iva - inc` y el
 * impuesto al consumo va en su propia fila, solo cuando hay.
 *
 * Con `alCambiarCliente`, junto a «Cobrar» se ve a quién se vende (`cliente`, o «Consumidor final» si es nulo) y
 * «Cambiar» lleva al bloque del cliente. El cobro de un domicilio no lo pasa: ahí el cliente ya no cambia.
 *
 * `antesDelDesglose` va entre el título y los totales: la caja pone ahí «Lo que lleva» (`TicketVenta`). El
 * cobro de un domicilio no tiene carrito y no lo pasa.
 */
export default function Cobro({
  vista, medios, saldo, medioSaldoId = null, pagos, alCambiarPagos, bloqueo, contraEntrega, sinConexion, enviando,
  congelado = false, esperando = false, alCobrar, cargandoMedios = false,
  titulo = 'Resumen de la venta', rotulo = 'Resumen', desglose = true, totalRotulo = 'Total a cobrar',
  cliente = null, alCambiarCliente, antesDelDesglose = null,
}) {
  // Cálculos del cobro: cuánto del saldo a favor queda, qué medios se ofrecen, cuánto se ha pagado y cuánto falta.
  const saldoUsado = sumar(pagos, (p) => p.tipo === 'SALDO_A_FAVOR')
  const saldoDisponible = Math.max(0, saldo - saldoUsado)
  const opciones = medios.filter((m) => m.tipo !== 'SALDO_A_FAVOR' && m.activo !== false)
  const medioDeSaldo = medios.find((m) => m.tipo === 'SALDO_A_FAVOR')
  if (saldoDisponible > 0) opciones.push({ id: medioSaldoId ?? medioDeSaldo?.id ?? null, nombre: 'Saldo a favor', tipo: 'SALDO_A_FAVOR' })

  const total = vista.total
  const inc = vista.inc ?? 0
  const pagado = sumar(pagos)
  const pendiente = Math.max(0, total - pagado)
  const cambio = pagos.reduce((a, p) => a + (p.tipo === 'EFECTIVO' && p.recibido ? Math.max(0, p.recibido - p.monto) : 0), 0)

  const idTitulo = useId()
  const [medioId, setMedioId] = useState(null)
  const [monto, setMonto] = useState(String(pendiente))
  const [recibido, setRecibido] = useState('')
  const [referencia, setReferencia] = useState('')
  const [error, setError] = useState(null)

  // Sugiere lo que falta por pagar: el caso normal es un solo pago por el total.
  // El monto a agregar se rellena con lo que falta por pagar.
  // La referencia de un comprobante es de ese monto: si el total cambia, se escribe otra vez (el «Recibido» puede quedarse).
  useEffect(() => { setMonto(String(pendiente)); setReferencia('') }, [pendiente])

  const medio = opciones.find((m) => String(m.id) === String(medioId)) ?? opciones[0]

  /**
   * Arma el pago que describe el formulario y valida el monto y los datos que pide cada medio (efectivo:
   * recibido; tarjeta/transferencia: referencia; saldo: tope disponible). Devuelve `{ pago }` o `{ error }`.
   */
  function construirPago() {
    if (!medio && cargandoMedios) return { error: 'Cargando medios de pago…' }
    if (!medio) return { error: 'No hay medios de pago activos. Pídele al administrador que los configure.' }
    const valor = monto.trim()
    if (!ENTERO.test(valor) || Number(valor) <= 0) return { error: 'Escribe un monto en pesos enteros mayor que cero.' }
    const importe = Number(valor)
    if (importe > pendiente) return { error: 'El monto no puede pasar de lo que falta por pagar.' }
    const pago = { medioId: medio.id, tipo: medio.tipo, nombre: medio.nombre, monto: importe }
    if (medio.tipo === 'EFECTIVO') {
      const entregado = recibido.trim() === '' ? importe : Number(recibido.trim())
      if (!ENTERO.test(String(entregado))) return { error: 'Escribe lo recibido en pesos enteros.' }
      if (entregado < importe) return { error: 'Lo recibido no alcanza para cubrir el monto.' }
      pago.recibido = entregado
    } else if (medio.tipo === 'TARJETA' || medio.tipo === 'TRANSFERENCIA') {
      if (!referencia.trim()) {
        return { error: medio.tipo === 'TARJETA' ? 'Escribe el número de aprobación.' : 'Escribe la referencia.' }
      }
      pago.referencia = referencia.trim()
    } else if (medio.tipo === 'SALDO_A_FAVOR' && importe > saldoDisponible) {
      return { error: `El saldo a favor disponible es ${PESOS.format(saldoDisponible)}.` }
    }
    return { pago }
  }

  /** «Agregar pago»: suma el pago del formulario a la lista o muestra por qué no se puede. */
  function agregar() {
    setError(null)
    const { pago, error: motivo } = construirPago()
    if (motivo) return setError(motivo)
    alCambiarPagos([...pagos, { ...pago, clave: `pago-${++consecutivo}` }])
    setRecibido('')
    setReferencia('')
  }

  // Venta con un clic: sin pagos agregados, el formulario que cubre exactamente el total ya es el pago.
  // Con pagos parciales o varios medios se sigue usando «Agregar pago».
  const { pago: pagoDelFormulario, error: motivoDelPago } = construirPago()
  const formularioCubreElTotal = pagos.length === 0 && !contraEntrega && total > 0 && pagoDelFormulario?.monto === total
  const pagosParaCobrar = formularioCubreElTotal ? [pagoDelFormulario] : pagos // sin `clave` hasta que se agrega de verdad

  // Con la venta congelada (resultado ambiguo) solo se reintenta: «Cobrar» queda quieto.
  // El botón «Cobrar» usa la misma regla que la pantalla de la caja (`puedeCobrar`).
  const habilitado = puedeCobrar({
    bloqueo, vista, pagos: pagosParaCobrar, contraEntrega, sinConexion, enviando: enviando || congelado || esperando,
  })

  /** Por qué «Cobrar» no se puede pulsar todavía (vacío si nada lo impide). */
  function avisoDeCobro() {
    // Mientras se busca un producto escaneado, el carrito todavía no está completo: eso es lo que se espera.
    if (esperando) return 'Buscando el producto escaneado…'
    if (bloqueo) return bloqueo
    if (sinConexion) return 'Sin conexión: no se puede cobrar.'
    if (habilitado || contraEntrega || total <= 0 || enviando || congelado) return ''
    // Se dice aunque el formulario ya lo muestre como alerta: el formulario puede quedar fuera de la vista y
    // quien mira «Cobrar» apagado necesita el motivo al lado.
    if (pagos.length === 0) return motivoDelPago ?? 'El monto debe ser igual al total, o agrega el pago con «Agregar pago».'
    // El valor ya está a la vista en «Falta por pagar», justo encima: aquí no se repite.
    return 'Agrega el pago que falta para cubrir el total.'
  }
  const mensaje = avisoDeCobro()
  const textoBoton = contraEntrega ? 'Registrar para cobrar en la entrega' : enviando ? 'Cobrando…' : 'Cobrar'

  /** «Cobrar»: si el pago estaba solo en el formulario, lo agrega a la lista y entrega los pagos finales. */
  function cobrar() {
    const aEnviar = formularioCubreElTotal ? [{ ...pagoDelFormulario, clave: `pago-${++consecutivo}` }] : pagos
    if (formularioCubreElTotal) alCambiarPagos(aEnviar)
    alCobrar(aEnviar)
  }

  return (
    <section className="caja-cobro caja-resumen" aria-labelledby={idTitulo}>
      <p className="caja-resumen-rotulo" aria-hidden="true">{rotulo}</p>
      <h2 id={idTitulo} className="caja-resumen-titulo">{titulo}</h2>

      {antesDelDesglose}

      {desglose && (
        <dl className="caja-desglose">
          <div><dt>Subtotal</dt><dd className="cifra">{PESOS.format(vista.subtotal)}</dd></div>
          <div><dt>IVA</dt><dd className="cifra">{PESOS.format(vista.iva - inc)}</dd></div>
          {inc > 0 && <div><dt>Impuesto al consumo</dt><dd className="cifra">{PESOS.format(inc)}</dd></div>}
          <div><dt>Descuento</dt><dd className="cifra">{PESOS.format(vista.descuento)}</dd></div>
        </dl>
      )}

      <div className="caja-total">
        <p className="caja-total-rotulo">{totalRotulo}</p>
        <p className="caja-total-valor cifra" data-testid="total-a-cobrar">{PESOS.format(total)}</p>
      </div>

      {contraEntrega ? (
        <p className="nota">El cliente pagará al recibir el pedido. La mercancía sale de la tienda al registrarlo.</p>
      ) : (
        <fieldset className="caja-congelable" disabled={congelado}>
          <form
            className="caja-pago" aria-label="Agregar pago" noValidate
            onSubmit={(e) => { e.preventDefault(); agregar() }}
          >
            <Campo etiqueta="Medio de pago">
              <select value={medio ? String(medio.id) : ''} onChange={(e) => { setMedioId(e.target.value); setError(null) }}>
                {opciones.map((m) => <option key={`${m.tipo}-${m.id}`} value={String(m.id)}>{m.nombre}</option>)}
              </select>
            </Campo>
            <Campo etiqueta="Monto">
              <input type="text" inputMode="numeric" autoComplete="off" value={monto} onChange={(e) => setMonto(e.target.value)} />
            </Campo>
            {medio?.tipo === 'EFECTIVO' && (
              <Campo etiqueta="Recibido" ayuda="Lo que entrega el cliente, para calcular el cambio.">
                <input type="text" inputMode="numeric" autoComplete="off" value={recibido} onChange={(e) => setRecibido(e.target.value)} />
              </Campo>
            )}
            {medio?.tipo === 'TARJETA' && (
              <Campo etiqueta="N.º de aprobación" ayuda="Del comprobante del datáfono.">
                <input type="text" autoComplete="off" maxLength={60} value={referencia} onChange={(e) => setReferencia(e.target.value)} />
              </Campo>
            )}
            {medio?.tipo === 'TRANSFERENCIA' && (
              <Campo etiqueta="Referencia" ayuda="Del comprobante de la transferencia.">
                <input type="text" autoComplete="off" maxLength={60} value={referencia} onChange={(e) => setReferencia(e.target.value)} />
              </Campo>
            )}
            {error && <p role="alert" className="caja-error-texto">{error}</p>}
            <button type="submit" className="boton secundario" disabled={pendiente === 0}>Agregar pago</button>
          </form>

          {pagos.length > 0 && (
            <ul className="caja-pagos" aria-label="Pagos de la venta">
              {pagos.map((p) => (
                <li key={p.clave}>
                  <span>
                    {p.nombre} <strong className="cifra">{PESOS.format(p.monto)}</strong>
                    {p.recibido && p.recibido !== p.monto ? ` (recibido ${PESOS.format(p.recibido)})` : ''}
                    {p.referencia ? ` · ${p.referencia}` : ''}
                  </span>
                  <button
                    type="button" className="boton secundario menudo" aria-label={`Quitar pago de ${p.nombre}`}
                    onClick={() => alCambiarPagos(pagos.filter((x) => x.clave !== p.clave))}
                  >
                    Quitar
                  </button>
                </li>
              ))}
            </ul>
          )}

          <div role="status">
            {cambio > 0 && (
              <p className="caja-cambio">
                Cambio<strong className="cifra">{PESOS.format(cambio)}</strong>
              </p>
            )}
          </div>
        </fieldset>
      )}

      {/* En escritorio este bloque queda fijo abajo del resumen (caja.css): el cliente, el motivo y «Cobrar»
          siguen a la vista aunque «Lo que lleva» crezca. */}
      <div className="caja-cobrar-bloque">
        {alCambiarCliente && (
          <p className="caja-resumen-cliente">
            <span>Cliente: <strong>{textoDelCliente(cliente)}</strong></span>
            <button type="button" className="boton secundario menudo" aria-label="Cambiar cliente" onClick={alCambiarCliente}>
              Cambiar
            </button>
          </p>
        )}
        {!contraEntrega && total > 0 && (
          <p className="caja-falta-pagar" aria-live="polite">
            Falta por pagar<strong className="cifra">{PESOS.format(pendiente)}</strong>
          </p>
        )}
        {/* Encima del botón, para que se vea aunque el resumen quede cortado abajo. La región existe siempre,
            vacía si no hay nada que decir: así el lector anuncia el cambio. */}
        <p className="caja-total-mensaje" role="status">{mensaje}</p>
        <button type="button" className="boton caja-cobrar" disabled={!habilitado} onClick={cobrar}>{textoBoton}</button>
      </div>
    </section>
  )
}
