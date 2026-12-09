package com.wtfuck.app.datos

/**
 * Aviso antes de compartir la pantalla con alguien que no está en tus
 * contactos.
 *
 * ## Por qué
 *
 * "Comparte tu pantalla y te ayudo" es el final de casi todas las estafas de
 * falso soporte: con la pantalla a la vista, quien llama lee el código de
 * verificación que llega por SMS, la clave que escribes en el banco o la
 * notificación del pago. El permiso del sistema no ayuda aquí: pregunta QUÉ
 * compartir, no CON QUIÉN, y para ese momento la persona ya decidió confiar.
 *
 * ## Cuándo sale
 *
 * Si alguien de la llamada no está en tus contactos. A diferencia de la
 * tarjeta de contexto, NO importa si ya le escribiste: el estafador conversa
 * primero justamente para dejar de parecer un extraño. Es la misma regla que
 * la alerta de estafas ([AlertaEstafa]).
 *
 * Se calcula en el teléfono con la libreta local; el servidor no se entera
 * de que hubo aviso ni de qué decidiste.
 */
object AvisoPantalla {

    /**
     * Quiénes de la llamada no están en tus contactos, sin repetir y en
     * orden. En una directa es el otro; en una de grupo, quien está dentro o
     * sonando: lo que compartas lo ve todo el que entre.
     */
    fun desconocidos(
        conQuien: String,
        esGrupo: Boolean,
        participantes: Collection<String>,
        estadoDe: Map<String, String>,
        yo: String,
        esContacto: (String) -> Boolean,
    ): List<String> {
        val personas = buildList {
            if (!esGrupo) add(conQuien)
            addAll(participantes)
            addAll(estadoDe.filterValues { it == ESTADO_DENTRO || it == ESTADO_SONANDO }.keys)
        }
        val mio = yo.trim().lowercase()
        return personas
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && it != mio }
            .distinct()
            .filterNot(esContacto)
            .sorted()
    }

    /** "@ana no está en tus contactos." / "@ana y @beto no están…" / "@a, @b y @c no están…" */
    fun quienes(desconocidos: List<String>): String {
        val us = desconocidos.map { "@$it" }
        return when (us.size) {
            0 -> ""
            1 -> "${us[0]} no está en tus contactos."
            else -> "${us.dropLast(1).joinToString(", ")} y ${us.last()} no están en tus contactos."
        }
    }

    const val EXPLICACION =
        "Quien te pide compartir la pantalla para «ayudarte» suele querer ver lo que llega a tu " +
            "teléfono: códigos de verificación, claves o tu banco. Mientras compartes, también se " +
            "ven tus notificaciones."
}
