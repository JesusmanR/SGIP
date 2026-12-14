import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { PESOS } from '../../servicios/formato.js'
import { anotaciones } from './ayudas.js'
import '../../estilos/catalogo.css'

/**
 * Un precio con sus anotaciones (RF-32, RF-33), igual en la fila y en la tarjeta.
 *
 * Las anotaciones van juntas, en un renglón que se parte solo, y no una por
 * línea: un precio con tres notas ocupaba cuatro líneas de la fila.
 *
 * `cruza` es el caso que el margen provoca por sí solo: excluido de contado y
 * gravado a crédito, porque el umbral se mide contra el precio de venta.
 * Quien ofrezca el crédito mirando solo el precio se queda corto por el
 * importe del impuesto.
 */
// Precio con sus anotaciones en texto (con IVA o INC, cerca del umbral, escrito a mano...). `anotaciones` en ayudas.js decide cuáles aplican.
// `impuesto` nombra el impuesto del total («IVA» o «INC 8 %»); lo da `impuestoDelProducto`.
export default function PrecioAnotado({ precio, total, cerca, base, cruza = false, impuesto = 'IVA' }) {
  const notas = anotaciones(precio, total, cerca, base, impuesto)
  return (
    <>
      <span className="precio-cifra">{precio == null ? '—' : PESOS.format(precio)}</span>
      {notas.length > 0 && (
        <span className="precio-notas">
          {notas.map((t) => <span className="sub-linea" key={t}>{t}</span>)}
        </span>
      )}
      {cruza && (
        <InsigniaEstado
          tono="aviso"
          bloque
          title={'Excluido de IVA al contado y gravado a crédito: el precio '
            + 'a crédito cruza el umbral del Art. 424.'}
        >
          cruza el umbral
        </InsigniaEstado>
      )}
    </>
  )
}
