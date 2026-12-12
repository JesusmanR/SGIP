/** Cómo se llama cada estado de una empresa y su tono. Siempre se pinta con texto. */
// Texto y tono de cada estado de empresa; un estado desconocido se muestra tal cual con tono apagado.
export const ESTADOS = {
  PRUEBA: { rotulo: 'En prueba', tono: 'aviso' },
  ACTIVA: { rotulo: 'Activa', tono: 'exito' },
  DESACTIVADA: { rotulo: 'Desactivada', tono: 'apagado' },
}

export function estadoDe(estado) {
  return ESTADOS[estado] ?? { rotulo: estado ?? 'Sin estado', tono: 'apagado' }
}
