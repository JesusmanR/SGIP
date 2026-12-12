import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import { costoEnPesos, fechaCorta } from '../../servicios/formato.js'
import {
  BarraDeFiltros, Cifras, FiltroCategoria, FiltroFecha, PeriodoUsado, Resultado, TablaPaginada, entreFechas, pesos,
  unidades, useInforme,
} from './piezas.jsx'
import '../../estilos/informes.css'

// Informe de productos sin movimiento en un periodo (por fechas y categoría), para detectar inventario parado.
export const NOMBRE = 'sin-movimiento'

const COLUMNAS = [
  { clave: 'codigo', titulo: 'Código', render: (f) => <span className="informes-codigo">{f.codigo}</span> },
  { clave: 'nombre', titulo: 'Producto', principal: true },
  { clave: 'existencia', titulo: 'Existencia', numerica: true, render: (f) => unidades(f.existencia) },
  { clave: 'costo', titulo: 'Costo', numerica: true, render: (f) => costoEnPesos(f.costo) },
  { clave: 'capital', titulo: 'Capital', numerica: true, render: (f) => pesos(f.capital) },
  // La hora es la de Bogotá, tal como la manda el servidor: no se convierte de zona.
  { clave: 'ultimaVenta', titulo: 'Última venta', render: (f) => (f.ultimaVenta ? fechaCorta(f.ultimaVenta) : 'Nunca') },
]

/** Productos activos con existencia que no se vendieron en el período (RF-58). */
export default function InformeSinMovimiento({ filtros, pagina, categorias, alCambiar, alCambiarPagina }) {
  const consulta = useInforme(NOMBRE, filtros, pagina)

  return (
    <>
      <BarraDeFiltros informe={NOMBRE} filtrosDeDescarga={filtros} error={consulta.error}>
        <FiltroFecha id="desde" etiqueta="Desde" valor={filtros.desde} alCambiar={alCambiar} />
        <FiltroFecha id="hasta" etiqueta="Hasta" valor={filtros.hasta} alCambiar={alCambiar} />
        <FiltroCategoria categorias={categorias} valor={filtros.categoriaId} alCambiar={alCambiar} />
      </BarraDeFiltros>
      <Resultado consulta={consulta}>
        {(datos) => (
          <>
            <PeriodoUsado periodo={datos.periodo} />
            <Cifras etiqueta="Cifras de los productos sin movimiento" items={[
              { rotulo: 'Referencias quietas', icono: 'clock', tonoIcono: 'azul', valor: unidades(datos.referencias) },
              { rotulo: 'Capital inmovilizado', icono: 'cash', tonoIcono: 'verde', valor: pesos(datos.capital), pie: 'Existencia por costo' },
            ]} />
            {datos.totalFilas === 0 ? (
              <EstadoVacio titulo={`No hay productos sin ventas entre ${entreFechas(datos.periodo)}.`}
                           detalle="Todo lo que tienes en bodega tuvo al menos una venta en ese período." />
            ) : (
              <TablaPaginada etiqueta="Productos sin movimiento" columnas={COLUMNAS} datos={datos}
                             pagina={consulta.paginaMostrada} alCambiarPagina={alCambiarPagina} />
            )}
          </>
        )}
      </Resultado>
    </>
  )
}
