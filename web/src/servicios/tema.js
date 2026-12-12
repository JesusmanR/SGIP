// Tema de color (claro u oscuro). Sigue al sistema hasta que la persona elige; entonces se recuerda
// en este navegador. El mismo cálculo vive, en versión mínima, en un script de index.html: así la
// primera pintura ya sale con el tema correcto y no hay destello claro al cargar.
export const CLAVE_TEMA = 'sgip.tema'
const TEMAS = ['claro', 'oscuro']

/** Tema guardado y válido, o null (el almacenamiento puede estar bloqueado). */
function temaGuardado() {
  try {
    const guardado = localStorage.getItem(CLAVE_TEMA)
    return TEMAS.includes(guardado) ? guardado : null
  } catch {
    return null
  }
}

/** Lo guardado manda; sin nada guardado, el del sistema; sin saberlo, claro. */
export function temaInicial() {
  const guardado = temaGuardado()
  if (guardado) return guardado
  const oscuro = typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches
  return oscuro ? 'oscuro' : 'claro'
}

/** Pone el tema en la raíz del documento: `data-tema` para los tokens y `color-scheme` para los controles del navegador. */
export function aplicarTema(tema) {
  const raiz = document.documentElement
  raiz.setAttribute('data-tema', tema)
  raiz.style.colorScheme = tema === 'oscuro' ? 'dark' : 'light'
}

/** Recuerda la elección. Si el navegador no deja guardar, el tema vale solo en esta visita. */
export function guardarTema(tema) {
  try {
    localStorage.setItem(CLAVE_TEMA, tema)
  } catch {
    // Almacenamiento bloqueado o lleno: no es motivo para romper la pantalla.
  }
}

export function iniciarTema() {
  aplicarTema(temaInicial())
}
