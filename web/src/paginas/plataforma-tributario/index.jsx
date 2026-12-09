import { Route, Routes } from 'react-router'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import ResumenCifras from '../../componentes/comun/ResumenCifras.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { apiPlataformaTributario } from '../../servicios/api/plataforma-tributario.js'
import '../../estilos/plataforma-tributario.css'
import AlertaUvt from './AlertaUvt.jsx'
import SeccionImpuestos from './SeccionImpuestos.jsx'
import SeccionUvt from './SeccionUvt.jsx'
import { UVT_PESOS } from './formato.js'

/**
 * La única cifra que no repite lo que ya cuenta una tabla: la UVT del año mayor, de la lista ya
 * cargada (completa, sin tope ni páginas). Si la lista falló o está vacía, no se pinta.
 */
/** Cifra de la UVT del año más reciente. */
function Resumen({ uvt }) {
  if (!(uvt?.length > 0)) return null
  const reciente = uvt.reduce((a, b) => (b.anio > a.anio ? b : a))
  return (
    <ResumenCifras
      etiqueta="Resumen de datos tributarios"
      cifras={[{ rotulo: 'UVT más reciente', valor: UVT_PESOS.format(reciente.valor), pie: `Año ${reciente.anio}` }]}
    />
  )
}

// Se piden por separado la UVT, su alerta y los impuestos; guardar una UVT recarga la lista y la alerta.
function Pagina() {
  const uvt = useDatos(() => apiPlataformaTributario.listarUvt(), [])
  const alerta = useDatos(() => apiPlataformaTributario.alertaUvt(), [])
  const impuestos = useDatos(() => apiPlataformaTributario.listarImpuestos(), [])

  // Al fijar un año cambia la lista y puede apagarse la alerta: se piden las dos.
  const alGuardarUvt = () => { uvt.recargar(); alerta.recargar() }

  return (
    <div className="contenido plataforma-tributario">
      <EncabezadoPagina
        titulo="Datos tributarios"
        subtitulo="Los valores nacionales que usan todas las tiendas: la UVT de cada año y los impuestos."
      />
      <AlertaUvt alerta={alerta.datos} />
      <Resumen uvt={uvt.datos} />
      <SeccionUvt uvt={uvt} alGuardar={alGuardarUvt} />
      <SeccionImpuestos impuestos={impuestos} />
    </div>
  )
}

/**
 * Sección Datos tributarios de la plataforma, solo del super administrador.
 * App.jsx la registra una sola vez como «/plataforma/tributario/*».
 */
// Sección Datos tributarios de la plataforma (solo SUPER_ADMIN): UVT por año y catálogo de impuestos.
export default function Seccion() {
  return (
    <Routes>
      <Route path="*" element={<Pagina />} />
    </Routes>
  )
}
