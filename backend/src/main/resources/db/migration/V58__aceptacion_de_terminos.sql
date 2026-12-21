-- =====================================================================
-- SGIP · Migración V58 · Qué términos aceptó cada quien, y cuándo
-- =====================================================================
--
-- Diseño: docs/superpowers/specs/2026-12-21-registro-autoservicio-design.md,
-- sección 5.5. Quien registra su propio negocio acepta los términos y la
-- política de datos; dos columnas en `usuarios` guardan esa aceptación:
--
-- * `terminos_version` es la versión del texto que se aceptó, que es su
--   fecha («2026-12-21»). La vigente vive en una constante del servidor
--   (`TerminosDelServicio`): todo cambio del texto cambia la versión.
-- * `terminos_aceptados_en` es el momento, en hora de Bogotá. Lo escribe la
--   aplicación con su reloj (ADR-0030), y por eso no lleva valor por omisión.
--
-- Las dos quedan nulas en los usuarios que ya existen y en los que crea otra
-- persona (la plataforma o el administrador de la empresa): nadie les mostró
-- ese texto. El CHECK exige las dos o ninguna: una versión sin fecha, o una
-- fecha sin versión, no prueba nada.
--
-- Solo aditiva: ninguna fila cambia.
-- =====================================================================

ALTER TABLE usuarios
  ADD COLUMN terminos_version      VARCHAR(20) NULL,
  ADD COLUMN terminos_aceptados_en DATETIME    NULL,
  ADD CONSTRAINT ck_usuarios_terminos
    CHECK ((terminos_version IS NULL) = (terminos_aceptados_en IS NULL));
