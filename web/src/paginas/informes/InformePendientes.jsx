import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import { fechaDia } from '../../servicios/fechas.js'
import { fechaCorta } from '../../servicios/formato.js'
import { BarraDeFiltros, Cifras, Nota, Resultado, TablaPaginada, unidades, useInforme } from './piezas.jsx'
import '../../estilos/informes.css'

// Informe de encargos pendientes de reposición: lo vendido sin existencia que aún espera mercancía.
export const NOMBRE = 'pendientes-reposicion'

const VACIO = {
  PENDIENTE: 'No hay encargos pendientes de reposición.',
  LLEGO: 'No hay encargos cuyo producto ya haya llegado.',
}

const COLUMNAS = [
  // La fecha es la de Bogotá, tal como la manda el servidor: no se convierte de zona.
  { clave: 'fecha', titulo: 'Fecha', render: (f) => fechaCorta(f.fecha) },
  { clave: 'venta', titulo: 'Venta' },
  { clave: 'cliente', titulo: 'Cliente' },
  {
    clave: 'producto', titulo: 'Producto', principal: true,
    render: (f) => (<><span>{f.producto}</span> <span className="informes-codigo informes-codigo--aparte">{f.codigo}</span></>),
  },
  { clave: 'unidades', titulo: 'Unidades', numerica: true, render: (f) => unidades(f.unidades) },
  { clave: 'entregaEstimada', titulo: 'Entrega estimada', render: (f) => fechaDia(f.entregaEstimada) },
  { clave: 'vendedor', titulo: 'Vendedor' },
  { clave: 'autorizo', titulo: 'Autorizó', render: (f) => f.autorizo || '—' },
]

/** Encargos por reponer o que ya llegaron (RF-69). */
export default function InformePendientes({ filtros, pagina, alCambiar, alCambiarPagina }) {
  const consulta = useInforme(NOMBRE, filtros, pagina)
  // Estado mostrado: pendientes por omisión, o los que ya llegaron.
  const estado = filtros.estado === 'LLEGO' ? 'LLEGO' : 'PENDIENTE'

  return (
    <>
      <BarraDeFiltros informe={NOMBRE} filtrosDeDescarga={filtros} error={consulta.error}>
        <div className="campo">
          <label htmlFor="informe-estado"><span>Estado</span></label>
          <select id="informe-estado" value={estado} onChange={(e) => alCambiar({ estado: e.target.value })}>
            <option value="PENDIENTE">Pendientes</option>
            <option value="LLEGO">Ya llegó</option>
          </select>
        </div>
      </BarraDeFiltros>
      <Resultado consulta={consulta}>
        {(datos) => (
          <>
            <Cifras etiqueta="Cifras de los pendientes de reposición" items={[
              { rotulo: 'Encargos pendientes', icono: 'invoice', tonoIcono: 'azul', valor: unidades(datos.encargos), pie: 'Líneas de venta' },
              { rotulo: 'Unidades por reponer', icono: 'truck', tonoIcono: 'naranja', valor: unidades(datos.unidadesPorReponer), pie: 'Lo que pidieron los clientes' },
              { rotulo: 'Unidades bajo cero en bodega', icono: 'box', tonoIcono: 'naranja', valor: unidades(datos.unidadesBajoCero), pie: 'Solo productos activos' },
            ]} />
            <Nota>
              Las dos cifras de faltantes pueden diferir: la primera suma lo que los clientes encargaron y la segunda,
              lo que falta en bodega. Pasa, por ejemplo, con recepciones parciales o salidas sin encargo.
              {estado === 'LLEGO' && ' Las cifras de arriba son de lo que sigue pendiente hoy y no cambian con este filtro.'}
            </Nota>
            {datos.totalFilas === 0 ? (
              <EstadoVacio titulo={VACIO[estado]} />
            ) : (
              <TablaPaginada etiqueta="Pendientes de reposición" columnas={COLUMNAS} datos={datos}
                             pagina={consulta.paginaMostrada} alCambiarPagina={alCambiarPagina} />
            )}
          </>
        )}
      </Resultado>
    </>
  )
}
