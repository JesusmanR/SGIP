/**
 * La entrada con Google (ADR-0041), del lado del navegador: el ID de cliente que da el servidor y el script oficial
 * de Google Identity Services. Sin ID no se carga nada de Google: el botón no aparece y nadie habla con Google.
 */
import { api } from './api.js'

const SCRIPT_GOOGLE = 'https://accounts.google.com/gsi/client'

/** Lo que se dice si la respuesta de Google llega incompleta: lo mismo que el servidor ante una credencial dudosa. */
export const GOOGLE_SIN_CONFIRMAR = 'No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.'

/**
 * El correo que trae un 404 SIN_CUENTA, o null si no trae uno utilizable. Sin él no se entra al modo Google: no
 * habría qué mostrar como cuenta elegida. Lo usan el acceso y el registro, para que decidan igual.
 */
export function correoDeSinCuenta(error) {
  const correo = error?.cuerpo?.correo
  return typeof correo === 'string' && correo.trim() !== '' ? correo : null
}

// Las dos se recuerdan por carga de la página. Un fallo no se recuerda: la próxima pantalla lo vuelve a intentar.
let configuracion = null
let carga = null

/** El ID de cliente, o null si no hay, si está en blanco o si no se pudo saber. Nunca lanza. */
export function clienteGoogle() {
  if (!configuracion) {
    configuracion = Promise.resolve()
      .then(() => api.configuracionGoogle())
      .then((respuesta) => {
        const id = typeof respuesta?.clienteId === 'string' ? respuesta.clienteId.trim() : ''
        return id === '' ? null : id
      })
      .catch(() => {
        configuracion = null
        return null
      })
  }
  return configuracion
}

const googleListo = () => Boolean(globalThis.google?.accounts?.id)

/** Inyecta el script de Google una sola vez. Rechaza si no carga o si carga sin `google.accounts.id`. */
export function cargarGoogle() {
  if (googleListo()) return Promise.resolve()
  if (!carga) {
    carga = new Promise((resolver, rechazar) => {
      const script = document.createElement('script')
      script.src = SCRIPT_GOOGLE
      script.async = true
      const fallar = () => {
        script.remove()
        carga = null
        rechazar(new Error('No se pudo cargar el script de Google.'))
      }
      script.addEventListener('load', () => (googleListo() ? resolver() : fallar()))
      script.addEventListener('error', fallar)
      document.head.appendChild(script)
    })
  }
  return carga
}
