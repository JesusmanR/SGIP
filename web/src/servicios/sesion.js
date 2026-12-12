// Sesión del usuario en el navegador: guarda, lee y borra los datos del ingreso (sin el token).
// Lo consultan `api.js` (para la cabecera X-SGIP-Usuario), el enrutador y la barra lateral.
import { vaciarEmpresaActual } from './empresaActual.js'
import { vaciarLogo } from './logoEnMemoria.js'
import { borrarVentaPendiente } from './ventaPendiente.js'

/**
 * Dónde vive la sesión local. El token no se guarda aquí: viaja en una
 * cookie httpOnly que JavaScript no puede leer. Va en sessionStorage y no
 * en localStorage para que los datos mueran al cerrar la pestaña.
 */
const CLAVE = 'sgip.sesion'

/** Copia de la sesión sin el campo `token`; `null` si el valor no es una sesión (un `"null"` guardado no cuenta). */
function sinToken(sesion) {
  if (sesion === null || typeof sesion !== 'object') return null
  const copia = { ...sesion }
  delete copia.token
  return copia
}

/** Guarda lo que respondió el ingreso (usuario, rol, empresa, bandera de cambio de clave), sin el token. */
export function guardarSesion(sesion) {
  const sinElToken = sinToken(sesion)
  if (sinElToken === null) return
  // El ingreso sigue devolviendo el token en el JSON; descartarlo aquí evita que quede al alcance de cualquier guion de la página.
  sessionStorage.setItem(CLAVE, JSON.stringify(sinElToken))
}

/** La sesión guardada, o `null` si no hay o el valor está corrupto. */
export function leerSesion() {
  const crudo = sessionStorage.getItem(CLAVE)
  if (!crudo) return null
  try {
    // Una sesión guardada por una versión anterior puede traer el token: se lee sin él
    // y se vuelve a guardar sin él, para que no siga al alcance de un guion hasta el próximo 401.
    const leida = JSON.parse(crudo)
    const sesion = sinToken(leida)
    if (sesion !== null && 'token' in leida) guardarSesion(sesion)
    return sesion
  } catch {
    // Un valor corrupto no debe dejar la aplicación inservible.
    sessionStorage.removeItem(CLAVE)
    return null
  }
}

/** Cierra la sesión local y descarta la venta pendiente de la caja. */
export function borrarSesion() {
  sessionStorage.removeItem(CLAVE)
  // Una venta de la caja sin confirmar es de quien la hizo: no pasa a quien entre después.
  borrarVentaPendiente()
  // El logo en memoria es de la empresa de quien salió.
  vaciarLogo()
  // Y la empresa guardada también: es la de quien salió.
  vaciarEmpresaActual()
}

/** Si hay alguien con sesión abierta en esta pestaña. */
export function haySesion() {
  return leerSesion() !== null
}

/**
 * Si la sesión es de un administrador de tienda. Solo él ve costo,
 * proveedores, kárdex y ganancia; está aquí para que ninguna pantalla
 * compare el rol por su cuenta. El administrador de la plataforma
 * (`SUPER_ADMIN`) no lo es: no pertenece a una tienda.
 */
export function esAdministrador(sesion = leerSesion()) {
  return sesion?.rol === 'ADMINISTRADOR'
}

/**
 * A dónde lleva entrar, según el rol.
 *
 * La especificación de P-02 dice que el panel «es la primera pantalla
 * tras el acceso del administrador», de modo que esto no es una
 * preferencia de navegación: es parte del requisito. El vendedor empieza
 * en la caja, que es donde trabaja; el cliente, en el catálogo.
 *
 * Está aquí y no en cada pantalla porque hay tres sitios que deciden lo
 * mismo —el acceso, la ruta comodín y la barra— y con la regla
 * repetida tres veces basta con olvidar uno para que entrar y recargar
 * lleven a pantallas distintas.
 */
export function inicioSegunRol(sesion = leerSesion()) {
  // Con la contraseña inicial pendiente no hay otro sitio al que ir: el
  // backend responde 403 a todo lo demás. Mandarlo aquí en lugar de a su
  // pantalla de siempre evita que lo primero que vea sea un muro. La
  // bandera llega en la respuesta del ingreso, que se guarda tal cual.
  if (sesion?.debeCambiarClave) return '/cambiar-clave'
  // SUPER_ADMIN no pertenece a una empresa: el catálogo no le sirve datos.
  if (sesion?.rol === 'SUPER_ADMIN') return '/plataforma/empresas'
  if (esAdministrador(sesion)) return '/panel'
  return sesion?.rol === 'VENDEDOR' ? '/caja' : '/catalogo'
}

/** Si quien tiene la sesión abierta aún debe cambiar su contraseña inicial. */
export function debeCambiarClave() {
  return leerSesion()?.debeCambiarClave === true
}
