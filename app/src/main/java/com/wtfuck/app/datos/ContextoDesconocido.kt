package com.wtfuck.app.datos

import java.text.Normalizer

/**
 * La tarjeta de contexto: lo que conviene saber de alguien que te escribe y no
 * conoces, ANTES de contestarle.
 *
 * ## Cuando aparece
 *
 * En un chat directo con un desconocido, con la misma definicion que
 * [LlamadasDesconocidas]: no esta en tus contactos **y** nunca le escribiste.
 * En cuanto le contestas o lo agendas deja de ser un desconocido y la tarjeta
 * se va sola. No hace falta un boton de "ya la vi".
 *
 * ## Que dice
 *
 * - **Grupos en comun.** Un desconocido con quien compartes el grupo del
 *   trabajo es casi siempre alguien real; uno sin nada en comun que te escribe
 *   de la nada es el caso tipico de estafa.
 * - **A quien se parece.** El engaño mas comun no es un extraño: es alguien que
 *   se hace pasar por un contacto tuyo con un nombre casi igual ("j0aquin",
 *   "Joaquín Centurion." o tu jefe con otro usuario). Si el nombre o el usuario
 *   se parecen a los de un contacto y NO es ese contacto, se dice.
 *
 * ## Por que casi todo se calcula en el telefono
 *
 * Los grupos en los que estas y tu libreta ya estan aqui. Preguntarle al
 * servidor "que grupos tengo en comun con X" le contaria a quien te escribe
 * alguien nuevo; calcularlo aqui no le cuenta nada a nadie. Y no se lee ni un
 * mensaje: la tarjeta sale igual diga lo que diga el chat.
 *
 * Lo unico que viene del servidor es [ContextoDesconocido.antiguedad], porque
 * la fecha de alta solo la tiene el. Ver `ContextoDirectas` en el servidor.
 */
data class ContextoDesconocido(
    val username: String,
    /** Nombres de los grupos que compartimos, ya ordenados. */
    val gruposEnComun: List<String>,
    /** El contacto al que se parece, si se parece a alguno. */
    val pareceA: ContactoParecido?,
    /**
     * Tramo de antiguedad de su cuenta (`Antiguedad` del protocolo), o null
     * si el servidor no lo dio: sin red, o porque esa persona todavia no
     * escribio nada en el chat. Es lo unico de la tarjeta que viene de afuera,
     * y llega despues: la tarjeta sale primero con lo local.
     */
    val antiguedad: String? = null,
    /**
     * Como llego a ti (`OrigenDirecta` del protocolo), comprobado por el
     * servidor al abrir el chat. Null si el chat es anterior a V64 o sin red.
     */
    val origen: String? = null,
)

/** Un contacto tuyo con nombre o usuario parecido al de quien te escribe. */
data class ContactoParecido(
    val username: String,
    /** Como lo tienes agendado; vacio si no le pusiste nombre. */
    val alias: String,
)

/** Un grupo, reducido a lo que la tarjeta necesita. */
data class GrupoLocal(
    val nombre: String,
    val participantes: List<String>,
    val soyMiembro: Boolean,
)

object TarjetaContexto {

    /** Que tanto llama la atencion una linea de la tarjeta. */
    enum class Nivel { NORMAL, CUIDADO, ALERTA }

    /**
     * La linea de antiguedad, o null si no hay dato. Una cuenta de esta semana
     * es la señal fuerte: las cuentas de estafa se abren y se tiran. Menos de
     * un mes pide algo de cuidado; mas que eso no dice mucho y se cuenta sin
     * color.
     */
    fun textoAntiguedad(tramo: String?): Pair<String, Nivel>? = when (tramo) {
        com.wtfuck.protocol.Antiguedad.DIAS -> "Su cuenta se creó esta semana." to Nivel.ALERTA
        com.wtfuck.protocol.Antiguedad.SEMANAS -> "Su cuenta tiene menos de un mes." to Nivel.CUIDADO
        com.wtfuck.protocol.Antiguedad.MESES -> "Su cuenta tiene menos de un año." to Nivel.NORMAL
        com.wtfuck.protocol.Antiguedad.ANIOS -> "Su cuenta tiene más de un año." to Nivel.NORMAL
        else -> null
    }

    /**
     * La linea de como llego a ti, o null. Ninguno es en si una alarma: el
     * dato sirve para contrastar con lo que dice. "Soy tu compañero del
     * grupo" y el origen dice que no comparten ninguno, por ejemplo.
     */
    fun textoOrigen(origen: String?): String? = when (origen) {
        com.wtfuck.protocol.OrigenDirecta.ENLACE -> "Te escribió con tu enlace o tu QR de contacto."
        com.wtfuck.protocol.OrigenDirecta.CLAVE -> "Conocía tu clave de usuario."
        com.wtfuck.protocol.OrigenDirecta.GRUPO -> "Te encontró por un grupo que comparten."
        com.wtfuck.protocol.OrigenDirecta.USUARIO -> "Llegó con tu @usuario: lo buscó o alguien se lo pasó."
        else -> null
    }

    /** Si mostrar la tarjeta. Ver la doc de [ContextoDesconocido]. */
    fun mostrar(esDirecta: Boolean, esContacto: Boolean, leEscribiAlgunaVez: Boolean): Boolean =
        esDirecta && !esContacto && !leEscribiAlgunaVez

    fun calcular(
        username: String,
        nombreMostrado: String,
        contactos: List<ContactoEnt>,
        grupos: List<GrupoLocal>,
    ): ContextoDesconocido {
        val u = username.lowercase()
        val comunes = grupos
            // Un grupo del que ya me fui no es algo "en comun": puede que ni
            // recuerde quien estaba.
            .filter { it.soyMiembro && it.participantes.any { p -> p.trim().lowercase() == u } }
            .map { it.nombre }
            .sortedBy { it.lowercase() }
        return ContextoDesconocido(
            username = u,
            gruposEnComun = comunes,
            pareceA = contactoParecido(u, nombreMostrado, contactos),
        )
    }

    /**
     * El primer contacto cuyo nombre o usuario se confunde con los de esta
     * persona, sin ser ella.
     *
     * Se compara todo contra todo: su usuario y su nombre contra el usuario y
     * el alias de cada contacto. Un estafador copia lo que tu ves, y lo que
     * ves de un contacto es el alias que TU le pusiste, pero tambien su
     * usuario si nunca le pusiste nombre.
     */
    fun contactoParecido(
        username: String,
        nombreMostrado: String,
        contactos: List<ContactoEnt>,
    ): ContactoParecido? {
        val u = username.lowercase()
        val suyos = listOf(username, nombreMostrado).map(::normalizar).filter { it.length >= 3 }.distinct()
        if (suyos.isEmpty()) return null
        for (c in contactos) {
            if (c.username.lowercase() == u) continue
            val deContacto = listOf(c.username, c.alias).map(::normalizar).filter { it.length >= 3 }
            if (suyos.any { s -> deContacto.any { k -> seConfunden(s, k) } }) {
                return ContactoParecido(c.username, c.alias)
            }
        }
        return null
    }

    /**
     * Iguales tras normalizar, o a un solo cambio de distancia cuando el nombre
     * es lo bastante largo para que un cambio no sea otra persona. "ana" y
     * "ama" son dos personas; "joaquin" y "joaquim" casi seguro no.
     */
    internal fun seConfunden(a: String, b: String): Boolean {
        if (a == b) return true
        if (minOf(a.length, b.length) < 5) return false
        return distanciaHastaUno(a, b)
    }

    /**
     * Lleva un nombre a la forma en que lo lee una persona con prisa: sin
     * mayusculas, sin tildes, sin espacios ni signos, y con los numeros que
     * imitan letras ("j0aqu1n") cambiados por esas letras. "rn" se lee "m".
     */
    internal fun normalizar(s: String): String {
        val sinTildes = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        val letras = buildString {
            for (ch in sinTildes) {
                append(
                    when (ch) {
                        '0' -> 'o'
                        '1', '!', '|' -> 'l'
                        '3' -> 'e'
                        '4', '@' -> 'a'
                        '5', '$' -> 's'
                        '7' -> 't'
                        'i' -> 'l' // "i" y "l" se confunden igual que "1"
                        else -> ch
                    }
                )
            }
        }
        return letras.replace("rn", "m").filter { it.isLetterOrDigit() }
    }

    /** Si dos textos estan a lo sumo a un cambio (poner, quitar o cambiar). */
    private fun distanciaHastaUno(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var cambios = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++; continue }
            if (++cambios > 1) return false
            when {
                a.length > b.length -> i++
                a.length < b.length -> j++
                else -> { i++; j++ }
            }
        }
        cambios += (a.length - i) + (b.length - j)
        return cambios <= 1
    }
}
