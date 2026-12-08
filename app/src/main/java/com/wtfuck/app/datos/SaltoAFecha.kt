package com.wtfuck.app.datos

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Buscar por fecha": a que mensaje lleva elegir un dia en el calendario.
 *
 * Es local por la misma razon que el buscador de texto: el historial solo
 * existe en este telefono. El servidor no sabe ni cuando se hablo.
 *
 * ## Si ese dia no hubo mensajes
 *
 * Se lleva al **siguiente** dia que si tiene, y se dice. Quedarse quieto
 * pareceria que el calendario no hizo nada; saltar al anterior llevaria a
 * algo que ya paso antes de la fecha que se pidio, que es justo lo que no se
 * busca. Si despues de esa fecha no hay nada, no se mueve y se dice.
 *
 * El dia se corta con la zona del telefono: "el 3 de mayo" es el 3 de mayo
 * de quien lo pregunta, no el de UTC.
 */
object SaltoAFecha {

    sealed interface Resultado {
        /** Hay mensajes ese dia; [indice] es el primero. */
        data class EseDia(val indice: Int) : Resultado

        /** Ese dia no hubo; [indice] es el primero del dia [dia], el siguiente con mensajes. */
        data class Siguiente(val indice: Int, val dia: LocalDate) : Resultado

        /** No hay nada desde esa fecha. */
        data object Ninguno : Resultado
    }

    /**
     * @param creados el `creadoEn` de cada mensaje, en el orden de la lista.
     *   `null` para lo que no es un destino valido (las lineas de sistema).
     *   No se asume que vengan ordenados: un mensaje con la hora del servidor
     *   corregida puede quedar fuera de su sitio un momento.
     */
    fun buscar(creados: List<Long?>, dia: LocalDate, zona: ZoneId): Resultado {
        val desde = dia.atStartOfDay(zona).toInstant().toEpochMilli()
        var mejor = -1
        creados.forEachIndexed { i, t ->
            if (t != null && t >= desde && (mejor < 0 || t < creados[mejor]!!)) mejor = i
        }
        if (mejor < 0) return Resultado.Ninguno
        val diaDelMensaje = Instant.ofEpochMilli(creados[mejor]!!).atZone(zona).toLocalDate()
        return if (diaDelMensaje == dia) Resultado.EseDia(mejor) else Resultado.Siguiente(mejor, diaDelMensaje)
    }
}
