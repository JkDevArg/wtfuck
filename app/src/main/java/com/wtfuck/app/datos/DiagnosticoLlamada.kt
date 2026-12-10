package com.wtfuck.app.datos

/**
 * Una linea de logcat con lo que hace falta para entender un video congelado.
 *
 * ## Por que existe
 *
 * Un video que se congela entre dos aparatos concretos —un telefono y una
 * tablet— casi nunca se reproduce en emuladores: depende de que codec se
 * negocio, de que codificador y decodificador por hardware eligio cada
 * aparato, y de si se pierden paquetes. Nada de eso se veia: la llamada no
 * registraba ni una estadistica. Con esta linea cada cinco segundos, una
 * captura de `adb logcat -s DiagLlamada` dice cual de las tres es.
 *
 * ## Lo que NO lleva
 *
 * Ni contenido ni direcciones: no hay IPs, candidatos ni nombres. Solo
 * contadores y el nombre del codec, que no dicen nada de quien llama ni de
 * que se habla.
 *
 * Funcion pura sobre mapas para poder probarla sin WebRTC: el motor le pasa
 * `RTCStats.type` y `RTCStats.members` tal cual.
 */
object DiagnosticoLlamada {

    const val TAG = "DiagLlamada"

    /** Cada cuanto se escribe la linea. */
    const val CADA_MS = 5_000L

    /**
     * @param stats pares (tipo, miembros) de un `RTCStatsReport`.
     * @return la linea, o `null` si todavia no hay video en ningun sentido.
     */
    fun resumir(stats: Collection<Pair<String, Map<String, Any?>>>): String? {
        val codecs = stats.filter { it.first == "codec" }
        fun codec(m: Map<String, Any?>): String {
            val id = m["codecId"] ?: return "?"
            val c = codecs.firstOrNull { it.second["id"] == id }?.second
            return (c?.get("mimeType") as? String)?.substringAfter('/') ?: "?"
        }

        val entra = stats.firstOrNull { it.first == "inbound-rtp" && it.second["kind"] == "video" }?.second
        val sale = stats.firstOrNull { it.first == "outbound-rtp" && it.second["kind"] == "video" }?.second
        if (entra == null && sale == null) return null

        val partes = mutableListOf<String>()
        entra?.let { m ->
            partes += "recibe " + codec(m) +
                " dec=" + (m["decoderImplementation"] ?: "?") +
                " " + tam(m) +
                " fps=" + num(m["framesPerSecond"]) +
                " decod=" + num(m["framesDecoded"]) +
                " descart=" + num(m["framesDropped"]) +
                " congel=" + num(m["freezeCount"]) +
                "/" + num(m["totalFreezesDuration"]) + "s" +
                " perd=" + num(m["packetsLost"]) +
                " nack=" + num(m["nackCount"]) +
                " pli=" + num(m["pliCount"])
        }
        sale?.let { m ->
            partes += "envia " + codec(m) +
                " cod=" + (m["encoderImplementation"] ?: "?") +
                " " + tam(m) +
                " fps=" + num(m["framesPerSecond"]) +
                " cod=" + num(m["framesEncoded"]) +
                " limite=" + (m["qualityLimitationReason"] ?: "?") +
                " pliRecib=" + num(m["pliCount"])
        }
        stats.firstOrNull {
            it.first == "candidate-pair" && it.second["nominated"] == true && it.second["state"] == "succeeded"
        }?.second?.let { m ->
            partes += "rtt=" + num(m["currentRoundTripTime"]) +
                "s bajada=" + num(m["availableIncomingBitrate"]) +
                " subida=" + num(m["availableOutgoingBitrate"])
        }
        return partes.joinToString(" | ")
    }

    private fun tam(m: Map<String, Any?>): String =
        "${num(m["frameWidth"])}x${num(m["frameHeight"])}"

    /** Enteros sin decimales y el resto con dos, para que la linea se lea. */
    private fun num(v: Any?): String = when (v) {
        null -> "-"
        is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else "%.2f".format(java.util.Locale.ROOT, v)
        is Float -> num(v.toDouble())
        is Number -> v.toString()
        else -> v.toString()
    }
}
