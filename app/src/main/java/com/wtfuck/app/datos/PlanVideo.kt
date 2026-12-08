package com.wtfuck.app.datos

/**
 * Que hacer con un video antes de mandarlo: tal cual, comprimido o nada.
 *
 * Como en WhatsApp, un video sale en calidad estandar salvo que quien lo
 * manda toque HD. Estandar es 720p y HD 1080p, medidos por el lado CORTO: un
 * video vertical de 1080x1920 ya es "1080p" y no se le toca la resolucion.
 *
 * ## Por que el bitrate se ajusta a la duracion
 *
 * El limite de un video es de bytes, no de minutos. Con un bitrate fijo, un
 * video de cinco minutos simplemente "no cabe"; bajando el bitrate lo justo
 * cabe y se ve peor, que es casi siempre lo que quiere quien lo manda. El
 * piso existe porque por debajo de [MINIMO_BPS] el video se vuelve una sopa
 * de bloques y es mas honesto decir que no cabe.
 *
 * Todo aqui es aritmetica pura: los numeros salen de `MediaMetadataRetriever`
 * y la compresion la hace `CompresorVideo`.
 */
object PlanVideo {

    const val LADO_SD = 720
    const val LADO_HD = 1080
    const val VIDEO_SD_BPS = 2_000_000
    const val VIDEO_HD_BPS = 5_000_000
    const val AUDIO_BPS = 128_000
    const val MINIMO_BPS = 500_000

    /** Holgura para el contenedor y para que el codificador se pase un poco. */
    private const val HOLGURA = 0.92

    /**
     * Un video "ya chico" puede venir algo por encima del objetivo sin que
     * valga la pena recomprimirlo: perderia calidad para ahorrar casi nada.
     */
    private const val TOLERANCIA = 1.25

    sealed interface Plan {
        /** Mandarlo como esta. */
        data object TalCual : Plan

        /** Recomprimirlo. `ladoCorto` es el objetivo, ya acotado al original. */
        data class Comprimir(val ladoCorto: Int, val videoBps: Int, val bytesEstimados: Long) : Plan

        /** Ni comprimido entra. `minutosQueCaben` es para el aviso. */
        data class NoCabe(val minutosQueCaben: Int) : Plan
    }

    /**
     * @param ancho y [alto] los del video, en cualquier orientacion; 0 si no se supo.
     * @param bitrateBps el total declarado por el archivo, o null si no lo trae.
     * @param bytesUtiles el limite de la clase MENOS el sobrecosto del cifrado.
     */
    fun decidir(
        ancho: Int,
        alto: Int,
        bitrateBps: Long?,
        duracionMs: Long,
        bytes: Long,
        hd: Boolean,
        bytesUtiles: Long,
    ): Plan {
        val lado = if (hd) LADO_HD else LADO_SD
        val objetivoBps = if (hd) VIDEO_HD_BPS else VIDEO_SD_BPS
        val cabeTalCual = bytes <= bytesUtiles

        // Sin duracion no hay plan posible: o va como esta o no va.
        if (duracionMs <= 0) return if (cabeTalCual) Plan.TalCual else Plan.NoCabe(0)

        val ladoCorto = minOf(ancho, alto).takeIf { it > 0 }
        val bps = bitrateBps?.takeIf { it > 0 } ?: (bytes * 8_000 / duracionMs)
        val yaChico = ladoCorto != null && ladoCorto <= lado &&
            bps <= (objetivoBps + AUDIO_BPS) * TOLERANCIA
        if (yaChico && cabeTalCual) return Plan.TalCual

        val presupuesto = (bytesUtiles * HOLGURA * 8_000 / duracionMs).toLong() - AUDIO_BPS
        val videoBps = minOf(objetivoBps.toLong(), presupuesto).toInt()
        if (videoBps < MINIMO_BPS) {
            val msQueCaben = bytesUtiles * HOLGURA * 8_000 / (MINIMO_BPS + AUDIO_BPS)
            return Plan.NoCabe((msQueCaben / 60_000).toInt())
        }
        val destino = ladoCorto?.let { minOf(it, lado) } ?: lado
        val estimado = (videoBps.toLong() + AUDIO_BPS) * duracionMs / 8_000
        return Plan.Comprimir(ladoCorto = destino, videoBps = videoBps, bytesEstimados = estimado)
    }

    /** El aviso para un [Plan.NoCabe]. */
    fun aviso(p: Plan.NoCabe): String =
        if (p.minutosQueCaben <= 0) "Ese video no cabe ni comprimido. Recórtalo antes de enviarlo."
        else "Ese video es demasiado largo: caben unos ${p.minutosQueCaben} min. Recórtalo antes de enviarlo."
}
