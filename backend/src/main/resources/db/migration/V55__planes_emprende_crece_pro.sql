-- ---------------------------------------------------------------------
-- V55 · Los planes en la base son Emprende, Crece o Pro
--
-- Hasta la V54 el plan de un negocio era un texto libre
-- (`suscripciones.plan VARCHAR(40) DEFAULT 'BASICO'`, V10) y nada lo hacía
-- cumplir: la muestra decía `OPERADOR`, el alta escribía `BASICO` y cualquier
-- negocio usaba todo sin límite. La landing vende tres planes; esta
-- migración deja la columna a la altura: solo esos tres valores, con CHECK,
-- para que un plan mal escrito lo rechace el motor y no se descubra en
-- producción (`modelo.Plan` del backend lleva los mismos nombres).
--
-- ## suscripciones
--
-- * Los planes que ya existían (`OPERADOR`, `BASICO`, lo que sea que no
--   sea uno de los tres) pasan a PRO. Es a propósito: el negocio de la
--   muestra y los que ya operan no deben amanecer bloqueados por una regla
--   que antes no existía. Bajarlos de plan, si hace falta, lo decide la
--   plataforma después, con el cambio de plan.
-- * El valor por omisión es EMPRENDE: una empresa nueva está en prueba
--   (y la prueba vigente rige como Pro) y, al activarse, queda en Emprende
--   salvo que la plataforma elija otro.
-- * `plan_solicitado` y `plan_solicitado_en` guardan lo que el
--   administrador pidió y todavía no se atendió. Son nulas mientras no haya
--   una solicitud; la plataforma la atiende cambiando `plan`.
--
-- ## auditoria_plataforma
--
-- Cambiar el plan y solicitarlo quedan en la bitácora, y para eso la
-- tabla tiene que conocer las dos acciones nuevas. Se hace lo mismo que
-- en la V37 y la V48, y por lo mismo: el ENUM y las dos restricciones
-- escritas «cerradas» a propósito (V21). Un CHECK no se puede cambiar en
-- el sitio, así que se quitan y se vuelven a poner, y antes de tocar el
-- ENUM porque el motor no deja modificar una columna que una restricción
-- comprueba.
--
--   * CAMBIO_PLAN recae sobre una empresa y cambia algo que existía: lleva
--     valor anterior y valor nuevo.
--   * SOLICITUD_PLAN recae sobre una empresa y no cambia nada todavía: no
--     exige valor anterior.
--
-- Se listan las nueve acciones que ya existían (las de la V48) más las dos
-- nuevas, al final.
--
-- Requiere: V10 (suscripciones), V48 (auditoria_plataforma).
-- ---------------------------------------------------------------------

UPDATE suscripciones SET plan = 'PRO' WHERE plan NOT IN ('EMPRENDE','CRECE','PRO');

ALTER TABLE suscripciones
  MODIFY plan VARCHAR(10) NOT NULL DEFAULT 'EMPRENDE',
  ADD CONSTRAINT ck_suscripciones_plan CHECK (plan IN ('EMPRENDE','CRECE','PRO')),
  ADD COLUMN plan_solicitado VARCHAR(10) NULL AFTER plan,
  ADD COLUMN plan_solicitado_en DATETIME NULL AFTER plan_solicitado,
  ADD CONSTRAINT ck_suscripciones_plan_solicitado
    CHECK (plan_solicitado IS NULL OR plan_solicitado IN ('EMPRENDE','CRECE','PRO'));

ALTER TABLE auditoria_plataforma
  DROP CHECK ck_auditoria_plataforma_cambio,
  DROP CHECK ck_auditoria_plataforma_ambito;

ALTER TABLE auditoria_plataforma
  MODIFY accion ENUM('EMPRESA_ALTA',
                     'EMPRESA_ACTIVACION',
                     'EMPRESA_DESACTIVACION',
                     'UVT_ALTA',
                     'UVT_CAMBIO',
                     'IMPUESTO_ALTA',
                     'IMPUESTO_CAMBIO',
                     'USUARIO_DESBLOQUEO',
                     'CAMBIO_IDENTIDAD_EMPRESA',
                     'CAMBIO_PLAN',
                     'SOLICITUD_PLAN') NOT NULL;

ALTER TABLE auditoria_plataforma
  ADD CONSTRAINT ck_auditoria_plataforma_cambio CHECK (
    accion NOT IN ('EMPRESA_ACTIVACION','EMPRESA_DESACTIVACION',
                   'UVT_CAMBIO','IMPUESTO_CAMBIO','USUARIO_DESBLOQUEO',
                   'CAMBIO_IDENTIDAD_EMPRESA','CAMBIO_PLAN')
    OR valor_anterior IS NOT NULL),
  ADD CONSTRAINT ck_auditoria_plataforma_ambito CHECK (
    (accion IN ('EMPRESA_ALTA','EMPRESA_ACTIVACION','EMPRESA_DESACTIVACION',
                'USUARIO_DESBLOQUEO','CAMBIO_IDENTIDAD_EMPRESA',
                'CAMBIO_PLAN','SOLICITUD_PLAN')
     AND empresa_id IS NOT NULL)
    OR (accion IN ('UVT_ALTA','UVT_CAMBIO','IMPUESTO_ALTA','IMPUESTO_CAMBIO')
     AND empresa_id IS NULL));
