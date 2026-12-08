package com.wtfuck.app

import com.wtfuck.app.datos.EnEstados
import com.wtfuck.app.datos.jsonApp
import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.ClaseHistoria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reacciones y menciones en los estados. Las reacciones se reconstruyen de
 * los mensajes del chat y las menciones las escribe otra persona: lo que se
 * prueba es que se lean bien y que lo ajeno no pase sin limpiar.
 */
class EnEstadosTest {

    // ------------------------------------------------------------------
    //  Reacciones
    // ------------------------------------------------------------------

    @Test
    fun `solo cuentan los emojis de la fila, no las respuestas escritas`() {
        val r = EnEstados.reacciones(
            listOf("ana" to "❤️", "luis" to "jaja buenísimo", "eva" to " 🔥 ", "max" to "❤️❤️"),
        )
        assertEquals(mapOf("ana" to "❤️", "eva" to "🔥"), r)
    }

    @Test
    fun `cambiar de emoji reemplaza, no suma`() {
        val r = EnEstados.reacciones(listOf("ana" to "❤️", "ana" to "😂"))
        assertEquals(mapOf("ana" to "😂"), r)
    }

    @Test
    fun `una respuesta escrita despues no borra la reaccion`() {
        val r = EnEstados.reacciones(listOf("ana" to "❤️", "ana" to "qué lindo"))
        assertEquals(mapOf("ana" to "❤️"), r)
    }

    @Test
    fun `el resumen ordena por cantidad y desempata por la fila`() {
        val r = mapOf("a" to "😂", "b" to "❤️", "c" to "😂", "d" to "🔥", "e" to "❤️")
        assertEquals(listOf("❤️" to 2, "😂" to 2, "🔥" to 1), EnEstados.resumen(r))
    }

    @Test
    fun `sin reacciones el resumen esta vacio`() {
        assertTrue(EnEstados.resumen(emptyMap()).isEmpty())
    }

    // ------------------------------------------------------------------
    //  Menciones
    // ------------------------------------------------------------------

    @Test
    fun `las menciones se limpian como contenido ajeno`() {
        val m = EnEstados.limpiarMenciones(
            listOf("@Ana", "ana", "luis", "x", "con espacio", "<script>", "autor", "eva_2"),
            autor = "AUTOR",
        )
        assertEquals(listOf("ana", "luis", "eva_2"), m)
    }

    @Test
    fun `no pasan de diez`() {
        val m = EnEstados.limpiarMenciones((1..30).map { "user$it" }, autor = "yo")
        assertEquals(EnEstados.MAX_MENCIONES, m.size)
    }

    @Test
    fun `null es ninguna`() {
        assertTrue(EnEstados.limpiarMenciones(null, "yo").isEmpty())
    }

    @Test
    fun `se guardan y se leen igual, y me encuentran sin importar mayusculas`() {
        val g = EnEstados.codificar(listOf("ana", "luis"))
        assertEquals(listOf("ana", "luis"), EnEstados.leer(g))
        assertTrue(EnEstados.meMenciona(g, "Luis"))
        assertFalse(EnEstados.meMenciona(g, "eva"))
        assertFalse(EnEstados.meMenciona("", "ana"))
        assertTrue(EnEstados.leer("").isEmpty())
    }

    // ------------------------------------------------------------------
    //  Lo que viaja
    // ------------------------------------------------------------------

    @Test
    fun `un estado sin menciones sale igual que antes`() {
        val j = jsonApp.encodeToString(Carga.serializer(), Carga.Historia("h1", ClaseHistoria.TEXTO, "hola"))
        assertFalse(j, j.contains("menciones"))
    }

    @Test
    fun `las menciones viajan y vuelven`() {
        val c = Carga.Historia("h1", ClaseHistoria.TEXTO, "hola", menciones = listOf("ana", "luis"))
        val j = jsonApp.encodeToString(Carga.serializer(), c)
        assertTrue(j, j.contains("\"menciones\":[\"ana\",\"luis\"]"))
        assertEquals(c, jsonApp.decodeFromString(Carga.serializer(), j))
    }

    @Test
    fun `un cliente que no las conoce lee el estado`() {
        val j = jsonApp.encodeToString(
            Carga.serializer(),
            Carga.Historia("h1", ClaseHistoria.TEXTO, "hola", menciones = listOf("ana")),
        ).replace("\"menciones\"", "\"campoDelFuturo\"")
        val h = jsonApp.decodeFromString(Carga.serializer(), j) as Carga.Historia
        assertNull(h.menciones)
        assertEquals("hola", h.texto)
    }
}
