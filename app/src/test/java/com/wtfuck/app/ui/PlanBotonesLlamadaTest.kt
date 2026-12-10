package com.wtfuck.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanBotonesLlamadaTest {

    // Un telefono de 411 dp con 24 dp de margen a cada lado deja ~363 dp.
    private val telefono = 363f
    // Una tablet de 800 dp, con los mismos margenes.
    private val tablet = 752f

    @Test fun enUnTelefonoSeisBotonesNoCabenEnUnaFila() {
        assertFalse(PlanBotonesLlamada.unaFila(6, telefono))
    }

    @Test fun enUnTelefonoLosCuatroDeMientrasSuenaSiCaben() {
        assertTrue(PlanBotonesLlamada.unaFila(4, telefono))
    }

    @Test fun enUnaTabletCabenTodos() {
        assertTrue(PlanBotonesLlamada.unaFila(6, tablet))
    }
}
