package com.wtfuck.app.datos

import com.wtfuck.protocol.UsuarioPublico

/**
 * La ultima copia conocida de MI perfil, guardada en este telefono.
 *
 * ## Por que existe
 *
 * `miPerfil` se llenaba solo con `api.miPerfil()`. Sin servidor -sin red, el
 * servidor caido, un arranque antes de que vuelva el `adb reverse`- se quedaba
 * en null, y la cabecera de Chats y el "Tu estado" salian con las iniciales en
 * vez de la foto. La foto en si si estaba: Coil la tiene en su cache de disco,
 * como las de los contactos, que se ven bien sin red. Lo que faltaba era el
 * `avatarVersion` para armar la URL, y ese solo vivia en memoria.
 *
 * Se guarda en `ajuste_local` -dentro de la base cifrada-, no en prefs: lleva
 * la identidad publica y el nombre, y esta tabla existe justo para eso.
 *
 * ## Lo que NO se guarda aqui
 *
 * La privacidad. Esa sigue saliendo solo del servidor a proposito: dibujar una
 * copia vieja como si fuera la configuracion vigente es el defecto que se
 * corrigio en `Repositorio.privacidad`. Un avatar desactualizado es una foto
 * vieja; unos ajustes desactualizados son una mentira sobre quien te ve.
 */
object PerfilGuardado {

    const val CLAVE = "mi_perfil"

    fun codificar(p: UsuarioPublico): String = jsonApp.encodeToString(UsuarioPublico.serializer(), p)

    /**
     * La copia guardada, si es de quien tiene la sesion abierta.
     *
     * Comparar el username no sobra: cerrar sesion borra la copia, pero si ese
     * borrado no llego a hacerse -la app murio a la mitad-, la siguiente cuenta
     * veria la foto y el nombre de la anterior. Mejor iniciales que la cara de
     * otra persona.
     */
    fun leer(guardado: String?, yo: String?): UsuarioPublico? {
        if (guardado.isNullOrBlank() || yo.isNullOrBlank()) return null
        val p = runCatching { jsonApp.decodeFromString(UsuarioPublico.serializer(), guardado) }.getOrNull()
            ?: return null
        return p.takeIf { it.username.equals(yo, ignoreCase = true) }
    }
}
