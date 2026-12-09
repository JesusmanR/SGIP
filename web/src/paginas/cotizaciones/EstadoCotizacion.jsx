import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'

// Texto y tono de cada estado de cotización; también alimenta el filtro de la lista.
const ESTADOS = {
  VIGENTE: { rotulo: 'Vigente', tono: 'exito' },
  VENCIDA: { rotulo: 'Vencida', tono: 'apagado' },
  CONVERTIDA: { rotulo: 'Convertida', tono: 'apagado' },
  ANULADA: { rotulo: 'Anulada', tono: 'peligro' },
}

export const ESTADOS_DE_COTIZACION = Object.entries(ESTADOS).map(([clave, { rotulo }]) => [clave, rotulo])

/** El estado siempre va en texto; el color solo acompaña. */
export default function EstadoCotizacion({ estado }) {
  return <InsigniaEstado tono={ESTADOS[estado]?.tono}>{ESTADOS[estado]?.rotulo ?? estado}</InsigniaEstado>
}
