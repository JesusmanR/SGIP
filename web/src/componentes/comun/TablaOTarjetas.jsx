import '../../estilos/comun.css'

/**
 * Tabla real en escritorio, sobre una tarjeta con borde; a ancho de celular cada fila pasa a tarjeta.
 *
 * El cambio es solo CSS: cada celda lleva su rótulo en data-etiqueta y
 * la hoja de estilos lo pinta con ::before únicamente en la vista de
 * tarjetas, donde la cabecera de la tabla se oculta. Así el lector de
 * pantalla no oye el rótulo dos veces.
 *
 * Los roles de tabla van explícitos: cuando el CSS cambia `display` de table/tr/td
 * (celular, carrito compacto), algunos navegadores quitan la semántica nativa y
 * el lector dejaría de leer una tabla.
 *
 * columnas: { clave, titulo, render?, principal?, numerica?, clase? }. numerica alinea
 * a la derecha con cifras tabulares. La columna principal
 * es la cabecera de su fila (el nombre del dato). clase va en cada celda del cuerpo (no en la
 * cabecera): sirve para reacomodar la fila solo con CSS sin cambiar el DOM.
 */
export default function TablaOTarjetas({ columnas, filas, claveFila, etiqueta }) {
  return (
    <div className="tabla-tarjetas-caja">
    <table role="table" className="tabla-tarjetas" aria-label={etiqueta}>
      <thead role="rowgroup">
        <tr role="row">
          {columnas.map((c) => (
            <th key={c.clave} role="columnheader" scope="col" className={c.numerica ? 'numerica' : undefined}>{c.titulo}</th>
          ))}
        </tr>
      </thead>
      <tbody role="rowgroup">
        {filas.map((fila) => (
          <tr key={claveFila(fila)} role="row">
            {/* Cada celda se pinta con `render(fila)` si la columna lo define, o con el campo `fila[clave]`. */}
            {columnas.map((c) => {
              const clase = [c.numerica && 'numerica', c.clase].filter(Boolean).join(' ') || undefined
              const contenido = c.render ? c.render(fila) : fila[c.clave]
              return c.principal
                ? <th key={c.clave} role="rowheader" scope="row" className={clase} data-etiqueta={c.titulo}>{contenido}</th>
                : <td key={c.clave} role="cell" className={clase} data-etiqueta={c.titulo}>{contenido}</td>
            })}
          </tr>
        ))}
      </tbody>
    </table>
    </div>
  )
}
