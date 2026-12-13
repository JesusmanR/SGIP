// Preferencia del menú lateral en escritorio: plegado (solo íconos) o desplegado. Se recuerda en este
// navegador; si el almacenamiento está bloqueado, el menú funciona igual y solo olvida al recargar.
export const CLAVE_MENU_PLEGADO = 'sgip.menu.plegado'

/** true si la última vez quedó plegado; cualquier otra cosa (nada, valor raro, error) es desplegado. */
export function leerMenuPlegado() {
  try {
    return localStorage.getItem(CLAVE_MENU_PLEGADO) === '1'
  } catch {
    return false
  }
}

export function guardarMenuPlegado(plegado) {
  try {
    localStorage.setItem(CLAVE_MENU_PLEGADO, plegado ? '1' : '0')
  } catch {
    // Almacenamiento bloqueado o lleno: no es motivo para romper el menú.
  }
}
