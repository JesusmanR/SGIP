import { pedir } from './api.js'

// El catálogo público del negocio (lado con sesión del administrador). La página que ve el cliente es otra cosa.
const RUTA = '/empresa/catalogo-publico'

/** `{ activo, clave }`; la clave es null mientras nunca se haya publicado. */
export const estadoCatalogo = () => pedir(RUTA)

/** Enciende o apaga la publicación. Encender sin el plan da 403 PLAN_NO_INCLUYE. */
export const cambiarActivo = (activo) => pedir(RUTA, { method: 'PUT', body: { activo } })

/** Genera una clave nueva: el enlace anterior deja de funcionar. */
export const cambiarClave = () => pedir(`${RUTA}/clave`, { method: 'POST' })

/** El enlace que se comparte y se codifica en el QR. */
export function enlaceDelCatalogo(clave, origen = window.location.origin) {
  return `${origen}/c/${clave}`
}

/** Si el origen es este mismo computador: ahí el enlace no lo abre ningún celular. */
export function esOrigenLocal(origen) {
  try {
    return ['localhost', '127.0.0.1', '[::1]'].includes(new URL(origen).hostname)
  } catch {
    return false
  }
}
