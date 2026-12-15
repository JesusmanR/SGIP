-- =====================================================================
-- SGIP · Migración V57 · El impuesto nacional al consumo (INC 8 %)
-- =====================================================================
--
-- Diseño: docs/superpowers/specs/2026-12-14-impuesto-consumo-design.md,
-- secciones 5.1 y 5.2. ADR-0038.
--
-- Un restaurante, una cafetería o un bar cobran el impuesto nacional al
-- consumo del 8 % (Arts. 512-1 num. 3 y 512-9 E.T.) en lugar del IVA. El
-- INC es un tipo más del catálogo de la plataforma: `tipos_impuesto` gana
-- una clase (IVA o INC) y una fila `INC_8`, y las reglas por categoría y por
-- producto sirven para los dos. Un producto lleva un solo impuesto, nunca
-- los dos.
--
-- ## Solo aditiva
--
-- Columnas nuevas con valor por defecto, una fila sembrada y dos vistas
-- redefinidas. Nada se borra y ninguna columna generada se toca:
--
--   · `ventas.total`, `cotizaciones.total` y `ventas.neto_a_recibir` siguen
--     siendo `subtotal - descuento + iva + envio` (y el neto, el total menos la
--     retención). `iva` de la cabecera sigue siendo el impuesto de TODAS las
--     líneas —el nombre es histórico: quiere decir «impuestos de la venta»— e
--     `inc` es la parte de esa suma que es INC. El IVA que se muestra es
--     `iva - inc`. Por eso el total ya incluye el INC sin cambiar de fórmula.
--   · Por línea, `tarifa_iva` y `valor_iva` siguen guardando el impuesto de
--     la línea, sea de la clase que sea, y `clase_impuesto` dice cuál. Las
--     devoluciones (`subtotal - descuento + valor_iva`) no cambian.
--   · Todo lo ya guardado es de IVA: las columnas nuevas arrancan en 'IVA' y
--     en cero, y `responsable_inc` arranca en falso. Con el interruptor
--     apagado nada cambia para ninguna empresa. Revertir es apagarlo: lo ya
--     vendido queda como se vendió.
--
-- ## v_regla_iva
--
-- Sigue dando una fila por producto. La regla ganadora se elige así:
--
--   1. la regla de producto vigente;
--   2. la regla de categoría vigente;
--   3. el INC por defecto, solo si la empresa es responsable del INC: una
--      fila virtual que apunta a `INC_8`, sin `regla_iva_id`. No se inserta
--      en `reglas_iva`, de modo que apagar el interruptor deja todo como
--      antes y no hay reglas que limpiar;
--   4. la regla general vigente.
--
-- La LATERAL de la V38 sigue siendo una sola por producto y sigue eligiendo
-- la regla real ganadora; ahora devuelve también la clase del tipo y si la
-- regla es específica (de producto o de categoría), y no cuenta las reglas de
-- clase INC mientras la empresa tenga el INC apagado: esas se ignoran y gana
-- la regla que sigue (la de categoría, después la general), exactamente como
-- si la de INC no existiera. Así una regla de INC creada con el interruptor
-- apagado no le quita el IVA a ningún producto. Las reglas de IVA se eligen
-- igual que en la V38. El INC por defecto es un LEFT JOIN
-- de una sola fila con `tipos_impuesto` por su código, fuera de la LATERAL:
-- no cuesta nada por producto. Si la plataforma desactiva `INC_8`, el
-- interruptor no tiene efecto, como si estuviera apagado. El tipo efectivo:
--
--   si la regla real es específica   → la regla real
--   si no, si hay INC por defecto    → INC_8, sin regla_iva_id
--   si no                            → la regla real general, o ninguna
--
-- Cada columna sale de ese mismo CASE, repetido en cada una a propósito: una
-- tabla derivada o una CTE encima impediría que MySQL fusione la vista dentro
-- de `v_precios_producto`, y esa fusión es la que lleva el filtro de empresa
-- hasta la LATERAL (V38, ADR-0029).
--
-- Después, cada impuesto lo activa SU interruptor:
--
--   · clase IVA, o sin tipo: como hasta hoy (no responsable de IVA →
--     NO_GRAVADO y tarifa 0; el umbral según `aplica_exclusion_umbral`);
--   · clase INC: solo llega aquí con el INC encendido (apagado, la LATERAL
--     la ignora), y cobra su tarifa aunque la empresa no sea responsable de
--     IVA. La regla apagada se conserva pero no se aplica.
--
-- La tarifa ya no depende de `regla_iva_id IS NULL` (V38) sino de que haya
-- tipo efectivo: la fila virtual del INC no tiene regla pero sí tarifa. La
-- vista expone al final `clase_impuesto` (la del tipo efectivo; 'IVA' cuando
-- no hay ninguno) y `responsable_inc`. Las columnas que ya había conservan
-- nombre y orden.
--
-- ## v_precios_producto
--
-- Copia de la V36 con tres únicos cambios:
--
--   1. la tabla derivada `b` lee además `tipo_impuesto_id` y `clase_impuesto`
--      de `v_regla_iva`;
--   2. `tributacion_sin_configurar` mira «sin tipo efectivo» y no
--      `regla_iva_id IS NULL`: vale 1 solo cuando la empresa es responsable
--      de IVA y el producto se queda sin ningún impuesto; si le aplica el INC
--      por defecto, vale 0;
--   3. `clase_impuesto` al final.
--
-- La tarifa y los totales se leen como siempre: precio × (1 + tarifa). El INC
-- no tiene umbral, de modo que `cerca_umbral` y el cruce de umbral no se
-- disparan con él.
--
-- ## Comprobación
--
-- Con un producto de precio de contado 10 000:
--
--   resp. IVA  resp. INC  regla                     resultado
--   cualquiera falso      las 4 filas del ADR-0024  idéntico a hoy
--   falso      verdadero  ninguna                   INC, 8 %, total 10 800
--   verdadero  verdadero  general IVA_19            INC, 8 %
--   verdadero  verdadero  categoría IVA_19          IVA, 19 %
--   falso      verdadero  categoría IVA_19          NO_GRAVADO, 0 %
--   verdadero  verdadero  producto EXCLUIDO         EXCLUIDO, 0 %
--   verdadero  falso      general IVA_19 y          IVA, 19 % (la de INC
--                         producto INC_8            no cuenta)
--   verdadero  falso      solo producto INC_8       vacío, 0 %, con aviso
--   falso      falso      solo producto INC_8       NO_GRAVADO, 0 %
--   verdadero  falso      general IVA_19 y          IVA, 19 %
--                         categoría INC_8
--   verdadero  verdadero  general IVA_19 y          INC, 8 % (la de
--                         categoría INC_8           categoría)
--   verdadero  verdadero  producto INC_8            INC, 8 %
--   falso      verdadero  ninguna, INC_8 inactivo   NO_GRAVADO, 0 %
--   verdadero  verdadero  ninguna                   INC, 8 %, sin aviso
--   verdadero  falso      ninguna                   vacío, 0 %, con aviso
--
-- Las comprueba ImpuestoConsumoConBaseTest.
-- =====================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- 1. El catálogo gana la clase y el INC
-- ---------------------------------------------------------------------
-- Las siete filas existentes quedan en IVA por el valor por defecto. La
-- vigencia del INC es la misma de los tipos sembrados en la V12.
ALTER TABLE tipos_impuesto
  ADD COLUMN clase ENUM('IVA','INC') NOT NULL DEFAULT 'IVA';

INSERT INTO tipos_impuesto
  (codigo, nombre, clase, tratamiento, tarifa, umbral_uvt, fundamento, vigente_desde, activo) VALUES
  ('INC_8', 'Impuesto al consumo 8 %', 'INC', 'GRAVADO', 0.0800, NULL,
   'Arts. 512-1 num. 3 y 512-9 E.T.', '2026-01-01', TRUE);


-- ---------------------------------------------------------------------
-- 2. El interruptor de la empresa
-- ---------------------------------------------------------------------
ALTER TABLE empresa_config
  ADD COLUMN responsable_inc BOOL NOT NULL DEFAULT FALSE;


-- ---------------------------------------------------------------------
-- 3. Las líneas dicen de qué clase fue su impuesto
-- ---------------------------------------------------------------------
ALTER TABLE venta_items
  ADD COLUMN clase_impuesto ENUM('IVA','INC') NOT NULL DEFAULT 'IVA';

ALTER TABLE cotizacion_items
  ADD COLUMN clase_impuesto ENUM('IVA','INC') NOT NULL DEFAULT 'IVA';


-- ---------------------------------------------------------------------
-- 4. La cabecera guarda la parte INC de sus impuestos
-- ---------------------------------------------------------------------
-- `inc` es una parte de `iva`, nunca más: el CHECK lo hace cumplir. Las filas
-- existentes quedan en cero, y `ck_ventas_importes` y
-- `ck_cotizaciones_importes` (V4) ya exigen `iva >= 0`, así que todas lo
-- cumplen al crearlo.
ALTER TABLE ventas
  ADD COLUMN inc DECIMAL(14,2) NOT NULL DEFAULT 0,
  ADD CONSTRAINT ck_ventas_inc CHECK (inc >= 0 AND inc <= iva);

ALTER TABLE cotizaciones
  ADD COLUMN inc DECIMAL(14,2) NOT NULL DEFAULT 0,
  ADD CONSTRAINT ck_cotizaciones_inc CHECK (inc >= 0 AND inc <= iva);


-- ---------------------------------------------------------------------
-- 5. v_regla_iva: la regla de producto, la de categoría, el INC por
--    defecto y la general, en ese orden
-- ---------------------------------------------------------------------
-- «Usa el INC por defecto» es, en cada columna:
--   COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
-- y solo puede ser verdad con `responsable_inc` encendido e `INC_8` activo,
-- porque así está escrito el JOIN.
CREATE OR REPLACE VIEW v_regla_iva AS
SELECT
  p.producto_id,
  p.empresa_id,
  CASE
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN inc.tipo_impuesto_id
    ELSE c.tipo_impuesto_id
  END                                    AS tipo_impuesto_id,
  CASE
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN inc.codigo
    ELSE c.codigo
  END                                    AS codigo_impuesto,
  CASE
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN inc.tratamiento
    -- Una regla real de INC: la LATERAL solo la elige con el INC encendido, y
    -- cobra aunque la empresa no sea responsable de IVA.
    WHEN c.clase = 'INC' THEN c.tratamiento
    -- IVA, o ningún tipo: como en la V38.
    WHEN COALESCE(ec.responsable_iva, FALSE) = FALSE THEN 'NO_GRAVADO'
    WHEN c.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND COALESCE(ec.aplica_exclusion_umbral, FALSE) = FALSE THEN 'GRAVADO'
    ELSE c.tratamiento
  END                                    AS tratamiento,
  CASE
    WHEN COALESCE(ec.aplica_exclusion_umbral, FALSE) = FALSE THEN NULL
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN inc.umbral_uvt
    ELSE c.umbral_uvt
  END                                    AS umbral_uvt,
  -- La tarifa depende de que haya tipo efectivo, no de que haya regla: la fila
  -- virtual del INC no tiene regla pero sí tarifa.
  CASE
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN inc.tarifa
    WHEN c.tipo_impuesto_id IS NULL THEN 0.0000
    WHEN c.clase = 'IVA' AND COALESCE(ec.responsable_iva, FALSE) = FALSE THEN 0.0000
    ELSE c.tarifa
  END                                    AS tarifa,
  CASE
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN NULL
    ELSE c.regla_iva_id
  END                                    AS regla_iva_id,
  COALESCE(ec.responsable_iva, FALSE)    AS responsable_iva,
  CASE
    WHEN COALESCE(c.especifica, FALSE) = FALSE AND inc.tipo_impuesto_id IS NOT NULL
      THEN inc.clase
    ELSE COALESCE(c.clase, 'IVA')
  END                                    AS clase_impuesto,
  COALESCE(ec.responsable_inc, FALSE)    AS responsable_inc
FROM productos p
LEFT JOIN empresa_config ec ON ec.empresa_id = p.empresa_id
-- Una sola fila, por la clave única del código, y solo para la empresa que
-- encendió el interruptor. Sin fila de configuración, `ec.responsable_inc` es
-- NULL y el JOIN no encuentra nada: la empresa se trata como no responsable.
LEFT JOIN tipos_impuesto inc
       ON inc.codigo = 'INC_8'
      AND inc.activo = TRUE
      AND ec.responsable_inc = TRUE
-- LEFT y ON TRUE: el producto sin regla aplicable sigue saliendo, como desde
-- la V34. La LATERAL es la de la V38, con la clase y `especifica` de más y un
-- filtro: una regla de INC solo cuenta con el interruptor encendido. Apagado,
-- se ignora y gana la regla que sigue (categoría, después general), como si la
-- de INC no existiera. Las reglas de IVA se eligen igual que en la V38.
LEFT JOIN LATERAL (
  SELECT ti.tipo_impuesto_id, ti.codigo, ti.clase, ti.tratamiento, ti.umbral_uvt, ti.tarifa,
         ri.regla_iva_id,
         (ri.producto_id IS NOT NULL OR ri.categoria_id IS NOT NULL) AS especifica
  FROM reglas_iva ri
  JOIN tipos_impuesto ti
    ON ti.tipo_impuesto_id = ri.tipo_impuesto_id
   AND ti.activo = TRUE
  WHERE ri.empresa_id = p.empresa_id
    AND (ti.clase <> 'INC' OR COALESCE(ec.responsable_inc, FALSE) = TRUE)
    AND (ri.producto_id = p.producto_id
         OR (ri.producto_id IS NULL
             AND (ri.categoria_id IS NULL OR ri.categoria_id = p.categoria_id)))
    AND CURDATE() >= ri.vigente_desde
    AND (ri.vigente_hasta IS NULL OR CURDATE() <= ri.vigente_hasta)
  ORDER BY (ri.producto_id IS NOT NULL) DESC,
           (ri.categoria_id IS NOT NULL) DESC,
           ri.vigente_desde DESC,
           ri.regla_iva_id DESC
  LIMIT 1
) AS c ON TRUE;


-- ---------------------------------------------------------------------
-- 6. v_precios_producto: el aviso mira el tipo efectivo y sale la clase
-- ---------------------------------------------------------------------
-- Copia de la V36. Los tres cambios están marcados con «V57».
CREATE OR REPLACE VIEW v_precios_producto AS
SELECT
  b.producto_id,
  b.empresa_id,
  b.codigo,
  b.sku,
  b.nombre,
  b.presentacion,
  b.descripcion,
  b.codigo_barras,
  b.categoria_id,
  b.categoria,
  b.proveedor_id,
  b.proveedor,
  b.costo,
  b.existencia,
  b.existencia_minima,
  b.estado_stock,
  b.precio_contado,
  b.precio_credito,
  b.base_contado,
  b.base_credito,
  b.factor_contado,
  b.factor_credito,
  b.codigo_impuesto,
  b.tratamiento                          AS tratamiento_iva,
  b.umbral_uvt,
  ROUND(b.umbral_uvt * fn_valor_uvt(CURDATE()), 2) AS umbral_pesos,
  CASE
    -- V57: sin tipo efectivo, no sin regla. El INC por defecto no tiene regla.
    WHEN b.responsable_iva = TRUE AND b.tipo_impuesto_id IS NULL THEN 1
    WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND fn_valor_uvt(CURDATE()) IS NULL THEN 1
    ELSE 0
  END                                    AS tributacion_sin_configurar,
  CASE
    WHEN b.tratamiento IN ('EXCLUIDO', 'EXENTO', 'NO_GRAVADO') THEN 0
    WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND b.precio_contado <= b.umbral_uvt * fn_valor_uvt(CURDATE()) THEN 0
    ELSE COALESCE(b.tarifa, 0)
  END                                    AS tarifa_contado,
  CASE
    WHEN b.tratamiento IN ('EXCLUIDO', 'EXENTO', 'NO_GRAVADO') THEN 0
    WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND b.precio_credito <= b.umbral_uvt * fn_valor_uvt(CURDATE()) THEN 0
    ELSE COALESCE(b.tarifa, 0)
  END                                    AS tarifa_credito,
  b.precio_contado * (1 +
    CASE
      WHEN b.tratamiento IN ('EXCLUIDO', 'EXENTO', 'NO_GRAVADO') THEN 0
      WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
           AND b.precio_contado <= b.umbral_uvt * fn_valor_uvt(CURDATE()) THEN 0
      ELSE COALESCE(b.tarifa, 0)
    END)                                 AS total_contado,
  b.precio_credito * (1 +
    CASE
      WHEN b.tratamiento IN ('EXCLUIDO', 'EXENTO', 'NO_GRAVADO') THEN 0
      WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
           AND b.precio_credito <= b.umbral_uvt * fn_valor_uvt(CURDATE()) THEN 0
      ELSE COALESCE(b.tarifa, 0)
    END)                                 AS total_credito,
  CASE
    WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND b.precio_contado
             BETWEEN b.umbral_uvt * fn_valor_uvt(CURDATE()) * 0.90
                 AND b.umbral_uvt * fn_valor_uvt(CURDATE())
    THEN 1 ELSE 0
  END                                    AS cerca_umbral,
  CASE
    WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND b.precio_credito
             BETWEEN b.umbral_uvt * fn_valor_uvt(CURDATE()) * 0.90
                 AND b.umbral_uvt * fn_valor_uvt(CURDATE())
    THEN 1 ELSE 0
  END                                    AS cerca_umbral_credito,
  CASE
    WHEN b.tratamiento = 'EXCLUIDO_HASTA_UMBRAL'
         AND b.precio_contado <= b.umbral_uvt * fn_valor_uvt(CURDATE())
         AND b.precio_credito >  b.umbral_uvt * fn_valor_uvt(CURDATE())
    THEN 1 ELSE 0
  END                                    AS cruza_umbral_en_credito,
  (SELECT i.ruta FROM producto_imagenes i
    WHERE i.empresa_id  = b.empresa_id
      AND i.producto_id = b.producto_id
      AND i.principal   = TRUE)          AS imagen_principal,
  ROUND(CAST((b.precio_contado - b.costo) * 100 AS DECIMAL(34,14)) / NULLIF(b.costo, 0), 2)
                                         AS margen_contado,
  ROUND(CAST((b.precio_credito - b.costo) * 100 AS DECIMAL(34,14)) / NULLIF(b.costo, 0), 2)
                                         AS margen_credito,
  b.precio_fijo_contado,
  b.precio_fijo_credito,
  CASE WHEN b.base_contado = 'SOBRE_PRECIO'
       THEN ROUND(CAST((b.factor_contado - 1) * 100 AS DECIMAL(34,14)) / (2 - b.factor_contado), 2)
       ELSE ROUND((b.factor_contado - 1) * 100, 2)
  END                                    AS porcentaje_contado,
  CASE WHEN b.base_credito = 'SOBRE_PRECIO'
       THEN ROUND(CAST((b.factor_credito - 1) * 100 AS DECIMAL(34,14)) / (2 - b.factor_credito), 2)
       ELSE ROUND((b.factor_credito - 1) * 100, 2)
  END                                    AS porcentaje_credito,
  b.regla_propia_contado,
  b.regla_propia_credito,
  -- V57: la clase del impuesto, al final para no mover ninguna columna.
  b.clase_impuesto
FROM (
  SELECT
    p.producto_id,
    p.empresa_id,
    p.codigo,
    p.sku,
    p.nombre,
    p.presentacion,
    p.descripcion,
    p.codigo_barras,
    c.categoria_id,
    c.nombre                             AS categoria,
    pr.proveedor_id,
    pr.razon_social                      AS proveedor,
    p.costo,
    p.existencia,
    p.existencia_minima,
    p.estado_stock,
    -- Los dos únicos sitios donde se decide un precio. Sin ninguna regla,
    -- ninguna rama tiene con qué calcular y el resultado es NULL, nunca cero.
    CASE WHEN mc.precio_fijo IS NOT NULL THEN mc.precio_fijo
         WHEN mc.forma_calculo = 'SOBRE_PRECIO'
         THEN ROUND(p.costo / (2 - mc.factor), 0)
         ELSE ROUND(p.costo * mc.factor, 0)
    END                                  AS precio_contado,
    CASE WHEN mk.precio_fijo IS NOT NULL THEN mk.precio_fijo
         WHEN mk.forma_calculo = 'SOBRE_PRECIO'
         THEN ROUND(p.costo / (2 - mk.factor), 0)
         ELSE ROUND(p.costo * mk.factor, 0)
    END                                  AS precio_credito,
    CASE WHEN mc.precio_fijo IS NULL THEN mc.forma_calculo END AS base_contado,
    CASE WHEN mk.precio_fijo IS NULL THEN mk.forma_calculo END AS base_credito,
    mc.factor                            AS factor_contado,
    mk.factor                            AS factor_credito,
    mc.precio_fijo                       AS precio_fijo_contado,
    mk.precio_fijo                       AS precio_fijo_credito,
    COALESCE(mc.es_propia, 0)            AS regla_propia_contado,
    COALESCE(mk.es_propia, 0)            AS regla_propia_credito,
    ri.codigo_impuesto,
    ri.tratamiento,
    ri.umbral_uvt,
    ri.responsable_iva,
    ri.regla_iva_id,
    ri.tarifa,
    -- V57: el tipo efectivo y su clase.
    ri.tipo_impuesto_id,
    ri.clase_impuesto
  FROM productos p
  JOIN categorias  c  ON c.categoria_id  = p.categoria_id
                     AND c.empresa_id    = p.empresa_id
  JOIN proveedores pr ON pr.proveedor_id = p.proveedor_id
                     AND pr.empresa_id   = p.empresa_id
  LEFT JOIN v_regla_margen mc ON mc.producto_id = p.producto_id
                             AND mc.empresa_id  = p.empresa_id
                             AND mc.forma_pago  = 'CONTADO'
  LEFT JOIN v_regla_margen mk ON mk.producto_id = p.producto_id
                             AND mk.empresa_id  = p.empresa_id
                             AND mk.forma_pago  = 'CREDITO'
  LEFT JOIN v_regla_iva    ri ON ri.producto_id = p.producto_id
                             AND ri.empresa_id  = p.empresa_id
  WHERE p.activo = 1
) AS b;
