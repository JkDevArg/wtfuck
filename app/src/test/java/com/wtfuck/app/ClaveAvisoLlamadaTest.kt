package com.wtfuck.app

import com.wtfuck.app.datos.ClaveAvisoLlamada
import com.wtfuck.app.datos.EstadoLlamada
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * La notificacion de la llamada se republica solo cuando cambia algo que
 * muestra. Antes cada boton de la llamada la volvia a sacar encima.
 */
class ClaveAvisoLlamadaTest {

    private val base = EstadoLlamada(
        llamadaId = "l1",
        conversacionId = "c1",
        conQuien = "ana",
        conVideo = true,
        saliente = true,
        fase = EstadoLlamada.Fase.EN_CURSO,
        participantes = mapOf("d1" to "ana"),
    )

    private fun clave(e: EstadoLlamada?) = ClaveAvisoLlamada.de(e)

    @Test fun losBotonesDeLaLlamadaNoCambianLaClave() {
        val k = clave(base)
        assertEquals(k, clave(base.copy(silenciado = true)))
        assertEquals(k, clave(base.copy(camaraActiva = false)))
        assertEquals(k, clave(base.copy(altavoz = true)))
        assertEquals(k, clave(base.copy(miMano = true)))
    }

    @Test fun loQueHaceElOtroLadoTampoco() {
        val k = clave(base)
        assertEquals(k, clave(base.copy(manos = mapOf("ana" to 1L))))
        assertEquals(k, clave(base.copy(camarasApagadas = setOf("d1"))))
        assertEquals(k, clave(base.copy(estadoDe = mapOf("ana" to "dentro"))))
        assertEquals(k, clave(base.copy(presentando = "ana")))
        assertEquals(k, clave(base.copy(conectadaEn = 123L)))
    }

    @Test fun loQueSeVeEnLaNotificacionSiLaCambia() {
        val k = clave(base)
        assertNotEquals(k, clave(base.copy(fase = EstadoLlamada.Fase.CONECTANDO)))
        assertNotEquals(k, clave(base.copy(conVideo = false)))
        assertNotEquals(k, clave(base.copy(saliente = false)))
        assertNotEquals(k, clave(base.copy(conQuien = "beto")))
    }

    @Test fun presentarYoCambiaElTipoDePrimerPlano() {
        // Sin esto, Android 14 rechaza la proyeccion de pantalla.
        assertNotEquals(clave(base), clave(base.copy(presentando = "yo", presentoYo = true)))
    }

    @Test fun sinLlamadaNoHayClave() {
        assertNull(clave(null))
    }
}
