/** Cómo se llama cada estado de una carga de precios y con qué tono se pinta, igual en todas las pantallas. */
export const ESTADOS_CARGA = {
  CARGADA: { rotulo: 'Cargada, sin revisar', tono: 'aviso' },
  VALIDADA: { rotulo: 'Validada, sin aplicar', tono: 'aviso' },
  APLICADA: { rotulo: 'Aplicada', tono: 'exito' },
  // Es una decisión de quien administra, no un fallo: por eso no lleva tono de peligro.
  RECHAZADA: { rotulo: 'Descartada', tono: 'apagado' },
}

/** Rótulo y tono de un estado; si llega uno desconocido se muestra tal cual con tono neutro (no rompe la pantalla). */
export function estadoDeCarga(estado) {
  return ESTADOS_CARGA[estado] ?? { rotulo: estado, tono: 'neutro' }
}
