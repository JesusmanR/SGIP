import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { estadoDe } from './estados.js'

/** El estado de una empresa en texto: los colores de estado se confunden en escala de grises (ADR-0009). */
export default function EstadoEmpresa({ estado }) {
  const { rotulo, tono } = estadoDe(estado)
  return <InsigniaEstado tono={tono}>{rotulo}</InsigniaEstado>
}
