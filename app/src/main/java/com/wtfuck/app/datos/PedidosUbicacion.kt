package com.wtfuck.app.datos

import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.PedidoUbicacion

/**
 * Pedir la ubicacion: un mensaje de texto con `Carga.Texto.pedidoUbicacion`.
 *
 * ## Por que un texto
 *
 * Como las llamadas programadas (ver [LlamadasProgramadas]): la web y las
 * versiones viejas leen [TEXTO] y entienden el pedido; la app nueva dibuja una
 * tarjeta con el boton de compartir. El servidor ve un texto mas.
 *
 * ## Solo en chats directos
 *
 * Pedirle la ubicacion a un grupo entero es pedirsela a gente que quizas ni
 * conoces, y contestar en un grupo se la muestra a todos. Si alguien quiere
 * saber donde esta el grupo, lo pregunta con palabras.
 */
object PedidosUbicacion {

    /** Lo que ven la web y las versiones que no saben dibujar la tarjeta. */
    const val TEXTO = "📍 ¿Me compartes tu ubicación?"

    /** Si en este chat se ofrece pedir. */
    fun sePuedePedir(tipoChat: String?, soyMiembro: Boolean): Boolean =
        soyMiembro && tipoChat == "directa"

    /** El pedido de una fila guardada (ver `MensajeEnt.especialJson`), o `null`. */
    fun deFila(especial: String, especialJson: String): PedidoUbicacion? {
        if (especial.isNotBlank() || especialJson.isEmpty()) return null
        val carga = runCatching { jsonApp.decodeFromString(Carga.serializer(), especialJson) }.getOrNull()
        return (carga as? Carga.Texto)?.pedidoUbicacion
    }

    /**
     * La carga tal como se guarda al RECIBIRLA: con `contestadoEn` en 0.
     * Si viniera con algo, quien pide estaria marcando el pedido como
     * contestado en el telefono del otro.
     */
    fun paraGuardar(carga: Carga.Texto): Carga.Texto =
        carga.copy(pedidoUbicacion = carga.pedidoUbicacion?.copy(contestadoEn = 0L))

    /** La misma carga, marcada como contestada a esta hora. `null` si no es un pedido. */
    fun contestado(carga: Carga.Texto, ahora: Long): Carga.Texto? =
        carga.pedidoUbicacion?.let { carga.copy(pedidoUbicacion = it.copy(contestadoEn = ahora)) }
}
