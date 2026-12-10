import { Link, Route, Routes } from 'react-router'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import '../../estilos/caja.css'
import '../../estilos/cotizaciones.css'
import DetalleCotizacion from './DetalleCotizacion.jsx'
import ListaCotizaciones from './ListaCotizaciones.jsx'
import NuevaCotizacion from './NuevaCotizacion.jsx'

/** Lo que cuelga de `/cotizaciones`: la lista, la nueva y el detalle. App.jsx la registra una sola vez como «/*». */
// Rutas de la sección Cotizaciones: lista, nueva y detalle (`/cotizaciones/:id`).
export default function Rutas() {
  return (
    <Routes>
      <Route index element={<ListaCotizaciones />} />
      <Route path="nueva" element={<NuevaCotizacion />} />
      <Route path=":id" element={<DetalleCotizacion />} />
      <Route
        path="*"
        element={(
          <div className="contenido seccion-caja seccion-cotizaciones">
            <EstadoVacio titulo="Esta página no existe" accion={<Link to="/cotizaciones">Volver a cotizaciones</Link>} />
          </div>
        )}
      />
    </Routes>
  )
}
