const ESTADOS = {
  VIGENTE: 'Vigente', VENCIDA: 'Vencida', CONVERTIDA: 'Convertida', ANULADA: 'Anulada',
}

export const ESTADOS_DE_COTIZACION = Object.entries(ESTADOS)

/** El estado siempre va en texto; el color solo acompaña. */
export default function EstadoCotizacion({ estado }) {
  return (
    <span className={`insignia cotizacion-estado cotizacion-estado--${String(estado).toLowerCase()}`}>
      {ESTADOS[estado] ?? estado}
    </span>
  )
}
