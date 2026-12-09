import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { estadoDe } from './estados.js'

/** El estado de una empresa en texto: los colores de estado se confunden en escala de grises (ADR-0009). */
// Insignia del estado de una empresa (en prueba, activa o desactivada); texto y tono salen de estados.js.
export default function EstadoEmpresa({ estado }) {
  const { rotulo, tono } = estadoDe(estado)
  return <InsigniaEstado tono={tono}>{rotulo}</InsigniaEstado>
}
