package com.wtfuck.app

import com.wtfuck.app.datos.PedidosUbicacion
import com.wtfuck.app.datos.jsonApp
import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.PedidoUbicacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pedir la ubicacion: un texto con tarjeta. Ver `PedidosUbicacion`. */
class PedidosUbicacionTest {

    private fun json(c: Carga) = jsonApp.encodeToString(Carga.serializer(), c)
    private val pedido = Carga.Texto(PedidosUbicacion.TEXTO, pedidoUbicacion = PedidoUbicacion())

    @Test
    fun `un texto normal no lleva el campo y uno con pedido si`() {
        assertFalse(json(Carga.Texto("hola")).contains("pedidoUbicacion"))
        val j = json(pedido)
        assertTrue(j, j.contains("\"pedidoUbicacion\""))
        assertEquals(pedido, jsonApp.decodeFromString(Carga.serializer(), j))
    }

    @Test
    fun `una version vieja ve el texto`() {
        val j = json(pedido).replace("\"pedidoUbicacion\"", "\"campoDelFuturo\"")
        val leido = jsonApp.decodeFromString(Carga.serializer(), j) as Carga.Texto
        assertNull(leido.pedidoUbicacion)
        assertEquals(PedidosUbicacion.TEXTO, leido.cuerpo)
    }

    @Test
    fun `la fila se reconoce solo si es un texto con pedido`() {
        assertNotNull(PedidosUbicacion.deFila("", json(pedido)))
        assertNull("sin carga", PedidosUbicacion.deFila("", ""))
        assertNull("otra clase", PedidosUbicacion.deFila("ubicacion", json(pedido)))
        assertNull("texto sin pedido", PedidosUbicacion.deFila("", json(Carga.Texto("t"))))
        assertNull("basura", PedidosUbicacion.deFila("", "{no es json"))
    }

    @Test
    fun `quien pide no puede marcarlo contestado del otro lado`() {
        val trampa = Carga.Texto("x", pedidoUbicacion = PedidoUbicacion(contestadoEn = 123))
        assertEquals(0L, PedidosUbicacion.paraGuardar(trampa).pedidoUbicacion!!.contestadoEn)
    }

    @Test
    fun `contestar deja la hora y un texto sin pedido no se marca`() {
        assertEquals(500L, PedidosUbicacion.contestado(pedido, 500)!!.pedidoUbicacion!!.contestadoEn)
        assertNull(PedidosUbicacion.contestado(Carga.Texto("t"), 500))
    }

    @Test
    fun `solo se pide en un chat directo y siendo miembro`() {
        assertTrue(PedidosUbicacion.sePuedePedir("directa", true))
        assertFalse(PedidosUbicacion.sePuedePedir("directa", false))
        for (t in listOf("grupo", "canal", "notas", null)) assertFalse(t, PedidosUbicacion.sePuedePedir(t, true))
    }
}
