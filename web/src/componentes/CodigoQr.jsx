import { useMemo } from 'react'
import { encode } from 'uqr'
import '../estilos/catalogo-qr.css'

// Zona en blanco de 4 módulos alrededor: sin ella muchos lectores no encuentran el código.
const MARGEN = 4

/**
 * Dibuja el QR de `texto` como SVG, en el navegador: el enlace no sale a ningún servicio externo.
 * Colores fijos (--qr-*): un lector necesita tinta oscura sobre fondo claro también en el tema oscuro.
 */
export default function CodigoQr({ texto, tamano = 240 }) {
  const { lado, trazado } = useMemo(() => {
    const { data } = encode(texto)
    const celdas = []
    data.forEach((fila, y) => fila.forEach((oscura, x) => {
      if (oscura) celdas.push(`M${x + MARGEN},${y + MARGEN}h1v1h-1z`)
    }))
    return { lado: data.length + 2 * MARGEN, trazado: celdas.join('') }
  }, [texto])

  return (
    <svg
      xmlns="http://www.w3.org/2000/svg" role="img" aria-label="Código QR del enlace del catálogo"
      className="codigo-qr" viewBox={`0 0 ${lado} ${lado}`} width={tamano} height={tamano}
      shapeRendering="crispEdges"
    >
      <rect width={lado} height={lado} className="codigo-qr-fondo" />
      <path d={trazado} className="codigo-qr-tinta" />
    </svg>
  )
}
