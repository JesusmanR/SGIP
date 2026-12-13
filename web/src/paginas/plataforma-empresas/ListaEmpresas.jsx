import { Link } from 'react-router'
import Avatar from '../../componentes/comun/Avatar.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import ResumenCifras from '../../componentes/comun/ResumenCifras.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { apiPlataformaEmpresas } from '../../servicios/api/plataforma-empresas.js'
import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { NUMERO } from '../../servicios/formato.js'
import { nombreDePlan } from '../../servicios/plan.js'
import EstadoEmpresa from './EstadoEmpresa.jsx'
import '../../estilos/plataforma-empresas.css'

const COLUMNAS = [
  {
    clave: 'razonSocial', titulo: 'Empresa', principal: true,
    render: (e) => (
      <span className="nombre-con-avatar">
        <Avatar nombre={e.razonSocial} />
        <Link to={`/plataforma/empresas/${e.empresaId}`}>{e.razonSocial}</Link>
      </span>
    ),
  },
  { clave: 'nit', titulo: 'Documento', render: (e) => `${e.tipoDocumento ?? 'NIT'} ${e.nit}` },
  { clave: 'ciudad', titulo: 'Ciudad', render: (e) => e.ciudad || '—' },
  {
    clave: 'plan', titulo: 'Plan',
    render: (e) => (
      <>
        {nombreDePlan(e.plan) || '—'}
        {e.planSolicitado && <InsigniaEstado tono="info" bloque>Solicitó {nombreDePlan(e.planSolicitado)}</InsigniaEstado>}
      </>
    ),
  },
  { clave: 'usuarios', titulo: 'Usuarios', numerica: true, render: (e) => NUMERO.format(e.usuarios) },
  { clave: 'estado', titulo: 'Estado', render: (e) => <EstadoEmpresa estado={e.estado} /> },
]

const NUEVA = <Link to="/plataforma/empresas/nueva" className="boton enlace-boton">Nueva empresa</Link>

/**
 * Cuenta las empresas por estado. Es lo único que el panel puede decir con datos reales: no hay una
 * ruta de resumen, así que sale de la propia lista, que el servidor devuelve completa (sin tope ni páginas).
 */
function Resumen({ empresas }) {
  const de = (estado) => NUMERO.format(empresas.filter((e) => e.estado === estado).length)
  return (
    <ResumenCifras
      etiqueta="Resumen de empresas"
      cifras={[
        { rotulo: 'Empresas', icono: 'building', tonoIcono: 'morado', valor: NUMERO.format(empresas.length) },
        { rotulo: 'Activas', icono: 'check', tonoIcono: 'verde', valor: de('ACTIVA'), tono: 'exito' },
        { rotulo: 'En prueba', icono: 'clock', tonoIcono: 'naranja', valor: de('PRUEBA'), tono: 'aviso' },
        { rotulo: 'Desactivadas', icono: 'close', tonoIcono: 'azul', valor: de('DESACTIVADA') },
      ]}
    />
  )
}

/** Pantallas 70 y 71 · las empresas clientes de la plataforma. */
export default function ListaEmpresas() {
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(() => apiPlataformaEmpresas.listar(), [])

  let cuerpo
  if (sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (error) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else if (cargando && !datos) cuerpo = <EstadoCarga mensaje="Cargando empresas…" />
  else if (datos.length === 0) {
    cuerpo = (
      <EstadoVacio
        titulo="Todavía no hay empresas"
        detalle="Da de alta la primera, con la persona que la va a administrar."
      />
    )
  } else {
    cuerpo = (
      <>
        <Resumen empresas={datos} />
        <TablaOTarjetas etiqueta="Empresas" columnas={COLUMNAS} filas={datos} claveFila={(e) => e.empresaId} />
      </>
    )
  }

  return (
    <div className="contenido plataforma-empresas">
      <EncabezadoPagina
        titulo="Empresas"
        subtitulo="Las tiendas que usan SGIP. Aquí se administran sus cuentas; sus productos, ventas e inventario no se ven."
        acciones={sinPermiso ? null : NUEVA}
      />
      {cuerpo}
    </div>
  )
}
