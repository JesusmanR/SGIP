// La empresa de la sesión (nombre, logo, plan), pedida una sola vez por usuario y compartida
// entre la barra lateral y la insignia. La respuesta de GET /empresa es la única fuente: las
// de PUT /empresa y POST /empresa/logo traen `plan: null` y no deben escribirse aquí; si algo
// cambia, se llama a `vaciarEmpresaActual()` y la próxima lectura vuelve a pedir.
import { api } from './api.js'

let guardada = { usuarioId: null, promesa: null }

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
