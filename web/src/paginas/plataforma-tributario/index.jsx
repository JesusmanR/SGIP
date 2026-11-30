import { Route, Routes } from 'react-router-dom'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import ResumenCifras from '../../componentes/comun/ResumenCifras.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { apiPlataformaTributario } from '../../servicios/api/plataforma-tributario.js'
import { NUMERO } from '../../servicios/formato.js'
import '../../estilos/plataforma-tributario.css'
import AlertaUvt from './AlertaUvt.jsx'
import SeccionImpuestos from './SeccionImpuestos.jsx'
import SeccionUvt from './SeccionUvt.jsx'
import { UVT_PESOS } from './formato.js'

/**
 * Cifras de lo ya cargado, sin consulta extra: las dos listas llegan completas (sin tope ni páginas).
 * Solo se pinta la cifra cuyos datos existen; si una lista falló o está vacía, esa cifra no aparece.
 */
function Resumen({ uvt, impuestos }) {
  const cifras = []
  if (uvt?.length > 0) {
    const reciente = uvt.reduce((a, b) => (b.anio > a.anio ? b : a))
    cifras.push({ rotulo: 'UVT más reciente', valor: UVT_PESOS.format(reciente.valor), pie: `Año ${reciente.anio}` })
    cifras.push({ rotulo: 'Años con UVT', valor: NUMERO.format(uvt.length) })
  }
  if (impuestos?.length > 0) cifras.push({ rotulo: 'Tipos de impuesto', valor: NUMERO.format(impuestos.length) })
  if (cifras.length === 0) return null
  return <ResumenCifras etiqueta="Resumen de datos tributarios" cifras={cifras} />
}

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
      <Resumen uvt={uvt.datos} impuestos={impuestos.datos} />
      <SeccionUvt uvt={uvt} alGuardar={alGuardarUvt} />
      <SeccionImpuestos impuestos={impuestos} />
    </div>
  )
}

/**
 * Sección Datos tributarios de la plataforma, solo del super administrador.
 * App.jsx la registra una sola vez como «/plataforma/tributario/*».
 */
export default function Seccion() {
  return (
    <Routes>
      <Route path="*" element={<Pagina />} />
    </Routes>
  )
}
