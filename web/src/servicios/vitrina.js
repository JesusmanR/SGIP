/**
 * Cliente de la vitrina pública (`/c/:clave`): lo que ve un cliente del negocio sin tener cuenta.
 *
 * Es un `fetch` propio y no `pedir` de api.js: `pedir` añade `X-SGIP-Usuario` y cierra la sesión ante un 401,
 * y esta página no debe ni mandar la sesión de quien la abra (un administrador probando su QR) ni tocarla.
 * Todo «no disponible» llega como el mismo 404, y aquí también es una sola excepción, sin distinguir causas.
 */

const BASE = '/api/v1/publico/catalogos'
const MENSAJE_FALLO = 'No se pudo cargar el catálogo. Intenta de nuevo.'

export class CatalogoNoDisponible extends Error {
  constructor() {
    super('Este catálogo no está disponible')
    this.name = 'CatalogoNoDisponible'
  }
}

/** Ruta pública de una imagen del catálogo, para un `<img src>` directo. */
export const urlLogo = (clave) => `${BASE}/${encodeURIComponent(clave)}/logo`
export const urlImagen = (clave, productoId) => `${BASE}/${encodeURIComponent(clave)}/productos/${encodeURIComponent(productoId)}/imagen`

async function pedirPublico(ruta) {
  let respuesta
  try {
    respuesta = await fetch(ruta, { method: 'GET', credentials: 'omit', headers: { Accept: 'application/json' } })
  } catch {
    // Un fallo de red llega como TypeError en inglés del navegador: aquí se dice en español.
    throw new Error(MENSAJE_FALLO)
  }
  if (respuesta.status === 404) throw new CatalogoNoDisponible()
  if (!respuesta.ok) throw new Error(MENSAJE_FALLO)
  try {
    return await respuesta.json()
  } catch {
    // Un 200 con cuerpo que no es JSON (una página de error de un proxy) también se dice en español.
    throw new Error(MENSAJE_FALLO)
  }
}

/** Nombre del negocio, si tiene logo y las categorías con productos. */
export function portada(clave) {
  return pedirPublico(`${BASE}/${encodeURIComponent(clave)}`)
}

/** Una página (24) de productos; solo manda los filtros que tienen valor. */
export function productos(clave, { busqueda, categoria, pagina } = {}) {
  const consulta = new URLSearchParams()
  if (busqueda) consulta.set('busqueda', busqueda)
  if (categoria != null) consulta.set('categoria', String(categoria))
  if (pagina != null) consulta.set('pagina', String(pagina))
  const texto = consulta.toString()
  return pedirPublico(`${BASE}/${encodeURIComponent(clave)}/productos${texto ? `?${texto}` : ''}`)
}
