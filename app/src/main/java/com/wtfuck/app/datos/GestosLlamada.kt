package com.wtfuck.app.datos

/**
 * Reacciones, mano levantada y camara apagada dentro de una llamada.
 *
 * ## Por donde viajan, y por que no por el buzon
 *
 * Por un canal de datos WebRTC dentro de cada conexion de la malla, no en un
 * sobre. Tres razones:
 *  - **Lo que ya esta cifrado.** El canal va por el mismo DTLS que el audio,
 *    con las huellas que se autenticaron en la señalizacion cifrada. El
 *    servidor no lo ve pasar: ni siquiera sabe que alguien reacciono.
 *  - **Las versiones viejas.** Un tipo de `Carga` nuevo no lo sabe leer una app
 *    vieja, y un sobre que no se puede leer no se acusa: se le queda trabado
 *    en el buzon. Un canal que la otra punta no abrio, en cambio, simplemente
 *    no entrega nada.
 *  - **El tiempo.** Una reaccion que llega dos segundos tarde ya no reacciona a
 *    nada. Directo entre telefonos llega en lo que tarda el audio.
 *
 * ## Lo que llega lo escribio otro
 *
 * Por eso [leer] solo acepta lo que esta app sabe dibujar: los emojis de
 * [REACCIONES], la mano y la camara. Un texto cualquiera no entra, y [Ritmo] evita que
 * alguien llene la pantalla de los demas.
 */
object GestosLlamada {

    /** Las que se ofrecen. Cerradas: ver arriba. */
    val REACCIONES = listOf("👍", "❤️", "😂", "😮", "👏", "🎉")

    /**
     * El canal, el mismo en las dos puntas. Negociado de antemano (no se
     * anuncia por SDP) para que no haga falta renegociar, que esta app no sabe.
     */
    const val ETIQUETA_CANAL = "wtfuck-gestos"
    const val ID_CANAL = 7

    /** Un tope por si acaso: lo que mandamos mide menos de 20 bytes. */
    private const val MAX_BYTES = 64

    sealed interface Gesto {
        data class Reaccion(val emoji: String) : Gesto
        data class Mano(val arriba: Boolean) : Gesto

        /**
         * Si la camara de quien lo manda esta encendida.
         *
         * Hace falta decirlo porque apagar la camara NO corta la pista: la
         * deja sin imagenes, y del otro lado eso se ve como un video negro
         * sin explicacion. Avisado, el otro lado pone la foto. Es estado,
         * como la mano: se reenvia a quien conecta despues.
         *
         * Una app que no lo manda —una vieja, o la web— queda como antes:
         * se dibuja su video, negro si lo apago.
         */
        data class Camara(val encendida: Boolean) : Gesto
    }

    fun codificar(g: Gesto): String = when (g) {
        is Gesto.Reaccion -> "r:${g.emoji}"
        is Gesto.Mano -> if (g.arriba) "m:1" else "m:0"
        is Gesto.Camara -> if (g.encendida) "v:1" else "v:0"
    }

    /** `null` si no es algo que sepamos dibujar. */
    fun leer(s: String): Gesto? {
        if (s.toByteArray().size > MAX_BYTES) return null
        return when {
            s == "m:1" -> Gesto.Mano(true)
            s == "m:0" -> Gesto.Mano(false)
            s == "v:1" -> Gesto.Camara(true)
            s == "v:0" -> Gesto.Camara(false)
            s.startsWith("r:") -> s.substring(2).takeIf { it in REACCIONES }?.let { Gesto.Reaccion(it) }
            else -> null
        }
    }

    /**
     * Quienes tienen la mano levantada, en el orden en que la levantaron: el
     * primero que la levanto es el primero al que le toca.
     */
    fun enOrden(manos: Map<String, Long>): List<String> =
        manos.entries.sortedWith(compareBy({ it.value }, { it.key })).map { it.key }

    /** Lo que dice la pantalla sobre las manos levantadas, o vacio. */
    fun linea(manos: Map<String, Long>, miMano: Boolean): String {
        val otros = enOrden(manos)
        val partes = buildList {
            if (miMano) add("tú")
            otros.forEach { add("@$it") }
        }
        return when {
            partes.isEmpty() -> ""
            partes.size == 1 && miMano -> "Levantaste la mano"
            partes.size == 1 -> "${partes[0]} levantó la mano"
            else -> "Mano levantada: " + partes.joinToString(", ")
        }
    }

    /**
     * Cuantas reacciones se aceptan de cada persona: una cada [intervaloMs].
     * Las de mas se descartan en silencio. La mano no pasa por aqui: es un
     * estado, y descartar un "la bajé" la dejaria arriba para siempre.
     */
    class Ritmo(private val intervaloMs: Long = 250) {
        private val ultima = HashMap<String, Long>()

        @Synchronized
        fun deja(quien: String, ahora: Long): Boolean {
            val antes = ultima[quien]
            if (antes != null && ahora - antes < intervaloMs) return false
            ultima[quien] = ahora
            return true
        }
    }
}
