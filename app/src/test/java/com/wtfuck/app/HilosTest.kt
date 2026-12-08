package com.wtfuck.app

import com.wtfuck.app.datos.Hilos
import com.wtfuck.app.datos.MensajeEnt
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Hilos de respuestas: que cuenta como respuesta y que no.
 *
 * El caso que mas importa es el ultimo: un cliente modificado puede mandar
 * respuestas en circulo, y un recorrido ingenuo congela el chat al abrirlo.
 */
class HilosTest {

    private fun m(
        id: String,
        t: Long,
        respondeA: String? = null,
        sistema: Boolean = false,
        retirado: Boolean = false,
    ) = MensajeEnt(
        id = id, conversacionId = "c", autor = "ana", esMio = false, texto = id,
        creadoEn = t, estado = "ENTREGADO", esSistema = sistema,
        respondeA = respondeA, retirado = retirado,
    )

    @Test
    fun `sin respuestas no hay hilo`() {
        val h = Hilos.de(listOf(m("a", 1), m("b", 2)))
        assertEquals(0, h.cuantas("a"))
        assertEquals(emptyList<MensajeEnt>(), h.de("a"))
    }

    @Test
    fun `cuenta las respuestas a respuestas, en orden cronologico`() {
        val h = Hilos.de(
            listOf(
                m("raiz", 1),
                m("r2", 5, respondeA = "raiz"),
                m("r1", 3, respondeA = "raiz"),
                m("r1a", 4, respondeA = "r1"),
                m("otro", 6),
            ),
        )
        assertEquals(3, h.cuantas("raiz"))
        assertEquals(listOf("r1", "r1a", "r2"), h.de("raiz").map { it.id })
        // Una respuesta con respuestas tiene su propio hilo, mas chico.
        assertEquals(listOf("r1a"), h.de("r1").map { it.id })
    }

    @Test
    fun `no cuentan los retirados ni los de sistema`() {
        val h = Hilos.de(
            listOf(
                m("raiz", 1),
                m("ok", 2, respondeA = "raiz"),
                m("borrado", 3, respondeA = "raiz", retirado = true),
                m("sis", 4, respondeA = "raiz", sistema = true),
            ),
        )
        assertEquals(listOf("ok"), h.de("raiz").map { it.id })
    }

    @Test
    fun `respuestas en circulo no cuelgan y no se repiten`() {
        val h = Hilos.de(
            listOf(
                m("a", 1, respondeA = "b"),
                m("b", 2, respondeA = "a"),
                m("yo", 3, respondeA = "yo"),
            ),
        )
        // El recorrido para al volver a un mensaje ya visto: el hilo de `a` es
        // `b`, y la respuesta de `b` a `a` no lo agranda.
        assertEquals(listOf("b"), h.de("a").map { it.id })
        assertEquals(1, h.cuantas("a"))
        assertEquals(listOf("a"), h.de("b").map { it.id })
        // Un mensaje que se responde a si mismo no es su propia respuesta.
        assertEquals(0, h.cuantas("yo"))
    }
}
