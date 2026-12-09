import '../../estilos/comun.css'

/**
 * Total de resultados y, si hay más de una página, Anterior / Siguiente.
 * Sin estado: la página (y la URL) las lleva cada pantalla. `pagina` empieza en 0, como el servidor.
 * El total siempre se anuncia (role="status"); el nav solo existe con más de una página.
 */
export default function Paginacion({ etiqueta, pagina, total, tamano, singular, plural, alCambiar }) {
  // Número de páginas (mínimo 1 aunque no haya resultados).
  const totalPaginas = Math.max(1, Math.ceil(total / tamano))
  return (
    <div className="paginacion">
      <p className="paginacion-total" role="status">{total === 1 ? `1 ${singular}` : `${total} ${plural}`}</p>
      {totalPaginas > 1 && (
        <nav className="paginacion-paginas" aria-label={etiqueta}>
          <button type="button" className="boton secundario" disabled={pagina <= 0} onClick={() => alCambiar(pagina - 1)}>
            Anterior
          </button>
          <span>Página {pagina + 1} de {totalPaginas}</span>
          <button type="button" className="boton secundario" disabled={pagina + 1 >= totalPaginas} onClick={() => alCambiar(pagina + 1)}>
            Siguiente
          </button>
        </nav>
      )}
    </div>
  )
}
