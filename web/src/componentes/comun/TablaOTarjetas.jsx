import '../../estilos/comun.css'

/**
 * Tabla real en escritorio, sobre una tarjeta con borde; a ancho de celular cada fila pasa a tarjeta.
 *
 * El cambio es solo CSS: cada celda lleva su rótulo en data-etiqueta y
 * la hoja de estilos lo pinta con ::before únicamente en la vista de
 * tarjetas, donde la cabecera de la tabla se oculta. Así el lector de
 * pantalla no oye el rótulo dos veces.
 *
 * columnas: { clave, titulo, render?, principal?, numerica?, clase? }. numerica alinea
 * a la derecha con cifras tabulares. La columna principal
 * es la cabecera de su fila (el nombre del dato). clase va en cada celda del cuerpo (no en la
 * cabecera): sirve para reacomodar la fila solo con CSS sin cambiar el DOM.
 */
export default function TablaOTarjetas({ columnas, filas, claveFila, etiqueta }) {
  return (
    <div className="tabla-tarjetas-caja">
    <table className="tabla-tarjetas" aria-label={etiqueta}>
      <thead>
        <tr>
          {columnas.map((c) => (
            <th key={c.clave} scope="col" className={c.numerica ? 'numerica' : undefined}>{c.titulo}</th>
          ))}
        </tr>
      </thead>
      <tbody>
        {filas.map((fila) => (
          <tr key={claveFila(fila)}>
            {columnas.map((c) => {
              const clase = [c.numerica && 'numerica', c.clase].filter(Boolean).join(' ') || undefined
              const contenido = c.render ? c.render(fila) : fila[c.clave]
              return c.principal
                ? <th key={c.clave} scope="row" className={clase} data-etiqueta={c.titulo}>{contenido}</th>
                : <td key={c.clave} className={clase} data-etiqueta={c.titulo}>{contenido}</td>
            })}
          </tr>
        ))}
      </tbody>
    </table>
    </div>
  )
}
