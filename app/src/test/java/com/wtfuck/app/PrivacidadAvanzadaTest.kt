package com.wtfuck.app

import com.wtfuck.app.datos.PrivacidadAvanzada
import com.wtfuck.app.datos.PrivacidadAvanzada.Marca
import com.wtfuck.app.datos.jsonApp
import com.wtfuck.protocol.Carga
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La privacidad avanzada viaja cifrada en un texto y cada telefono decide solo
 * que cambio gana. Si esa decision no es la misma en todos, dos personas del
 * mismo chat terminan con protecciones distintas sin saberlo.
 */
class PrivacidadAvanzadaTest {

    // ------------------------------------------------------------------
    //  Quien gana
    // ------------------------------------------------------------------

    @Test
    fun `el primer cambio siempre se aplica`() {
        assertTrue(Marca(10, "a").despuesDe(null))
    }

    @Test
    fun `gana el de hora mayor, llegue antes o despues`() {
        val viejo = Marca(100, "z")
        val nuevo = Marca(200, "a")
        assertTrue(nuevo.despuesDe(viejo))
        // Un reintento tardio del viejo no pisa al nuevo.
        assertFalse(viejo.despuesDe(nuevo))
    }

    @Test
    fun `a igual hora desempata el id, igual en todos los telefonos`() {
        val a = Marca(100, "0190a")
        val b = Marca(100, "0190b")
        assertTrue(b.despuesDe(a))
        assertFalse(a.despuesDe(b))
    }

    @Test
    fun `el mismo cambio dos veces no se aplica dos veces`() {
        val m = Marca(100, "x")
        assertFalse(m.despuesDe(m.copy()))
    }

    @Test
    fun `dos cambios cruzados convergen en cualquier orden de llegada`() {
        val activa = Marca(500, "aaa") to true
        val quita = Marca(500, "bbb") to false
        fun aplicar(orden: List<Pair<Marca, Boolean>>): Boolean {
            var marca: Marca? = null
            var estado = false
            for ((m, v) in orden) if (m.despuesDe(marca)) { marca = m; estado = v }
            return estado
        }
        assertEquals(aplicar(listOf(activa, quita)), aplicar(listOf(quita, activa)))
    }

    // ------------------------------------------------------------------
    //  Como se guarda la marca
    // ------------------------------------------------------------------

    @Test
    fun `la marca se guarda y se lee igual`() {
        val m = Marca(1_765_000_000_000, "0190f3c2-uuid|con-barra")
        assertEquals(m, Marca.leer(m.codificar()))
    }

    @Test
    fun `una marca vacia o rota se lee como ninguna`() {
        assertNull(Marca.leer(""))
        assertNull(Marca.leer("|id"))
        assertNull(Marca.leer("nonumero|id"))
        assertNull(Marca.leer("123"))
    }

    // ------------------------------------------------------------------
    //  Lo que viaja
    // ------------------------------------------------------------------

    @Test
    fun `un texto normal no lleva el campo`() {
        // Con encodeDefaults un null se escribiria en cada mensaje, como paso
        // un tiempo con "botones": todos los textos mas largos y frases cortas
        // en el cubo de 512 del relleno (ver RellenoTest).
        val j = jsonApp.encodeToString(Carga.serializer(), Carga.Texto("hola"))
        assertFalse(j, j.contains("privacidadAvanzada"))
        assertFalse(j, j.contains("botones"))
        assertTrue("los demas null siguen saliendo", j.contains("\"baliza\":null"))
    }

    @Test
    fun `el cambio viaja y vuelve igual`() {
        for (v in listOf(true, false)) {
            val c = Carga.Texto(PrivacidadAvanzada.cuerpoParaOtros(v), privacidadAvanzada = v)
            val j = jsonApp.encodeToString(Carga.serializer(), c)
            assertTrue(j, j.contains("\"privacidadAvanzada\":$v"))
            assertEquals(c, jsonApp.decodeFromString(Carga.serializer(), j))
        }
    }

    @Test
    fun `un cliente que no conoce el campo lee el texto`() {
        // Asi lo ve una version vieja: un campo de mas que ignora, y el cuerpo
        // que cuenta el cambio en palabras.
        val j = jsonApp.encodeToString(
            Carga.serializer(),
            Carga.Texto(PrivacidadAvanzada.cuerpoParaOtros(true), privacidadAvanzada = true),
        ).replace("\"privacidadAvanzada\"", "\"campoDelFuturo\"")
        val leido = jsonApp.decodeFromString(Carga.serializer(), j) as Carga.Texto
        assertNull(leido.privacidadAvanzada)
        assertTrue(leido.cuerpo.contains("privacidad avanzada"))
    }

    @Test
    fun `las lineas dicen quien y que`() {
        assertTrue(PrivacidadAvanzada.lineaDe("ana", true).startsWith("@ana activó"))
        assertTrue(PrivacidadAvanzada.lineaDe("ana", false).startsWith("@ana desactivó"))
        assertTrue(PrivacidadAvanzada.lineaMia(true).startsWith("Activaste"))
        assertTrue(PrivacidadAvanzada.lineaMia(false).startsWith("Desactivaste"))
    }
}
