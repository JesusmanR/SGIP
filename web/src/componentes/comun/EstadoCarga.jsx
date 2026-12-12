import '../../estilos/comun.css'

/** Indicador de «cargando» (región de estado para lectores de pantalla). Lo usan las pantallas mientras `useDatos` espera. */
export default function EstadoCarga({ mensaje = 'Cargando…' }) {
  return (
    <div className="estado-comun" role="status">
      <div className="estado-esqueleto" aria-hidden="true">
        <span className="estado-barra estado-barra--titulo" />
        <span className="estado-barra estado-barra--fila" />
        <span className="estado-barra estado-barra--fila" />
        <span className="estado-barra estado-barra--fila" />
      </div>
      <p><span className="estado-giro" aria-hidden="true" />{mensaje}</p>
    </div>
  )
}
