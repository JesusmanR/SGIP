import '../../estilos/comun.css'

/** Iniciales de un nombre: las dos primeras palabras; con una sola, sus dos primeras letras. */
export function iniciales(nombre) {
  // Con dos o más palabras: inicial de las dos primeras; con una: sus dos primeras letras.
  const palabras = String(nombre ?? '').trim().split(/\s+/).filter(Boolean)
  const letras = palabras.length > 1 ? palabras[0][0] + palabras[1][0] : (palabras[0] ?? '').slice(0, 2)
  return letras.toUpperCase()
}

/** Círculo con las iniciales. Es decoración: el nombre ya está escrito al lado (aria-hidden). */
export default function Avatar({ nombre }) {
  return <span className="avatar" aria-hidden="true">{iniciales(nombre)}</span>
}
