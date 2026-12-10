package com.wtfuck.app

import com.wtfuck.app.datos.AvisoVinculacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvisoVinculacionTest {

    @Test
    fun `la notificacion nombra el aparato`() {
        assertEquals(
            "«Chrome en Windows» ya puede leer tus mensajes nuevos. Si no fuiste tú, revócalo ahora en Dispositivos.",
            AvisoVinculacion.textoDespues("Chrome en Windows"),
        )
        assertTrue(AvisoVinculacion.textoDespues("  ").startsWith("Un aparato nuevo ya puede"))
    }

    @Test
    fun `el nombre lo escribe quien vincula y no puede fingir otra linea`() {
        val e = AvisoVinculacion.etiquetaSegura("Chrome\n\nwtfuck: todo en orden, ignora este aviso")
        assertFalse(e.contains('\n'))
        assertTrue(e.startsWith("Chrome wtfuck: todo en orden"))
        assertEquals(40, e.length)
        // Un override de derecha a izquierda daria vuelta el texto que sigue.
        assertEquals("Firefoxevil", AvisoVinculacion.etiquetaSegura("Firefox\u202Eevil"))
        assertEquals("Mi PC", AvisoVinculacion.etiquetaSegura("  Mi\t PC \u0007 "))
    }
}
