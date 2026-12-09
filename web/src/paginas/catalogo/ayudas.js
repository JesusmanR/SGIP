import { PESOS } from '../../servicios/formato.js'
import { leerSesion } from '../../servicios/sesion.js'

/**
 * Si el total con impuesto dice algo que el precio no diga ya.
 *
 * Un producto excluido tiene total igual a precio, y pintar «con IVA
 * 2.520.000» debajo de «2.520.000» no informa: ocupa sitio y obliga a
 * comparar dos cifras para descubrir que son la misma.
 */
/** Si el total con IVA difiere del precio (redondeado a pesos); si no, no hay nada que anotar. */
function conImpuesto(precio, total) {
  if (precio == null || total == null) return false
  return Math.round(Number(total)) !== Math.round(Number(precio))
}

/**
 * Lo que hay que decir de un precio, además de su cifra.
 *
 * La vista expone cinco columnas alrededor de cada precio y ninguna se
 * veía en pantalla. Van como renglones pequeños bajo la cifra, y cada
 * uno aparece solo en su caso, de modo que la fila corriente sigue
 * midiendo un renglón:
 *
 *   · el total con impuesto, cuando difiere del precio;
 *   · que el precio está cerca del umbral del artículo 424, porque una
 *     subida de costo lo volvería gravado y eso cambia la cifra que ve
 *     el cliente;
 *   · con qué base se calculó, pero solo si fue SOBRE_PRECIO. El RF-32
 *     pide que la interfaz diga cuál de las dos aplicó, y decirlo en
 *     todas las filas repetiría la misma palabra doscientas veces: lo
 *     que se señala es la minoritaria, y la leyenda bajo la lista dice
 *     qué significa su ausencia. Por eso la leyenda no es decorativa:
 *     sin ella la anotación no se puede interpretar;
 *   · que el precio está escrito a mano y no sale de un porcentaje. Sin
 *     esto, la leyenda diría de él que se calcula sobre el costo. La vista
 *     lo deja sin base, y un producto sin regla no tiene ni base ni precio.
 */
// Se junta, en orden, cada nota que aplique: con IVA, cerca del umbral, calculado sobre el precio o precio escrito a mano.
export function anotaciones(precio, total, cerca, base) {
  const partes = []
  if (conImpuesto(precio, total)) partes.push(`con IVA ${PESOS.format(total)}`)
  if (cerca === 1) partes.push('cerca del umbral')
  if (base === 'SOBRE_PRECIO') partes.push('sobre el precio')
  if (precio != null && base == null) partes.push('precio escrito')
  return partes
}

/**
 * El estado de existencia con palabras. El servidor manda un código y el
 * código no es lo que se le dice a quien vende; la insignia lleva siempre
 * texto, porque los colores de estado se confunden en escala de grises
 * (ADR-0009).
 */
// Texto y tono de cada estado de existencias (siempre con rótulo escrito además del color).
export const ESTADOS = { ACTIVO: 'Disponible', CRITICO: 'Stock bajo', AGOTADO: 'Agotado' }
export const TONO_DE_STOCK = { ACTIVO: 'exito', CRITICO: 'aviso', AGOTADO: 'peligro' }

export const esCostoProvisional = (p) => p.costoProvisional === true || p.costoProvisional === 1

/**
 * El servicio corta la lista en 50 y el front no pide más: con 50 filas no se
 * sabe cuántos productos hay, así que no se afirma un total que sería falso.
 */
const LIMITE_DEL_SERVICIO = 50
export function textoCuenta(n) {
  if (n >= LIMITE_DEL_SERVICIO) {
    return `Se muestran los primeros ${LIMITE_DEL_SERVICIO}; afina la búsqueda o los filtros.`
  }
  return n === 1 ? '1 producto' : `${n} productos`
}

/**
 * La vista elegida (tabla o tarjetas) se recuerda por persona: dos personas
 * en el mismo mostrador no se pisan la preferencia. Un almacenamiento
 * bloqueado o con un valor ajeno deja la tabla, que es la vista de siempre.
 */
// La preferencia de vista (tabla/tarjetas) se guarda en localStorage por usuario; si el almacenamiento falla, se usa «tabla».
const claveVista = () => `sgip.catalogo.vista.${leerSesion()?.usuarioId ?? 'sin-sesion'}`

export function leerVista() {
  try {
    return localStorage.getItem(claveVista()) === 'tarjetas' ? 'tarjetas' : 'tabla'
  } catch {
    return 'tabla'
  }
}

export function guardarVista(vista) {
  try {
    localStorage.setItem(claveVista(), vista)
  } catch {
    // Sin almacenamiento la elección vale para esta visita y nada más.
  }
}
