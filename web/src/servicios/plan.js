// Qué incluye cada plan, visto desde la pantalla. El servidor es quien decide de verdad (403 PLAN_NO_INCLUYE);
// esto solo evita ofrecer lo que no se puede usar. Sin datos del plan, nunca se bloquea nada.
const NOMBRES = { EMPRENDE: 'Emprende', CRECE: 'Crece', PRO: 'Pro' }
const MINIMO = {
  IMPORTAR_PRECIOS: 'CRECE', INFORMES: 'CRECE', DOMICILIOS: 'CRECE', ENCARGOS: 'CRECE', ORDENES_COMPRA: 'PRO', CATALOGO_QR: 'PRO',
}

/** «CRECE» -> «Crece». Un código desconocido se devuelve tal cual. */
export function nombreDePlan(codigo) {
  return NOMBRES[codigo] ?? codigo ?? ''
}

/** El código del plan más barato que incluye la función (o undefined si no se conoce). */
export function planMinimo(funcion) {
  return MINIMO[funcion]
}

/** Si la empresa puede usar la función. Sin `miPlan` (respuesta vieja o error) se asume que sí. */
export function incluye(miPlan, funcion) {
  if (!miPlan || !Array.isArray(miPlan.funciones)) return true
  return miPlan.funciones.includes(funcion)
}
