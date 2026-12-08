package com.wtfuck.app

import com.wtfuck.app.datos.LlamadasDesconocidas
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cuando una llamada no suena. Ver `LlamadasDesconocidas`. */
class LlamadasDesconocidasTest {

    private fun silencia(
        activo: Boolean = true,
        directa: Boolean = true,
        contacto: Boolean = false,
        escribi: Boolean = false,
    ) = LlamadasDesconocidas.silenciar(activo, directa, contacto, escribi)

    @Test
    fun `un desconocido de verdad no suena`() = assertTrue(silencia())

    @Test
    fun `con el ajuste apagado suena todo`() = assertFalse(silencia(activo = false))

    @Test
    fun `un contacto suena aunque nunca le haya escrito`() = assertFalse(silencia(contacto = true))

    @Test
    fun `alguien a quien le escribi suena aunque no este agendado`() = assertFalse(silencia(escribi = true))

    @Test
    fun `las llamadas de grupo suenan siempre`() = assertFalse(silencia(directa = false))
}
