package com.wtfuck.protocol

import kotlinx.serialization.Serializable

/**
 * Opiniones: el buzon de sugerencias de la app.
 *
 * ## La excepcion, declarada
 *
 * Una opinion **no va cifrada de extremo a extremo** y no puede ir: su
 * destinatario es el equipo que mantiene la app, que la lee desde la consola.
 * Es la tercera ruta que recibe texto en claro, despues de las publicaciones
 * de canal publico y de la evidencia de una denuncia, y vale la misma regla
 * que con la denuncia: **la persona tiene que saberlo antes de enviar**. Por
 * eso las dos pantallas (app y web) lo dicen arriba del formulario, y no en
 * letra chica.
 *
 * Va atada al usuario que la envia: es lo que permite contestarle ("Mis
 * opiniones") y lo que pone un cupo diario por persona. Si la cuenta se
 * elimina, sus opiniones se van con ella.
 */

const val RUTA_OPINIONES = "/v1/opiniones"

/** Que clase de opinion es. Lista cerrada: un campo libre no se puede filtrar. */
object TipoOpinion {
    const val SUGERENCIA = "sugerencia"
    const val ERROR = "error"
    const val OTRO = "otro"
    val TODOS = listOf(SUGERENCIA, ERROR, OTRO)
}

/**
 * En que quedo una opinion. Lo cambia el staff desde la consola y la persona
 * lo ve en "Mis opiniones": una sugerencia que desaparece en silencio es la
 * razon por la que nadie manda la segunda.
 */
object EstadoOpinion {
    const val NUEVA = "nueva"
    const val LEIDA = "leida"
    const val PLANIFICADA = "planificada"
    const val HECHA = "hecha"
    const val DESCARTADA = "descartada"
    val TODOS = listOf(NUEVA, LEIDA, PLANIFICADA, HECHA, DESCARTADA)
}

@Serializable
data class OpinionReq(
    val tipo: String,
    val texto: String,
    /** "android" o "web". Ayuda a reproducir un error; no identifica a nadie. */
    val plataforma: String = "",
    /** versionName de la app, o vacio en la web. */
    val version: String = "",
) {
    companion object {
        const val MIN_TEXTO = 10
        const val MAX_TEXTO = 2000
    }
}

/** Lo que la persona ve de una opinion suya. */
@Serializable
data class MiOpinion(
    val id: String,
    val tipo: String,
    val texto: String,
    val estado: String,
    /** Lo que contesto el equipo, si contesto. */
    val respuesta: String? = null,
    val creadoEn: Long,
    val actualizadoEn: Long? = null,
)

@Serializable
data class MisOpiniones(val opiniones: List<MiOpinion> = emptyList())

/** Una opinion tal como la ve el staff en la consola. */
@Serializable
data class OpinionPanel(
    val id: String,
    val autor: String,
    val tipo: String,
    val texto: String,
    val plataforma: String = "",
    val version: String = "",
    val estado: String,
    val respuesta: String? = null,
    val revisor: String? = null,
    val creadoEn: Long,
    val actualizadoEn: Long? = null,
)

@Serializable
data class OpinionesPanel(
    val opiniones: List<OpinionPanel> = emptyList(),
    /** Cuantas hay en estado "nueva", para el globo de la consola. */
    val nuevas: Int = 0,
)

@Serializable
data class RevisarOpinionReq(
    val estado: String,
    /** null = no tocar la respuesta; "" = borrarla. */
    val respuesta: String? = null,
) {
    companion object {
        const val MAX_RESPUESTA = 1000
    }
}
