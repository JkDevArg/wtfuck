-- ============================================================
--  V64: como se abrio un chat directo
-- ============================================================
--
-- Para la tarjeta de contexto de un desconocido: "llego a ti con tu enlace",
-- "conocia tu clave de usuario", "comparten un grupo" o "tenia tu @usuario".
-- Ver `OrigenDirecta` en el protocolo y `Repo.crearDirecta`.
--
-- Lo decide el SERVIDOR con lo que comprueba al crear el chat, no lo que diga
-- el cliente: el cliente que abre el chat es justo el que podria mentir.
--
-- No es contenido: es como se conocieron dos cuentas, algo que el servidor ya
-- sabe en el momento (el enlace y la clave pasan por el). Se guarda en vez de
-- olvidarlo para poder contarselo a quien recibe el chat, y solo a el. NULL en
-- los chats anteriores a esta migracion y en grupos y canales.

ALTER TABLE conversacion
    ADD COLUMN origen text
        CHECK (origen IS NULL OR origen IN ('enlace', 'clave', 'grupo', 'usuario'));
