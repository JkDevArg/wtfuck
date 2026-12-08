-- ============================================================
--  V63: clave de usuario (filtro contra el spam en el primer contacto)
-- ============================================================
--
-- Quien la activa sigue siendo encontrable por su @usuario, pero quien todavia
-- no comparte un chat directo con el necesita la clave para abrirlo. Ver
-- `protocol/ClaveUsuario.kt` y `ClavesDeUsuario.kt`.
--
-- Se guarda SOLO el hash Argon2id ("argon2id$<sal>$<hash>", el mismo formato
-- que las contrasenas), nunca la clave. Es un dato de control y no contenido:
-- el buzon tonto no se toca.
--
-- Tabla aparte y no una columna de `usuario`, a proposito: `usuario` se lee en
-- muchos sitios (perfiles, busqueda, exportaciones) y un hash que viaja de
-- consulta en consulta termina, tarde o temprano, en una respuesta que no
-- debia. Aqui solo lo lee quien lo necesita.
--
-- Los contadores de intentos fallidos NO viven aqui: la rafaga va en memoria
-- (o Redis) con `Limitador`, y el cupo diario en `contador_uso`, como los
-- demas. Se borra con la cuenta: ON DELETE CASCADE.

CREATE TABLE clave_usuario (
    usuario_id    uuid PRIMARY KEY REFERENCES usuario(id) ON DELETE CASCADE,
    hash          text NOT NULL CHECK (hash LIKE 'argon2id$%'),
    creada_en     timestamptz NOT NULL DEFAULT now(),
    cambiada_en   timestamptz NOT NULL DEFAULT now()
);

-- Activarla, cambiarla y quitarla quedan en "lo que le paso a mi cuenta": si
-- alguien con el telefono en la mano la cambia, el dueno lo ve. La lista es
-- cerrada (V12, V43) y Postgres no deja agregarle un valor a un CHECK: se
-- reconstruye entera, la de la V43 mas tres. Sin esto, `Seguridad.anotar`
-- chocaba con la restriccion y el evento se perdia en silencio (lo destapo
-- `pruebas/clave-usuario.mjs`).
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
    'clave_usuario_activada', 'clave_usuario_cambiada', 'clave_usuario_quitada'
));
