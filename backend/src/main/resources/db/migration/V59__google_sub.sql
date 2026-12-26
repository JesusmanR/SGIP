-- =====================================================================
-- SGIP · Migración V59 · La cuenta de Google con que se creó cada usuario
-- =====================================================================
--
-- Diseño: docs/superpowers/specs/2026-12-24-registro-google-design.md,
-- decisión 1 tras la revisión EGM; ADR-0041. Quien registra su negocio con
-- Google queda vinculado por `google_sub`, el identificador estable de su
-- cuenta en Google (el claim `sub` del ID token), y con él vuelve a entrar.
--
-- * El vínculo es el `sub` y nunca solo el correo: si una cuenta con clave
--   se pudiera abrir con cualquier cuenta de Google del mismo correo, quien
--   creó antes una cuenta de Google con un correo ajeno entraría a la cuenta
--   de esa persona (toma anticipada). Por eso solo lo llena el registro con
--   Google, al crear la cuenta.
-- * Queda nula en los usuarios que ya existen y en los que crea otra persona
--   (la plataforma o el administrador de la empresa): esos no entran con
--   Google.
-- * Única: una cuenta de Google abre una sola cuenta de SGIP. MySQL admite
--   varias filas nulas en un índice único.
-- * Binaria (utf8mb4_bin): el `sub` de OIDC distingue mayúsculas, y con la
--   intercalación de la tabla dos cuentas cuyo `sub` solo difiriera en
--   mayúsculas chocarían en el índice o se confundirían al buscar.
-- * No se guarda ningún token de Google.
--
-- Solo aditiva: ninguna fila cambia.
-- =====================================================================

ALTER TABLE usuarios
  ADD COLUMN google_sub VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL,
  ADD CONSTRAINT uq_usuarios_google_sub UNIQUE (google_sub);
