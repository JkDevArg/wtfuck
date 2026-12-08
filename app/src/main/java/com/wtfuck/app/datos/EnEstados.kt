package com.wtfuck.app.datos

import com.wtfuck.protocol.FORMA_USERNAME

/**
 * Reacciones rápidas y menciones en los estados.
 *
 * ## Reacciones
 *
 * Una reacción **es** una respuesta cuyo texto es uno de [REACCIONES]: llega
 * por el chat directo citando el estado, como cualquier respuesta. Lo único
 * que se agrega es leerlas de vuelta: quien publicó las ve junto a quién vio
 * su estado, y quien reaccionó ve cuál eligió. No hay tabla ni ruta nueva;
 * se leen de los mensajes que citan el estado (`MensajeEnt.citaHistoriaId`).
 *
 * ## Menciones
 *
 * Viajan cifradas en `Carga.Historia.menciones`. Solo se puede mencionar a
 * quien está en la audiencia del estado: mencionar a alguien que no lo va a
 * recibir no le avisaría nada. Lo que llega lo escribió otra persona, así
 * que se limpia igual que cualquier contenido ajeno.
 */
object EnEstados {

    val REACCIONES = listOf("❤️", "😂", "😮", "😢", "👏", "🔥")

    /** Cuántas personas se pueden mencionar en un estado. */
    const val MAX_MENCIONES = 10

    /** Si una respuesta a un estado es una reacción rápida. */
    fun esReaccion(texto: String): Boolean = texto.trim() in REACCIONES

    /**
     * La reacción de cada persona, a partir de sus respuestas en orden de
     * llegada (`autor` y `texto`). Vale la ÚLTIMA: cambiar de emoji es
     * cambiar de reacción, no sumar otra. Las respuestas escritas no cuentan.
     */
    fun reacciones(respuestas: List<Pair<String, String>>): Map<String, String> {
        val r = LinkedHashMap<String, String>()
        for ((autor, texto) in respuestas) {
            val t = texto.trim()
            if (autor.isBlank() || t !in REACCIONES) continue
            r.remove(autor)
            r[autor] = t
        }
        return r
    }

    /** "❤️ 3 · 😂 1": cada emoji con cuántos, los más usados primero. */
    fun resumen(reacciones: Map<String, String>): List<Pair<String, Int>> =
        reacciones.values.groupingBy { it }.eachCount().toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { REACCIONES.indexOf(it.first) })

    /**
     * Las menciones, limpias: sin "@", en minúsculas, con forma de username,
     * sin repetir, sin el autor y no más de [MAX_MENCIONES]. `null` = ninguna.
     */
    fun limpiarMenciones(lista: List<String>?, autor: String): List<String> =
        lista.orEmpty().asSequence()
            .map { it.trim().removePrefix("@").lowercase() }
            .filter { FORMA_USERNAME.matches(it) && !it.equals(autor, ignoreCase = true) }
            .distinct()
            .take(MAX_MENCIONES)
            .toList()

    /** Como se guardan en `HistoriaEnt.menciones`. */
    fun codificar(menciones: List<String>): String = menciones.joinToString(",")

    fun leer(guardadas: String): List<String> = guardadas.split(',').filter { it.isNotBlank() }

    /** Si [yo] está entre las menciones guardadas. */
    fun meMenciona(guardadas: String, yo: String): Boolean =
        yo.isNotBlank() && leer(guardadas).any { it.equals(yo, ignoreCase = true) }
}
