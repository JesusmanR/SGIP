import { fechaDia } from '../../servicios/fechas.js'
import { PESOS } from '../../servicios/formato.js'
import { esImpuestoAlConsumo } from '../impuestos/tributos.js'
import '../../estilos/caja.css'

/** Una fila «rótulo ... importe» del recibo. */
const fila = (rotulo, valor, clase = '') => (
  <p className={`recibo-fila ${clase}`.trim()}>{rotulo}<span className="cifra">{PESOS.format(valor)}</span></p>
)

/** El impuesto de una línea con su nombre: «IVA» o «INC». Sin impuesto no se dice nada. */
const impuestoDeLinea = (l) => {
  if (!(l.iva > 0)) return ''
  return ` · ${esImpuestoAlConsumo(l.claseImpuesto, l.iva) ? 'INC' : 'IVA'} ${PESOS.format(l.iva)}`
}

/**
 * El recibo de la venta, sobrio y fácil de cambiar: el diseño definitivo lo hará el
 * usuario más adelante. Todos los importes son los que devolvió el servidor al
 * registrar la venta; la pantalla no recalcula nada aquí. Sale por la impresora de
 * tirilla de 80 mm (ver `@media print` en caja.css) y no sustituye a la factura
 * electrónica.
 *
 * `iva` e `inc` llegan ya separados (IVA solo de las líneas IVA): aquí no se resta nada. La fila
 * «Impuesto al consumo» sale solo cuando hay; la de «IVA» sale siempre, salvo cuando todo el impuesto
 * de la venta es INC (IVA en 0 con INC): entonces «IVA $0» solo confundiría.
 *
 * `logo` es la URL (de blob) del logo de la empresa, o `null`. El `alt` va vacío: el nombre
 * de la empresa está escrito justo debajo y un lector de pantalla lo leería dos veces.
 */
export default function ReciboImprimible({ recibo, logo = null }) {
  const { empresa, domicilio } = recibo
  const fecha = recibo.fecha ?? ''
  return (
    <article className="recibo" aria-label="Recibo de venta">
      <header className="recibo-cabecera">
        {logo && <img className="recibo-logo" alt="" src={logo} />}
        <p className="recibo-empresa">{empresa.nombre}</p>
        {empresa.nit && <p>{empresa.tipoDocumento ?? 'NIT'} {empresa.nit}</p>}
        {empresa.direccion && <p>{empresa.direccion}</p>}
        {empresa.telefono && <p>Tel. {empresa.telefono}</p>}
      </header>

      <div className="recibo-datos">
        <p>Venta {recibo.consecutivo}</p>
        <p>{fechaDia(fecha.slice(0, 10))} {fecha.slice(11, 16)}</p>
        <p>Cajero: {recibo.cajero}</p>
        <p>Cliente: {recibo.cliente ? `${recibo.cliente.nombre}` : 'Consumidor final'}</p>
      </div>

      <ul className="recibo-lineas">
        {recibo.lineas.map((l, i) => (
          <li key={i}>
            <p className="recibo-linea-nombre">
              <span>{l.nombre}</span>
              <span className="cifra">{PESOS.format(l.total)}</span>
            </p>
            <p className="recibo-linea-detalle">
              {l.cantidad} × {PESOS.format(l.precioUnitario)}
              {l.descuento > 0 ? ` · descuento ${PESOS.format(l.descuento)}` : ''}
              {impuestoDeLinea(l)}
            </p>
            {l.encargo && (
              <p className="recibo-marca">Encargo — entrega estimada: {fechaDia(l.entregaEstimada)}</p>
            )}
          </li>
        ))}
      </ul>

      <div className="recibo-totales">
        {fila('Subtotal', recibo.subtotal)}
        {recibo.descuento > 0 && fila('Descuento', recibo.descuento, 'recibo-descuento')}
        {!(recibo.iva === 0 && recibo.inc > 0) && fila('IVA', recibo.iva)}
        {recibo.inc > 0 && fila('Impuesto al consumo', recibo.inc)}
        {fila('Total', recibo.total, 'recibo-total')}
      </div>

      {recibo.porCobrar ? (
        <p className="recibo-marca">Por cobrar en la entrega</p>
      ) : (
        <div className="recibo-pagos">
          {recibo.pagos.map((p, i) => (
            <div key={i}>
              {fila(p.medio, p.monto)}
              {p.recibido && p.recibido !== p.monto ? fila('Recibido', p.recibido) : null}
              {p.referencia && <p className="recibo-linea-detalle">Ref. {p.referencia}</p>}
            </div>
          ))}
          {recibo.cambio > 0 && fila('Cambio', recibo.cambio)}
        </div>
      )}

      {domicilio && (
        <p className="recibo-marca">
          Domicilio: {domicilio.direccion}, {domicilio.ciudad} · {domicilio.telefono} · Recibe: {domicilio.recibe}
        </p>
      )}
      <p className="recibo-pie">Este recibo no es una factura electrónica.</p>
    </article>
  )
}
