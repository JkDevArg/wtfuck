package com.wtfuck.app

import com.wtfuck.app.datos.EtiquetasMiembro
import com.wtfuck.app.datos.jsonApp
import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.CargaAdjunto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La etiqueta de miembro la escribe otra persona y llega pegada a sus
 * mensajes: hay que limpiarla, decidir si pisa a la guardada, y no ensuciar
 * los mensajes de quien no tiene una.
 */
class EtiquetasMiembroTest {

    // ------------------------------------------------------------------
    //  Limpieza
    // ------------------------------------------------------------------

    @Test
    fun `null sigue siendo null y vacio sigue siendo vacio`() {
        // "No la toco" y "la quite" son cosas distintas.
        assertNull(EtiquetasMiembro.limpiar(null))
        assertEquals("", EtiquetasMiembro.limpiar(""))
        assertEquals("", EtiquetasMiembro.limpiar("   \n\t "))
    }

    @Test
    fun `saltos y espacios se colapsan`() {
        assertEquals("Mamá de Lucas", EtiquetasMiembro.limpiar("  Mamá\n de\t\tLucas  "))
    }

    @Test
    fun `fuera los de control y de formato`() {
        // Un RLO daria vuelta el texto de las burbujas que vienen despues.
        assertEquals("abc", EtiquetasMiembro.limpiar("\u202Eabc"))
        assertEquals("a b", EtiquetasMiembro.limpiar("a\u0000b"))
        assertEquals("a b", EtiquetasMiembro.limpiar("a\u200Bb"))
    }

    @Test
    fun `el ZWJ de los emojis compuestos se queda`() {
        val familia = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        assertEquals(familia, EtiquetasMiembro.limpiar(familia))
    }

    @Test
    fun `se corta en el tope sin partir un emoji`() {
        val larga = "\uD83D\uDE00".repeat(EtiquetasMiembro.MAX + 5)
        val l = EtiquetasMiembro.limpiar(larga)!!
        assertEquals(EtiquetasMiembro.MAX, l.codePointCount(0, l.length))
        assertFalse(Character.isHighSurrogate(l.last()))
    }

    @Test
    fun `cortar no deja un espacio colgando`() {
        val s = "a".repeat(EtiquetasMiembro.MAX - 1) + " b"
        assertEquals("a".repeat(EtiquetasMiembro.MAX - 1), EtiquetasMiembro.limpiar(s))
    }

    // ------------------------------------------------------------------
    //  Quien gana
    // ------------------------------------------------------------------

    @Test
    fun `la primera siempre entra`() {
        assertTrue(EtiquetasMiembro.reemplaza(null, 5))
    }

    @Test
    fun `un mensaje viejo no pisa una etiqueta mas nueva`() {
        assertFalse(EtiquetasMiembro.reemplaza(desde = 200, llega = 100))
        assertTrue(EtiquetasMiembro.reemplaza(desde = 100, llega = 200))
        assertTrue("la misma hora, la ultima que llega", EtiquetasMiembro.reemplaza(100, 100))
    }

    @Test
    fun `junto al nombre`() {
        assertEquals("Ana · Diseño", EtiquetasMiembro.conNombre("Ana", "Diseño"))
        assertEquals("Ana", EtiquetasMiembro.conNombre("Ana", ""))
        assertEquals("Ana", EtiquetasMiembro.conNombre("Ana", "  "))
    }

    // ------------------------------------------------------------------
    //  En el cable
    // ------------------------------------------------------------------

    @Test
    fun `sin etiqueta el texto sale igual que antes`() {
        val j = jsonApp.encodeToString(Carga.serializer(), Carga.Texto("hola"))
        assertFalse(j, j.contains("etiquetaMiembro"))
    }

    @Test
    fun `quitarla viaja como vacio y vuelve como vacio`() {
        for (e in listOf("Diseño", "")) {
            val c = Carga.Texto("hola", etiquetaMiembro = e)
            val j = jsonApp.encodeToString(Carga.serializer(), c)
            assertTrue(j, j.contains("\"etiquetaMiembro\":\"$e\""))
            assertEquals(c, jsonApp.decodeFromString(Carga.serializer(), j))
        }
    }

    @Test
    fun `el adjunto tambien la lleva, y sin ella no la escribe`() {
        val base = CargaAdjunto(adjuntoId = "a", clase = "imagen", clave = "k", nonce = "n")
        val sin = jsonApp.encodeToString(Carga.serializer(), base)
        assertFalse(sin, sin.contains("etiquetaMiembro"))
        val con = base.copy(etiquetaMiembro = "Tesorería")
        val j = jsonApp.encodeToString(Carga.serializer(), con)
        assertEquals(con, jsonApp.decodeFromString(Carga.serializer(), j))
    }
}
