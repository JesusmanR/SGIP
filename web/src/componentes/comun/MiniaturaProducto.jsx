import { useState } from 'react'

import '../../estilos/comun.css'
import Icono from './Icono.jsx'

const TONOS = ['morado', 'verde', 'naranja', 'azul']
const TAMANOS = { sm: 14, md: 18, lg: 28 }

/** Hash estable de la semilla: el mismo producto conserva siempre el mismo tono. */
function tonoDe(semilla) {
  let h = 0
  for (const c of String(semilla ?? '')) h = (h * 31 + c.codePointAt(0)) >>> 0
  return TONOS[h % TONOS.length]
}

/**
 * Miniatura de un producto: su imagen si hay y carga; si no, una ficha de color con el ícono de caja.
 * Es decorativa: el nombre del producto va siempre en el texto de al lado.
 * @param props.nombre se acepta por coherencia con quien la llama, pero no se usa: la miniatura es decorativa
 * @param props.semilla lo que decide el tono (el id del producto), no el nombre
 * @param props.tamano sm | md | lg
 */
export default function MiniaturaProducto({ imagenUrl, semilla, tamano = 'md' }) {
  // Guarda qué URL falló: si llega otra, se vuelve a intentar.
  const [urlFallida, setUrlFallida] = useState(null)
  const clases = ['miniatura-producto', `miniatura-producto--${tamano}`, `miniatura-producto--${tonoDe(semilla)}`].join(' ')
  const conImagen = imagenUrl && urlFallida !== imagenUrl
  return (
    <span className={clases} aria-hidden="true">
      {conImagen
        ? <img src={imagenUrl} alt="" loading="lazy" onError={() => setUrlFallida(imagenUrl)} />
        : <Icono nombre="box" tamano={TAMANOS[tamano] ?? TAMANOS.md} />}
    </span>
  )
}
