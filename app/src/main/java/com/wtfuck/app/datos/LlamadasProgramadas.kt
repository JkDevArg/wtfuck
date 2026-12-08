package com.wtfuck.app.datos

import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.LlamadaProgramada
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Llamadas programadas: un mensaje de texto con `Carga.Texto.llamadaProgramada`.
 *
 * ## Por que un texto
 *
 * Se probo primero como `Carga.Evento` con una marca —traia fecha y "voy / no
 * voy" gratis— y no sirve: el servidor exige `evento.crear`, que el rol de una
 * directa no tiene. Programar una llamada entre dos personas es el caso mas
 * comun, asi que va como texto, que cualquiera puede mandar en cualquier chat.
 *
 * El cuerpo dice lo mismo en palabras ([textoPlano]): la web y las versiones
 * viejas ven "Llamada programada: Revision · lun 9 dic, 17:00", que se
 * entiende, y la app nueva dibuja una tarjeta con el boton de llamar.
 *
 * ## Lo que NO es
 *
 * No es una sala que se abre sola a esa hora: el servidor no sabe que hay una
 * llamada programada, porque esta dentro de un sobre cifrado. A la hora,
 * alguien toca "Llamar" y les suena a los demas, como cualquier llamada.
 */
object LlamadasProgramadas {

    /** Desde cuanto antes se ofrece "Llamar". Llegar unos minutos antes es normal. */
    const val ANTES_MS = 10 * 60_000L

    /** Hasta cuanto despues. Pasado esto, ya fue. */
    const val DESPUES_MS = 2 * 60 * 60_000L

    /**
     * Cuanto antes apunta el aviso. Lo mismo que la ventana de la alarma
     * (`Programados.VENTANA_MS`): el sistema puede retrasarla hasta eso, asi
     * que apuntando 10 minutos antes llega siempre antes de que empiece.
     */
    const val AVISO_MS = Programados.VENTANA_MS

    const val MAX_TITULO = 80

    /** Hasta el año 2100: una fecha mas lejana es un sobre armado a mano. */
    private const val TOPE_FECHA_MS = 4_102_444_800_000L

    /**
     * La llamada de un mensaje, lista para dibujar, o `null`. Lo escribio otra
     * persona: el titulo se recorta y una fecha imposible no es una llamada.
     */
    fun segura(lp: LlamadaProgramada?): LlamadaProgramada? {
        if (lp == null || lp.cuandoMs !in 1..TOPE_FECHA_MS) return null
        // La misma limpieza que una etiqueta: una linea, sin control, sin
        // partir un emoji. Solo cambia el tope.
        val titulo = EtiquetasMiembro.limpiar(lp.titulo, MAX_TITULO).orEmpty().ifBlank { "Llamada" }
        return lp.copy(titulo = titulo)
    }

    /** La de una fila guardada (ver `MensajeEnt.especialJson`), o `null`. */
    fun deFila(especial: String, especialJson: String): LlamadaProgramada? {
        if (especial.isNotBlank() || especialJson.isEmpty()) return null
        val carga = runCatching { jsonApp.decodeFromString(Carga.serializer(), especialJson) }.getOrNull()
        return segura((carga as? Carga.Texto)?.llamadaProgramada)
    }

    /** Si ahora se ofrece llamar. */
    fun abierta(cuando: Long, ahora: Long): Boolean = ahora in (cuando - ANTES_MS)..(cuando + DESPUES_MS)

    /** Si ya paso del todo. */
    fun pasada(cuando: Long, ahora: Long): Boolean = ahora > cuando + DESPUES_MS

    /**
     * A que hora avisar. Cinco minutos antes, o enseguida si ya falta menos:
     * un aviso en el pasado no saldria nunca. `null` si ya no tiene sentido.
     */
    fun horaDeAviso(cuando: Long, ahora: Long): Long? = when {
        ahora >= cuando -> null
        cuando - AVISO_MS > ahora -> cuando - AVISO_MS
        else -> ahora + 30_000L
    }

    /** El rotulo de la tarjeta. */
    fun rotulo(conVideo: Boolean, pasada: Boolean): String {
        val que = if (conVideo) "Videollamada" else "Llamada"
        return if (pasada) "$que programada · pasó" else "$que programada"
    }

    private val FECHA = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.forLanguageTag("es-PE"))

    fun fecha(cuando: Long, zona: ZoneId = ZoneId.systemDefault()): String =
        FECHA.format(Instant.ofEpochMilli(cuando).atZone(zona))

    /** El cuerpo del mensaje: lo que ve quien no sabe dibujar la tarjeta. */
    fun textoPlano(lp: LlamadaProgramada, zona: ZoneId = ZoneId.systemDefault()): String =
        "📅 ${if (lp.conVideo) "Videollamada" else "Llamada"} programada: ${lp.titulo} · ${fecha(lp.cuandoMs, zona)}"
}
