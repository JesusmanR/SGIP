// Instalar SGIP como app (web instalable, ADR-0040). Chrome avisa con `beforeinstallprompt` que la web se
// puede instalar, y lo hace una sola vez y a veces antes de que exista el menú (en «/acceso»). Por eso se
// escucha desde main.jsx, antes de pintar, y el evento queda guardado aquí hasta que el botón lo use.

let evento = null
const suscriptores = new Set()
// Idempotencia por ventana: capturar dos veces no duplica los oyentes ni los avisos.
const capturadas = new WeakSet()

function avisar() {
  for (const fn of suscriptores) fn()
}

/** Escucha el evento de instalación (sin el aviso propio del navegador) y la instalación hecha. */
export function capturarInstalacion(win = window) {
  if (capturadas.has(win)) return
  capturadas.add(win)
  win.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault()
    evento = e
    avisar()
  })
  win.addEventListener('appinstalled', () => {
    evento = null
    avisar()
  })
}

/** Abierta como app instalada (ventana propia). Sin matchMedia se toma como no instalada. */
function dentroDeLaApp(win) {
  return typeof win.matchMedia === 'function' && win.matchMedia('(display-mode: standalone)').matches
}

/** Hay evento guardado y no se está ya dentro de la app instalada. */
export function puedeInstalar(win = window) {
  return evento !== null && !dentroDeLaApp(win)
}

/**
 * Abre el diálogo de instalación del navegador. `prompt()` sirve una sola vez: el evento se descarta antes
 * de esperar, así un doble clic no lo llama dos veces. Devuelve la respuesta de la persona, o null si no
 * había evento o el navegador lo rechazó.
 */
export async function instalar() {
  const guardado = evento
  if (!guardado) return null
  evento = null
  avisar()
  try {
    await guardado.prompt()
    return (await guardado.userChoice).outcome
  } catch {
    return null
  }
}

/** Avisa a `fn` en cada cambio. Devuelve la función que cancela el aviso. */
export function suscribirInstalacion(fn) {
  suscriptores.add(fn)
  return () => suscriptores.delete(fn)
}
