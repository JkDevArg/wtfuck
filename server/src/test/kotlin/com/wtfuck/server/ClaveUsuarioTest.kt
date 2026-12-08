package com.wtfuck.server

import com.wtfuck.protocol.ClaveUsuario
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Clave de usuario, la parte que no necesita base: el hash y los limites.
 * El recorrido entero -pedirla, fallarla, el 429, el oraculo- lo prueba
 * `pruebas/clave-usuario.mjs` contra el servidor de verdad.
 */
class ClaveUsuarioTest {

    @Test
    fun `se guarda un hash con sal y no la clave`() {
        val clave = ClaveUsuario.paraGuardar("k7p0")!!
        val h1 = Cripto.hashPassword(clave)
        val h2 = Cripto.hashPassword(clave)
        assertTrue(h1.startsWith("argon2id$"))
        assertFalse(h1.contains(clave))
        // Sal distinta: dos personas con la misma clave no tienen el mismo hash.
        assertTrue(h1 != h2)
    }

    @Test
    fun `se reconoce escrita como sea y no se confunde con otra`() {
        val h = Cripto.hashPassword(ClaveUsuario.paraGuardar("K7P0")!!)
        for (escrita in listOf("K7P0", "k7po", " k7-p0 ")) {
            val normal = ClaveUsuario.paraComparar(escrita)
            assertNotNull(normal, escrita)
            assertTrue(Cripto.verificarPassword(normal, h), escrita)
        }
        assertFalse(Cripto.verificarPassword(ClaveUsuario.paraComparar("K7P1")!!, h))
        // Malformada: ni llega a compararse (el servidor no gasta un Argon2).
        assertNull(ClaveUsuario.paraComparar("K7"))
    }

    @Test
    fun `los limites de la clave estan en la consola y caben en ella`() {
        val claves = listOf(
            "clave_usuario_fallos", "clave_usuario_fallos_destino",
            "clave_usuario_fallos_dia", "clave_usuario_fallos_destino_dia",
            "cambiar_clave_usuario",
        )
        for (k in claves) {
            val r = Limitador.porDefecto(k)
            assertNotNull(r, "falta $k en AJUSTABLES")
            // La consola rechaza ventanas de mas de un dia (Panel.ajustarEnBase):
            // un defecto que no se pudiera volver a escribir desde ahi seria
            // un limite que solo se cambia desplegando.
            assertTrue(r.ventana.seconds in 1..86_400, k)
        }
    }

    @Test
    fun `el de destino es mas holgado que el de quien intenta`() {
        // Si fuera al reves, una sola cuenta agotaria el del destino y dejaria
        // a esa persona sin contactos nuevos con cinco fallos.
        val quien = Limitador.porDefecto("clave_usuario_fallos")!!
        val destino = Limitador.porDefecto("clave_usuario_fallos_destino")!!
        val quienDia = Limitador.porDefecto("clave_usuario_fallos_dia")!!
        val destinoDia = Limitador.porDefecto("clave_usuario_fallos_destino_dia")!!
        assertTrue(destino.cuantas > quien.cuantas)
        assertTrue(destinoDia.cuantas > quienDia.cuantas)
        assertEquals(quien.ventana, destino.ventana)
    }
}
