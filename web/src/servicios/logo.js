// El logo de la empresa como URL de blob, descargado una vez y compartido entre llamadas.
import { imagenAutenticada } from './api.js'
import { estadoDelLogo, guardarLogo, vaciarLogo } from './logoEnMemoria.js'
import { leerSesion } from './sesion.js'

/**
 * Devuelve la URL del logo (o `null` si no hay o no se pudo traer). Nunca rechaza: un logo
 * que no carga no debe estorbar a la pantalla que lo pide.
 *
 * La clave es el usuario de la sesión: la sesión guardada no trae la empresa y cada usuario
 * pertenece a una sola. Un fallo no se guarda, para que la próxima llamada reintente.
 */
export function obtenerLogo(logoUrl) {
  if (!logoUrl) return Promise.resolve(null)
  const usuarioId = leerSesion()?.usuarioId ?? null
  const previo = estadoDelLogo()
  if (previo.promesa && previo.usuarioId !== usuarioId) vaciarLogo()
  else if (previo.promesa) return previo.promesa

  const { generacion } = estadoDelLogo()
  const promesa = imagenAutenticada(logoUrl).then(
    (url) => {
      // Se cerró la sesión o se subió otro logo mientras llegaba: esta URL ya no sirve a nadie.
      if (estadoDelLogo().generacion !== generacion) {
        URL.revokeObjectURL(url)
        return null
      }
      guardarLogo({ usuarioId, promesa, url })
      return url
    },
    () => {
      if (estadoDelLogo().promesa === promesa) guardarLogo({ usuarioId: null, promesa: null, url: null })
      return null
    },
  )
  guardarLogo({ usuarioId, promesa, url: null })
  return promesa
}
