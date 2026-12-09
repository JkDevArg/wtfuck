package com.wtfuck.app

import com.wtfuck.app.datos.AvisoPantalla
import org.junit.Assert.assertEquals
import org.junit.Test

class AvisoPantallaTest {

    private val contactos = setOf("ana", "beto")
    private fun esContacto(u: String) = u in contactos

    @Test
    fun `directa con un desconocido avisa, con un contacto no`() {
        assertEquals(
            listOf("soporte_wtf"),
            AvisoPantalla.desconocidos("Soporte_WTF", false, emptyList(), emptyMap(), "yo", ::esContacto),
        )
        assertEquals(
            emptyList<String>(),
            AvisoPantalla.desconocidos("ana", false, listOf("ana"), emptyMap(), "yo", ::esContacto),
        )
    }

    @Test
    fun `en grupo cuenta quien esta dentro o sonando, no quien rechazo ni yo`() {
        val d = AvisoPantalla.desconocidos(
            conQuien = "ana",
            esGrupo = true,
            participantes = listOf("ana", "yo", "zoe"),
            estadoDe = mapOf("carla" to "sonando", "dario" to "rechazo", "zoe" to "dentro", "beto" to "dentro"),
            yo = "Yo",
            esContacto = ::esContacto,
        )
        assertEquals(listOf("carla", "zoe"), d)
    }

    @Test
    fun `en grupo conQuien solo no basta`() {
        // conQuien en un grupo no es "con quien comparto": cuenta la gente de la llamada.
        assertEquals(
            emptyList<String>(),
            AvisoPantalla.desconocidos("extrano", true, listOf("ana"), emptyMap(), "yo", ::esContacto),
        )
    }

    @Test
    fun `texto de quienes`() {
        assertEquals("", AvisoPantalla.quienes(emptyList()))
        assertEquals("@zoe no está en tus contactos.", AvisoPantalla.quienes(listOf("zoe")))
        assertEquals("@carla y @zoe no están en tus contactos.", AvisoPantalla.quienes(listOf("carla", "zoe")))
        assertEquals("@a, @b y @c no están en tus contactos.", AvisoPantalla.quienes(listOf("a", "b", "c")))
    }
}
