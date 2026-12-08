package com.wtfuck.app

import com.wtfuck.app.datos.GestosLlamada
import com.wtfuck.app.datos.GestosLlamada.Gesto
import com.wtfuck.app.datos.LlamadasProgramadas
import com.wtfuck.app.datos.jsonApp
import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.LlamadaProgramada
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gestos dentro de una llamada (reacciones y mano) y llamadas programadas.
 * Lo que llega por el canal o en el evento lo escribio otra persona.
 */
class LlamadasExtrasTest {

    // ------------------------------------------------------------------
    //  Gestos
    // ------------------------------------------------------------------

    @Test
    fun `cada gesto va y vuelve igual`() {
        val todos = GestosLlamada.REACCIONES.map { Gesto.Reaccion(it) } +
            Gesto.Mano(true) + Gesto.Mano(false) + Gesto.Camara(true) + Gesto.Camara(false)
        for (g in todos) assertEquals(g, GestosLlamada.leer(GestosLlamada.codificar(g)))
    }

    @Test
    fun `solo entran los emojis que ofrecemos`() {
        assertNull(GestosLlamada.leer("r:hola"))
        assertNull(GestosLlamada.leer("r:"))
        assertNull(GestosLlamada.leer("r:" + "👍".repeat(40)))
        assertNull(GestosLlamada.leer("m:2"))
        assertNull(GestosLlamada.leer(""))
        assertNull(GestosLlamada.leer("x:1"))
    }

    @Test
    fun `la camara se dice con v y nada mas`() {
        assertEquals("v:0", GestosLlamada.codificar(Gesto.Camara(false)))
        assertEquals("v:1", GestosLlamada.codificar(Gesto.Camara(true)))
        assertNull(GestosLlamada.leer("v:2"))
        assertNull(GestosLlamada.leer("v:"))
        assertNull(GestosLlamada.leer("v:00"))
    }

    @Test
    fun `las manos van en el orden en que se levantaron`() {
        val manos = mapOf("luis" to 300L, "ana" to 100L, "bea" to 200L)
        assertEquals(listOf("ana", "bea", "luis"), GestosLlamada.enOrden(manos))
    }

    @Test
    fun `la linea de manos dice quien`() {
        assertEquals("", GestosLlamada.linea(emptyMap(), false))
        assertEquals("Levantaste la mano", GestosLlamada.linea(emptyMap(), true))
        assertEquals("@ana levantó la mano", GestosLlamada.linea(mapOf("ana" to 1L), false))
        assertEquals(
            "Mano levantada: tú, @ana, @bea",
            GestosLlamada.linea(mapOf("bea" to 2L, "ana" to 1L), true),
        )
    }

    @Test
    fun `el ritmo frena una lluvia de reacciones de una persona y no de otra`() {
        val r = GestosLlamada.Ritmo(intervaloMs = 250)
        assertTrue(r.deja("ana", 1_000))
        assertFalse(r.deja("ana", 1_100))
        assertTrue("otra persona no espera a ana", r.deja("bea", 1_100))
        assertTrue(r.deja("ana", 1_250))
    }

    // ------------------------------------------------------------------
    //  Llamadas programadas
    // ------------------------------------------------------------------

    private val h = 60 * 60_000L
    private val min = 60_000L

    @Test
    fun `el boton de llamar aparece diez minutos antes y dura dos horas`() {
        val cuando = 100 * h
        assertFalse(LlamadasProgramadas.abierta(cuando, cuando - 11 * min))
        assertTrue(LlamadasProgramadas.abierta(cuando, cuando - 10 * min))
        assertTrue(LlamadasProgramadas.abierta(cuando, cuando + 2 * h))
        assertFalse(LlamadasProgramadas.abierta(cuando, cuando + 2 * h + 1))
        assertTrue(LlamadasProgramadas.pasada(cuando, cuando + 2 * h + 1))
    }

    @Test
    fun `el aviso es diez minutos antes, o enseguida si falta menos`() {
        val cuando = 100 * h
        assertEquals(cuando - 10 * min, LlamadasProgramadas.horaDeAviso(cuando, cuando - h))
        assertEquals(cuando - 2 * min + 30_000, LlamadasProgramadas.horaDeAviso(cuando, cuando - 2 * min))
        assertNull("ya empezo", LlamadasProgramadas.horaDeAviso(cuando, cuando + min))
    }

    @Test
    fun `lo que llega se limpia, y una fecha imposible no es llamada`() {
        assertNull(LlamadasProgramadas.segura(null))
        assertNull(LlamadasProgramadas.segura(LlamadaProgramada("x", 0)))
        assertNull(LlamadasProgramadas.segura(LlamadaProgramada("x", Long.MAX_VALUE)))
        assertEquals("Revision semanal", LlamadasProgramadas.segura(LlamadaProgramada(" Revision\nsemanal ", 1_000))!!.titulo)
        assertEquals("Llamada", LlamadasProgramadas.segura(LlamadaProgramada("   ", 1_000))!!.titulo)
        val larga = LlamadasProgramadas.segura(LlamadaProgramada("a".repeat(500), 1_000))!!.titulo
        assertEquals(LlamadasProgramadas.MAX_TITULO, larga.length)
    }

    @Test
    fun `un texto normal sale igual que antes y uno con llamada la lleva`() {
        val normal = jsonApp.encodeToString(Carga.serializer(), Carga.Texto("hola"))
        assertFalse(normal, normal.contains("llamadaProgramada"))
        val c = Carga.Texto("Llamada programada: x", llamadaProgramada = LlamadaProgramada("x", 1_000, true))
        val j = jsonApp.encodeToString(Carga.serializer(), c)
        assertTrue(j, j.contains("\"llamadaProgramada\""))
        assertEquals(c, jsonApp.decodeFromString(Carga.serializer(), j))
    }

    @Test
    fun `una version vieja ve el texto`() {
        val j = jsonApp.encodeToString(
            Carga.serializer(),
            Carga.Texto("Llamada programada: x", llamadaProgramada = LlamadaProgramada("x", 1_000)),
        ).replace("\"llamadaProgramada\"", "\"campoDelFuturo\"")
        val leido = jsonApp.decodeFromString(Carga.serializer(), j) as Carga.Texto
        assertNull(leido.llamadaProgramada)
        assertEquals("Llamada programada: x", leido.cuerpo)
    }

    @Test
    fun `la fila se reconoce solo si es un texto con llamada`() {
        val conLlamada = jsonApp.encodeToString(
            Carga.serializer(), Carga.Texto("t", llamadaProgramada = LlamadaProgramada("x", 1_000)),
        )
        assertEquals("x", LlamadasProgramadas.deFila("", conLlamada)!!.titulo)
        assertNull("sin carga", LlamadasProgramadas.deFila("", ""))
        assertNull("otra clase", LlamadasProgramadas.deFila("evento", conLlamada))
        assertNull("texto sin llamada", LlamadasProgramadas.deFila("", jsonApp.encodeToString(Carga.serializer(), Carga.Texto("t"))))
        assertNull("basura", LlamadasProgramadas.deFila("", "{no es json"))
    }

    @Test
    fun `el texto plano dice que, cuando y de que tipo`() {
        val lima = ZoneId.of("America/Lima")
        // 2026-12-09 17:00 en Lima = 22:00 UTC
        val cuando = java.time.ZonedDateTime.of(2026, 12, 9, 17, 0, 0, 0, lima).toInstant().toEpochMilli()
        val t = LlamadasProgramadas.textoPlano(LlamadaProgramada("Revision", cuando, conVideo = true), lima)
        assertTrue(t, t.contains("Videollamada programada: Revision"))
        assertTrue(t, t.contains("17:00"))
        assertTrue(t, t.contains("9 dic"))
    }
}
