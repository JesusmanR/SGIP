// Dónde vive el logo de la empresa ya descargado. Es una hoja sin importaciones a propósito:
// `sesion.js` la llama al cerrar sesión y `api.js` importa `sesion.js`; si esto importara
// `api.js` habría un ciclo.
let estado = { usuarioId: null, promesa: null, url: null, generacion: 0 }

/** Lo guardado: `{ usuarioId, promesa, url, generacion }`. */
export function estadoDelLogo() {
  return estado
}

/** Guarda la petición (y su URL, cuando ya llegó) de un usuario; no toca la generación. */
export function guardarLogo({ usuarioId, promesa, url }) {
  estado = { ...estado, usuarioId, promesa, url }
}

/**
 * Descarta todo y sube la generación: una petición que estaba en vuelo lo nota al volver
 * y no guarda nada. La URL de blob se revoca para que el navegador suelte esos bytes.
 */
export function vaciarLogo() {
  if (estado.url) URL.revokeObjectURL(estado.url)
  estado = { usuarioId: null, promesa: null, url: null, generacion: estado.generacion + 1 }
}
