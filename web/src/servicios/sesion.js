// Sesión del usuario en el navegador: guarda, lee y borra el token y los datos del ingreso.
// Lo consultan `api.js` (para la cabecera Authorization), el enrutador y la barra lateral.
import { vaciarLogo } from './logoEnMemoria.js'
import { borrarVentaPendiente } from './ventaPendiente.js'

/**
 * Dónde vive el token de la sesión.
 *
 * Va en sessionStorage y no en localStorage: así muere al cerrar la
 * pestaña, que es lo que un cajero espera cuando termina su turno en un
 * equipo compartido.
 *
 * Conviene nombrar el límite en lugar de taparlo: cualquier guion que
 * logre ejecutarse en esta página puede leer el token. La defensa de
 * verdad sería una cookie httpOnly, que el navegador envía sola y
 * JavaScript no puede leer. Eso exige que el backend la emita y que el
 * cierre de sesión la borre, de modo que es un cambio de las dos partes
 * y queda anotado como pendiente, no resuelto a medias aquí.
 */
const CLAVE = 'sgip.sesion'

/** Guarda lo que respondió el ingreso (token, rol, empresa, bandera de cambio de clave). */
export function guardarSesion(sesion) {
  sessionStorage.setItem(CLAVE, JSON.stringify(sesion))
}

/** La sesión guardada, o `null` si no hay o el valor está corrupto. */
export function leerSesion() {
  const crudo = sessionStorage.getItem(CLAVE)
  if (!crudo) return null
  try {
    return JSON.parse(crudo)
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
