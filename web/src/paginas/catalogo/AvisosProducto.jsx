import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { esCostoProvisional } from './ayudas.js'

/**
 * Las alertas del administrador sobre un producto, iguales en la fila y en la
 * tarjeta. Quien vende no las recibe: tampoco ve el costo.
 *
 * - El aviso de impuestos va con el producto: enterarse de que falta la regla
 *   al facturar es enterarse tarde. Informa y no bloquea: sin regla el
 *   producto se vende al precio (ADR-0024).
 * - Un producto creado al vender nace con un costo provisional de 1 peso: hasta
 *   que se registre el real, su ganancia no significa nada.
 * - Hasta que se le asigne el proveedor real, el producto no entra en ninguna
 *   lista de precios: se marca para encontrarlo.
 */
// Avisos bajo el nombre del producto (costo provisional, proveedor reservado...). Solo el administrador los ve: los demás roles no reciben esos datos.
export default function AvisosProducto({ producto: p, esAdmin, reservadoId }) {
  if (!esAdmin) return null
  return (
    <>
      {p.tributacionSinConfigurar === 1 && (
        <span><InsigniaEstado tono="aviso">Impuestos sin configurar</InsigniaEstado></span>
      )}
      {esCostoProvisional(p) && (
        <span><InsigniaEstado tono="aviso">Costo pendiente de registrar</InsigniaEstado></span>
      )}
      {reservadoId != null && p.proveedorId === reservadoId && (
        <span><InsigniaEstado tono="aviso">Sin proveedor</InsigniaEstado></span>
      )}
    </>
  )
}
