/**
 * Copia de la muestra (rama demo/muestra-2026-11-21): lo que el backend o la pantalla aún no
 * terminan se esconde con estas banderas, no se borra. La integración real las retira cuando
 * las tareas 9 a 11 de la caja estén en `develop` (ver .superpowers/sdd/muestra-mvp/integracion.md).
 */
export const MUESTRA = Object.freeze({
  // oculto en la muestra: IVA del producto nuevo pendiente de integrar
  productoNuevo: false,
  // El cierre del turno, sus resúmenes y la lista de turnos (tarea 10) no existen en el servidor.
  cierreDeTurno: false,
  // GET /caja/clientes/{id}/saldo y el pago con saldo a favor llegan con la tarea 9.
  saldoDelCliente: false,
})
