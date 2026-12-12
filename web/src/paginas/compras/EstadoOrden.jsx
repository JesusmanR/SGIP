import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'

/** El estado que calcula el servidor, dicho como lo dice la gente de tienda. */
// Texto y tono de cada estado de una orden de compra (la insignia siempre lleva texto además del color).
const ESTADOS = {
  ABIERTA: { rotulo: 'Pendiente', tono: 'aviso' },
  PARCIAL: { rotulo: 'Recibida en parte', tono: 'info' },
  RECIBIDA: { rotulo: 'Recibida', tono: 'exito' },
  ANULADA: { rotulo: 'Anulada', tono: 'peligro' },
}

export const nombreDeEstado = (estado) => ESTADOS[estado]?.rotulo ?? estado

/** Siempre con texto: los colores de estado no bastan por sí solos (ADR-0009). */
export default function EstadoOrden({ estado }) {
  return <InsigniaEstado tono={ESTADOS[estado]?.tono}>{nombreDeEstado(estado)}</InsigniaEstado>
}
