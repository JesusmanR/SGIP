import '../../estilos/comun.css'

/**
 * Insignia de estado: siempre lleva texto (el color solo acompaña, ADR-0009).
 * Cada pantalla decide qué estado es qué tono; los colores de cada tono viven
 * una sola vez en comun.css.
 * @param props.tono exito | aviso | info | neutro | peligro | apagado
 * @param props.bloque ocupa su propia línea (anotación bajo un dato)
 */
export default function InsigniaEstado({ tono = 'neutro', bloque = false, children, className, ...resto }) {
  const clases = ['insignia', `insignia--${tono}`, bloque && 'insignia--bloque', className].filter(Boolean).join(' ')
  return <span className={clases} {...resto}>{children}</span>
}
