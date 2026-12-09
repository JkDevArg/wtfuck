package com.wtfuck.app

import com.wtfuck.app.datos.PerfilGuardado
import com.wtfuck.app.ui.EstadoLista
import com.wtfuck.app.ui.estadoLista
import com.wtfuck.protocol.UsuarioPublico
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * La pantalla de Chats sin servidor (2026-12-09).
 *
 * Se vio el estado vacio "Todavía no tienes conversaciones" y el avatar propio
 * con iniciales, con el servidor apagado y la base local llena. La lista nunca
 * dependio de la red -sale de Room-, pero la pantalla confundia "la base aun no
 * contesto" con "no hay chats", y la foto propia solo existia si el servidor
 * respondia.
 */
class SinServidorTest {

    // ------------------------------------------------ lista: cargando != vacia

    @Test
    fun `antes de que la base conteste no es una lista vacia`() {
        assertEquals(EstadoLista.CARGANDO, estadoLista(null))
    }

    @Test
    fun `la base contesto sin filas`() {
        assertEquals(EstadoLista.VACIA, estadoLista(emptyList<Any>()))
    }

    @Test
    fun `la base contesto con chats`() {
        assertEquals(EstadoLista.CON_CHATS, estadoLista(listOf("c1")))
    }

    // ------------------------------------------------ perfil propio guardado

    private fun yo(username: String = "goblin2026", avatar: Long = 1733700000000) = UsuarioPublico(
        usuarioId = "u-1", username = username, dispositivoId = "d-1", identidadPub = "pub",
        nombreMostrado = "Goblin", avatarVersion = avatar,
    )

    @Test
    fun `sin red se recupera la foto que ya se conocia`() {
        val guardado = PerfilGuardado.codificar(yo())
        val leido = PerfilGuardado.leer(guardado, "goblin2026")
        assertEquals(1733700000000, leido?.avatarVersion)
        assertEquals("Goblin", leido?.nombreMostrado)
    }

    @Test
    fun `el username de la sesion se compara sin mayusculas`() {
        val guardado = PerfilGuardado.codificar(yo())
        assertEquals("goblin2026", PerfilGuardado.leer(guardado, "Goblin2026")?.username)
    }

    @Test
    fun `nunca el perfil de otra cuenta`() {
        // Un cierre de sesion que murio a medias no puede dejarle a la cuenta
        // siguiente la cara de la anterior.
        val guardado = PerfilGuardado.codificar(yo(username = "otra"))
        assertNull(PerfilGuardado.leer(guardado, "goblin2026"))
    }

    @Test
    fun `sin sesion no hay perfil`() {
        assertNull(PerfilGuardado.leer(PerfilGuardado.codificar(yo()), null))
    }

    @Test
    fun `nada guardado o basura da null y no revienta`() {
        assertNull(PerfilGuardado.leer(null, "goblin2026"))
        assertNull(PerfilGuardado.leer("", "goblin2026"))
        assertNull(PerfilGuardado.leer("{no es json", "goblin2026"))
        assertNull(PerfilGuardado.leer("""{"username":"goblin2026"}""", "goblin2026"))
    }

    @Test
    fun `campos nuevos del servidor no rompen la copia vieja`() {
        val conExtra = PerfilGuardado.codificar(yo()).dropLast(1) + ""","campoFuturo":42}"""
        assertEquals("goblin2026", PerfilGuardado.leer(conExtra, "goblin2026")?.username)
    }
}
