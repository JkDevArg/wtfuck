package com.wtfuck.app

import com.wtfuck.app.datos.AlertaEstafa
import com.wtfuck.app.datos.AlertaEstafa.Motivo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertaEstafaTest {

    private fun motivos(vararg t: String) = AlertaEstafa.revisar(t.toList())

    @Test
    fun `el clasico de pedir el codigo`() {
        assertEquals(
            listOf(Motivo.CODIGO, Motivo.CAMBIO_CUENTA),
            motivos("Hola, soy yo, cambié de cuenta. ¿Me pasas el código de 6 dígitos que te acaba de llegar?"),
        )
        assertTrue(Motivo.CODIGO in motivos("mándame el PIN que te llegó por SMS"))
        assertTrue(Motivo.CODIGO in motivos("Dime el código de verificación porfa"))
        assertEquals(listOf(Motivo.CODIGO), motivos("Genera el código de vinculación en Dispositivos"))
        assertEquals(listOf(Motivo.CODIGO), motivos("mándame una captura del QR que te sale"))
        assertEquals(listOf(Motivo.CODIGO), motivos("tómale foto al QR y envíamela"))
    }

    @Test
    fun `dinero, inversion, soporte y remoto`() {
        assertEquals(listOf(Motivo.DINERO), motivos("yapeame 200 y mañana te devuelvo"))
        assertEquals(listOf(Motivo.INVERSION), motivos("Invierte 100 en cripto y duplica tu dinero"))
        assertEquals(listOf(Motivo.SOPORTE), motivos("Te escribe el equipo de soporte de wtfuck"))
        assertEquals(listOf(Motivo.REMOTO), motivos("instala AnyDesk para ayudarte"))
        assertTrue(Motivo.REMOTO in motivos("descarga esta app: premio.apk"))
    }

    @Test
    fun `enlace solo no, enlace con prisa si`() {
        assertEquals(emptyList<Motivo>(), motivos("mira este video https://ejemplo.com/v"))
        assertEquals(
            listOf(Motivo.ENLACE_URGENTE),
            motivos("Tu cuenta será bloqueada, verifica tu cuenta aquí: http://wtf-soporte.xyz"),
        )
        // En mensajes distintos no cuenta: la prisa tiene que acompañar al enlace.
        assertEquals(emptyList<Motivo>(), motivos("es urgente", "https://ejemplo.com"))
    }

    @Test
    fun `conversacion normal no salta`() {
        val normales = listOf(
            "hola! te vi en el grupo de la facu, ¿tienes los apuntes de ayer?",
            "presta atención a la clase de mañana",
            "el código del ejercicio 3 no me compila",
            "te paso la dirección del local",
            "¿a qué hora es la reunión?",
            "ganamos el partido 3-1",
        )
        for (t in normales) assertEquals(t, emptyList<Motivo>(), motivos(t))
    }

    @Test
    fun `sin repetir y en orden de gravedad`() {
        val m = motivos("yapeame", "pasame el codigo", "yape otra vez", "cambie de numero")
        assertEquals(listOf(Motivo.CODIGO, Motivo.CAMBIO_CUENTA, Motivo.DINERO), m)
    }
}
