-- ============================================================
--  V65: el evento "consola_emitida" en lo que le paso a mi cuenta
-- ============================================================
--
-- `Consola.emitir` anota "consola_emitida" desde que existe la consola web
-- (L.8), pero ese tipo nunca entro en la lista cerrada de
-- `tipo_evento_seguridad_valido`. La insercion chocaba con la restriccion, el
-- savepoint de `Seguridad.anotar` se tragaba el error y solo quedaba en el log
-- "No se pudo anotar el evento consola_emitida". Resultado: emitir un acceso
-- administrativo -lo que el propio codigo dice que "no puede ser silencioso"-
-- no aparecia nunca en `GET /v1/moderacion/mis-eventos`. La bitacora de
-- `auditoria` si lo guardaba, pero esa la lee el staff, no el dueno de la
-- cuenta, que es quien tiene que poder notar que alguien con su telefono en la
-- mano abrio una consola.
--
-- Es la tercera vez que pasa lo mismo (V43 con la recuperacion, V63 con la
-- clave de usuario). Por eso, ademas de esta migracion, existe
-- `pruebas/eventos-seguridad.mjs`: lee los tipos que el servidor escribe en su
-- codigo fuente y los compara con la restriccion viva en la base, para que el
-- proximo tipo nuevo falle en la regresion y no en silencio en produccion.
--
-- Nota sobre "totp_activado": NO hace falta aqui. Activar el 2FA se anota como
-- tipo "ingreso" con {"accion":"totp_activado"} en el detalle, y "ingreso" ya
-- esta en la lista. No se pierde.
--
-- Postgres no deja agregarle un valor a un CHECK: se reconstruye entera, la de
-- la V63 mas uno. Las filas que ya existen cumplen la nueva (la lista solo
-- crece), asi que el ADD CONSTRAINT valida sin sorpresas.
ALTER TABLE evento_seguridad DROP CONSTRAINT IF EXISTS tipo_evento_seguridad_valido;
ALTER TABLE evento_seguridad ADD CONSTRAINT tipo_evento_seguridad_valido CHECK (tipo IN (
    'registro', 'ingreso', 'ingreso_fallido', 'sesion_cerrada',
    'dispositivo_nuevo', 'dispositivo_revocado',
    'clave_identidad_cambiada',
    'limite_excedido', 'denuncia_creada',
    'advertencia_recibida', 'restriccion_aplicada',
    'cuenta_suspendida', 'cuenta_restaurada',
    'staff_otorgado', 'staff_retirado',
    'recuperacion_fijada', 'recuperacion_usada',
    'clave_usuario_activada', 'clave_usuario_cambiada', 'clave_usuario_quitada',
    'consola_emitida'
));
