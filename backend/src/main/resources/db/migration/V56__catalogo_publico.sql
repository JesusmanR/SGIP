-- ---------------------------------------------------------------------
-- V56 · El catálogo público con código QR (plan Pro)
--
-- Cada empresa puede publicar su catálogo en un enlace que se reparte con
-- un código QR. Dos columnas en `empresas`:
--
-- * `catalogo_clave` es la parte secreta del enlace: 32 caracteres de
--   base64url que genera el servicio la primera vez que se enciende. Es un
--   enlace de capacidad (quien lo tiene, ve el catálogo), no una contraseña,
--   y por eso se guarda en claro: el administrador necesita volver a ver su
--   QR. La colación `ascii_bin` importa: base64url distingue mayúsculas y la
--   colación por omisión no, de modo que `A…` y `a…` chocarían en el
--   UNIQUE. Es nula hasta que se enciende por primera vez.
-- * `catalogo_activo` es el interruptor. Nace apagado: esta migración no
--   publica nada de nadie.
--
-- Las columnas no se mapean en la entidad `Empresa` (Hibernate ignora las
-- no mapeadas con `ddl-auto validate`): las lee y escribe un repositorio
-- JDBC propio, para que `EmpresaResumen`, que `GET /empresa` entrega
-- también al vendedor, nunca pueda llevar la clave.
-- ---------------------------------------------------------------------

ALTER TABLE empresas
    ADD COLUMN catalogo_clave  CHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN catalogo_activo BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT uq_empresas_catalogo_clave UNIQUE (catalogo_clave);
