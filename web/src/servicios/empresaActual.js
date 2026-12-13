// La empresa de la sesión (nombre, logo, plan), pedida una sola vez por usuario y compartida
// entre la barra lateral y la insignia. La respuesta de GET /empresa es la única fuente: las
// de PUT /empresa y POST /empresa/logo traen `plan: null` y no deben escribirse aquí; si algo
// cambia, se llama a `vaciarEmpresaActual()` y la próxima lectura vuelve a pedir.
import { api } from './api.js'

let guardada = { usuarioId: null, promesa: null }
const oyentes = new Set()

/** La empresa del usuario. Una fallida no se guarda, para que la próxima llamada reintente. */
export function obtenerEmpresaActual(usuarioId) {
  if (guardada.promesa && guardada.usuarioId === usuarioId) return guardada.promesa
  const promesa = Promise.resolve().then(() => api.empresa())
  promesa.catch(() => {
    if (guardada.promesa === promesa) guardada = { usuarioId: null, promesa: null }
  })
  guardada = { usuarioId, promesa }
  return promesa
}

/** Olvida la empresa guardada: al cerrar sesión o cuando los datos de la empresa cambian. */
export function vaciarEmpresaActual() {
  guardada = { usuarioId: null, promesa: null }
}

/**
 * Los datos de la empresa cambiaron (Mi empresa guardó o subió el logo): olvida lo guardado y
 * avisa a quien la muestra para que la vuelva a pedir. Cerrar sesión usa `vaciarEmpresaActual`,
 * que no avisa: nadie debe volver a pedir la empresa de quien salió.
 */
export function invalidarEmpresaActual() {
  vaciarEmpresaActual()
  oyentes.forEach((avisar) => avisar())
}

// Un rechazo del servidor por el plan (api.js lo anuncia con un evento) deja el plan guardado en duda: se vuelve a pedir.
// Se escucha el nombre del evento y no se importa de api.js, para no depender de él ni de sus dobles en las pruebas.
globalThis.addEventListener?.('sgip:plan-rechazado', () => invalidarEmpresaActual())

/** Quien muestra la empresa se suscribe aquí; devuelve la función para darse de baja. */
export function alInvalidarEmpresaActual(avisar) {
  oyentes.add(avisar)
  return () => oyentes.delete(avisar)
}
