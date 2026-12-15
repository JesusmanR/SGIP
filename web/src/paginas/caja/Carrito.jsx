import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { hoyISO, sumarDias } from '../../servicios/fechas.js'
import { useMiPlan } from '../../hooks/useMiPlan.js'
import { incluye } from '../../servicios/plan.js'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import { esEncargo, faltante, nombreDe, precioDe, tieneEncargo } from './venta.js'

// Tipos de descuento que admite el servidor: porcentaje o valor en pesos.
const TIPOS = [['PORCENTAJE', '%'], ['PESOS', '$']]

/** Par de controles «tipo + valor» para escribir un descuento. */
function SelectorDeDescuento({ id, etiqueta, etiquetaTipo, tipo, valor, alCambiarTipo, alCambiarValor, descritoPor }) {
  return (
    <span className="caja-descuento">
      <select
        aria-label={etiquetaTipo} aria-describedby={descritoPor} value={tipo}
        onChange={(e) => alCambiarTipo(e.target.value)} className="caja-entrada caja-descuento-tipo"
      >
        {TIPOS.map(([v, texto]) => <option key={v} value={v}>{texto}</option>)}
      </select>
      <input
        type="text" inputMode="decimal" autoComplete="off" aria-label={etiqueta} aria-describedby={descritoPor} id={id} value={valor}
        onChange={(e) => alCambiarValor(e.target.value)} className="caja-entrada caja-descuento-valor"
      />
    </span>
  )
}

/** Celda de producto de una línea: nombre, avisos de faltante y, si falta existencia, la opción de venderlo como encargo. */
function Producto({ linea, alCambiar }) {
  const conEncargos = incluye(useMiPlan(), 'ENCARGOS')
  const nombre = nombreDe(linea)
  const falta = faltante(linea)
  const hoy = hoyISO()
  return (
    <span className="caja-producto">
      <strong>{nombre}</strong>
      <span className="sub-linea">
        {`${linea.producto.codigo}${linea.producto.presentacion ? ` · ${linea.producto.presentacion}` : ''}`}
      </span>
      {linea.tope != null && <span className="sub-linea">Cotizadas: {linea.tope}. No se pueden agregar más.</span>}
      {linea.encargo && <InsigniaEstado tono="aviso" bloque>Encargo</InsigniaEstado>}
      {falta > 0 && !linea.encargo && (
        <>
          <span className="caja-falta">Hay {Math.max(0, linea.producto.existencia)} en existencia; faltan {falta}.</span>
          {conEncargos && <button type="button" className="boton secundario menudo" onClick={() => alCambiar(linea.clave, { encargo: true })}>
            Vender como encargo
          </button>}
        </>
      )}
      {linea.encargo && (
        <button type="button" className="enlace" onClick={() => alCambiar(linea.clave, { encargo: false })}>
          Ya no es encargo
        </button>
      )}
      {esEncargo(linea) && (
        <label className="caja-fecha">
          <span>Entrega estimada</span>
          <input
            type="date" aria-label={`Entrega estimada de ${nombre}`} value={linea.entregaEstimada}
            min={hoy} max={sumarDias(hoy, 365)} className="caja-entrada"
            onChange={(e) => alCambiar(linea.clave, { entregaEstimada: e.target.value })}
          />
        </label>
      )}
    </span>
  )
}

/**
 * Las líneas de la venta. El precio es el del servidor y no se edita; lo que el
 * cajero cambia es la cantidad, el descuento (que pide autorización) y el encargo.
 * Los importes son la vista previa: el definitivo lo calcula el servidor al cobrar.
 */
export default function Carrito({
  lineas, vista, alCambiar, alQuitar, descuentoTotal, alCambiarDescuentoTotal, motivoEncargo, alCambiarMotivo,
}) {
  if (lineas.length === 0) {
    return (
      <div className="caja-carrito">
        <p className="caja-vacio">Escanea o busca un producto para empezar la venta.</p>
      </div>
    )
  }

  // Cada línea se une a su cálculo de la vista previa (por clave) y se dibuja en la tabla con estas columnas.
  const filas = lineas.map((l) => ({ ...l, calculo: vista.lineas.find((x) => x.clave === l.clave) }))
  const columnas = [
    { clave: 'producto', titulo: 'Producto', principal: true, clase: 'caja-linea-producto', render: (l) => <Producto linea={l} alCambiar={alCambiar} /> },
    {
      clave: 'cantidad', titulo: 'Cantidad', clase: 'caja-linea-cantidad',
      render: (l) => (
        <input
          type="text" inputMode="numeric" autoComplete="off" aria-label={`Cantidad de ${nombreDe(l)}`}
          value={l.cantidad} className="caja-entrada caja-cantidad"
          onChange={(e) => alCambiar(l.clave, { cantidad: e.target.value })}
        />
      ),
    },
    { clave: 'precio', titulo: 'Precio (sin impuestos)', numerica: true, clase: 'caja-linea-precio', render: (l) => PESOS.format(precioDe(l)) },
    {
      clave: 'descuento', titulo: 'Descuento', clase: 'caja-linea-descuento',
      render: (l) => (
        <SelectorDeDescuento
          etiqueta={`Descuento de ${nombreDe(l)}`} etiquetaTipo={`Tipo de descuento de ${nombreDe(l)}`} tipo={l.descuentoTipo} valor={l.descuentoValor}
          alCambiarTipo={(descuentoTipo) => alCambiar(l.clave, { descuentoTipo })}
          alCambiarValor={(descuentoValor) => alCambiar(l.clave, { descuentoValor })}
        />
      ),
    },
    { clave: 'total', titulo: 'Total con impuestos', numerica: true, clase: 'caja-linea-total', render: (l) => (l.calculo ? PESOS.format(l.calculo.total) : '—') },
    {
      clave: 'quitar', titulo: 'Quitar', clase: 'caja-linea-quitar',
      render: (l) => (
        <button type="button" className="boton secundario menudo" aria-label={`Quitar ${nombreDe(l)}`} onClick={() => alQuitar(l.clave)}>
          Quitar
        </button>
      ),
    },
  ]

  return (
    <div className="caja-carrito">
      <TablaOTarjetas etiqueta="Productos de la venta" columnas={columnas} filas={filas} claveFila={(l) => l.clave} />
      <div className="caja-pie-carrito">
        {tieneEncargo(lineas) && (
          <Campo etiqueta="Motivo del encargo">
            <input
              type="text" maxLength={200} autoComplete="off" value={motivoEncargo}
              className="caja-entrada" onChange={(e) => alCambiarMotivo(e.target.value)}
            />
          </Campo>
        )}
        <div className="caja-descuento-total">
          {/* Se resta de la base antes de los impuestos (decisión del usuario, 2026-12-05): el total baja más que el descuento. */}
          <div className="caja-descuento-total-rotulo">
            <label htmlFor="caja-descuento-total">Descuento de toda la compra</label>
            <p id="caja-descuento-total-nota" className="caja-descuento-total-nota">Se descuenta antes de los impuestos.</p>
          </div>
          <SelectorDeDescuento
            id="caja-descuento-total" descritoPor="caja-descuento-total-nota"
            etiqueta="Descuento de toda la compra" etiquetaTipo="Tipo de descuento de toda la compra"
            tipo={descuentoTotal.tipo} valor={descuentoTotal.valor}
            alCambiarTipo={(tipo) => alCambiarDescuentoTotal({ ...descuentoTotal, tipo })}
            alCambiarValor={(valor) => alCambiarDescuentoTotal({ ...descuentoTotal, valor })}
          />
        </div>
      </div>
    </div>
  )
}
