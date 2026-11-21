/**
 * Copia de la muestra (rama demo/muestra-2026-11-21): lo que aún no está terminado se esconde con
 * estas banderas, no se borra. Con las tareas 9 y 10 de la caja integradas, el cierre de turno y el
 * saldo a favor están encendidos; el producto nuevo sigue apagado. La integración real retira las
 * banderas (ver .superpowers/sdd/muestra-mvp/integracion.md).
 */
export const MUESTRA = Object.freeze({
  // oculto en la muestra: IVA del producto nuevo pendiente de integrar
  productoNuevo: false,
  cierreDeTurno: true,
  saldoDelCliente: true,
})
