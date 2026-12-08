package com.wtfuck.app

import com.wtfuck.app.datos.ApiError
import com.wtfuck.app.datos.jsonApp
import com.wtfuck.app.ui.FalloAlAbrir
import com.wtfuck.protocol.ClaveUsuario
import com.wtfuck.protocol.DirectaReq
import com.wtfuck.protocol.ErrorResp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La clave de usuario: formato, normalizacion y que hace la app con cada rechazo. */
class ClaveUsuarioTest {

    @Test
    fun `el alfabeto no tiene I, O ni U y tiene 33 simbolos`() {
        assertEquals(33, ClaveUsuario.ALFABETO.length)
        assertFalse(ClaveUsuario.ALFABETO.any { it in "IOU" })
        assertEquals(ClaveUsuario.ALFABETO.length, ClaveUsuario.ALFABETO.toSet().size)
    }

    @Test
    fun `para guardar se aceptan de 4 a 6 y se pasa a mayusculas`() {
        assertEquals("AB12", ClaveUsuario.paraGuardar("ab12"))
        assertEquals("ZX9KQ7", ClaveUsuario.paraGuardar(" zx9-kq7 "))
        assertNull(ClaveUsuario.paraGuardar("AB1"))
        assertNull(ClaveUsuario.paraGuardar("AB12345"))
        assertNull(ClaveUsuario.paraGuardar(""))
    }

    @Test
    fun `para guardar NO se corrigen la O ni la I`() {
        // Cambiarle letras sin decirselo a quien la elige es peor que pedirle otra.
        assertNull(ClaveUsuario.paraGuardar("HOLA"))
        assertNull(ClaveUsuario.paraGuardar("PI12"))
        assertNull(ClaveUsuario.paraGuardar("UVA1"))
        assertNull(ClaveUsuario.paraGuardar("AB_1"))
        assertNull(ClaveUsuario.paraGuardar("ÑAÑA"))
    }

    @Test
    fun `para comparar se corrigen O por 0 e I por 1`() {
        assertEquals("H0LA", ClaveUsuario.paraComparar("hola"))
        assertEquals("P112", ClaveUsuario.paraComparar("pi12"))
        // La U no tiene con que confundirse: sigue siendo invalida.
        assertNull(ClaveUsuario.paraComparar("UVA1"))
        assertNull(ClaveUsuario.paraComparar("A1"))
    }

    @Test
    fun `lo que se guarda se reconoce al compararlo, escrito como sea`() {
        val guardada = ClaveUsuario.paraGuardar("k7p0")!!
        listOf("K7P0", "k7p0", "k7po", " K7-P0 ", "K7PO").forEach {
            assertEquals(it, guardada, ClaveUsuario.paraComparar(it))
        }
    }

    @Test
    fun `el problema se dice antes de enviar`() {
        assertNotNull(ClaveUsuario.problema("AB1"))
        assertNotNull(ClaveUsuario.problema("ABCDEFG"))
        assertTrue(ClaveUsuario.problema("HOLA")!!.contains("I, O ni U"))
        assertNotNull(ClaveUsuario.problema("AB!2"))
        assertNull(ClaveUsuario.problema("AB12"))
    }

    @Test
    fun `cada rechazo lleva a lo suyo`() {
        assertEquals(FalloAlAbrir.PEDIR_CLAVE, FalloAlAbrir.de(ApiError(403, "x", ClaveUsuario.ERROR_REQUERIDA)))
        assertEquals(FalloAlAbrir.CLAVE_INCORRECTA, FalloAlAbrir.de(ApiError(403, "x", ClaveUsuario.ERROR_INCORRECTA)))
        // El 403 de privacidad NO abre el dialogo: no es un problema de clave.
        assertEquals(FalloAlAbrir.OTRO, FalloAlAbrir.de(ApiError(403, "no acepta mensajes de desconocidos")))
        assertEquals(FalloAlAbrir.OTRO, FalloAlAbrir.de(ApiError(404, "No existe")))
        assertEquals(FalloAlAbrir.OTRO, FalloAlAbrir.de(IllegalStateException("x")))
    }

    @Test
    fun `el codigo del error viaja y uno viejo sin codigo se sigue leyendo`() {
        val conCodigo = jsonApp.encodeToString(ErrorResp.serializer(), ErrorResp("m", ClaveUsuario.ERROR_REQUERIDA))
        assertEquals(ClaveUsuario.ERROR_REQUERIDA, jsonApp.decodeFromString(ErrorResp.serializer(), conCodigo).codigo)
        assertNull(jsonApp.decodeFromString(ErrorResp.serializer(), """{"motivo":"viejo"}""").codigo)
    }

    @Test
    fun `una directa sin clave no cambia lo que se manda salvo el campo nulo`() {
        val j = jsonApp.encodeToString(DirectaReq.serializer(), DirectaReq("ana"))
        assertEquals(DirectaReq("ana"), jsonApp.decodeFromString(DirectaReq.serializer(), j))
        // Un servidor viejo ignora el campo: `ignoreUnknownKeys`.
        val conClave = jsonApp.encodeToString(DirectaReq.serializer(), DirectaReq("ana", clave = "AB12"))
        assertTrue(conClave.contains("\"clave\":\"AB12\""))
    }
}
