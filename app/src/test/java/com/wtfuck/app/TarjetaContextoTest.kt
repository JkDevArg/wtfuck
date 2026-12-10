package com.wtfuck.app

import com.wtfuck.app.datos.ContactoEnt
import com.wtfuck.app.datos.GrupoLocal
import com.wtfuck.app.datos.TarjetaContexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TarjetaContextoTest {

    private val contactos = listOf(
        ContactoEnt("joaquin", alias = "Joaquín Centurión"),
        ContactoEnt("mama", alias = "Mamá"),
        ContactoEnt("ana"),
    )

    @Test
    fun `solo con desconocidos en chats directos`() {
        assertTrue(TarjetaContexto.mostrar(esDirecta = true, esContacto = false, leEscribiAlgunaVez = false))
        assertFalse(TarjetaContexto.mostrar(esDirecta = true, esContacto = true, leEscribiAlgunaVez = false))
        assertFalse(TarjetaContexto.mostrar(esDirecta = true, esContacto = false, leEscribiAlgunaVez = true))
        assertFalse(TarjetaContexto.mostrar(esDirecta = false, esContacto = false, leEscribiAlgunaVez = false))
    }

    @Test
    fun `grupos en comun solo donde sigo y ordenados`() {
        val grupos = listOf(
            GrupoLocal("Trabajo", listOf("pepe", "Extrano"), soyMiembro = true),
            GrupoLocal("asado", listOf("extrano"), soyMiembro = true),
            GrupoLocal("Viejo", listOf("extrano"), soyMiembro = false),
            GrupoLocal("Otro", listOf("pepe"), soyMiembro = true),
        )
        val c = TarjetaContexto.calcular("Extrano", "", contactos, grupos)
        assertEquals(listOf("asado", "Trabajo"), c.gruposEnComun)
        assertNull(c.pareceA)
    }

    @Test
    fun `usuario con numeros que imitan letras se parece al contacto`() {
        val p = TarjetaContexto.contactoParecido("j0aqu1n", "", contactos)
        assertEquals("joaquin", p?.username)
    }

    @Test
    fun `nombre mostrado copiado del alias se detecta`() {
        val p = TarjetaContexto.contactoParecido("soporte_x", "Joaquin Centurion.", contactos)
        assertEquals("joaquin", p?.username)
    }

    @Test
    fun `una letra de diferencia en nombres largos se detecta`() {
        assertEquals("joaquin", TarjetaContexto.contactoParecido("joaquim", "", contactos)?.username)
        assertEquals("joaquin", TarjetaContexto.contactoParecido("joaquinn", "", contactos)?.username)
    }

    @Test
    fun `nombres cortos distintos no se confunden`() {
        // "ana" y "ama" son dos personas: en nombres cortos una letra es otra persona.
        assertNull(TarjetaContexto.contactoParecido("ama", "", contactos))
        assertNull(TarjetaContexto.contactoParecido("lucia", "Lucía", contactos))
    }

    @Test
    fun `el propio contacto no se parece a si mismo`() {
        assertNull(TarjetaContexto.contactoParecido("joaquin", "Joaquín Centurión", contactos))
    }

    @Test
    fun `rn se lee como m`() {
        assertEquals("mama", TarjetaContexto.contactoParecido("rnama", "", contactos)?.username)
    }

    @Test
    fun `texto de grupos en comun`() {
        assertEquals("No tienen grupos en común.", com.wtfuck.app.ui.textoGrupos(emptyList()))
        assertEquals("Grupo en común: Trabajo.", com.wtfuck.app.ui.textoGrupos(listOf("Trabajo")))
        assertEquals("Grupos en común: A, B y C.", com.wtfuck.app.ui.textoGrupos(listOf("A", "B", "C")))
        assertEquals("Grupos en común: A, B, C y 2 más.", com.wtfuck.app.ui.textoGrupos(listOf("A", "B", "C", "D", "E")))
    }

    @Test
    fun `antiguedad de la cuenta`() {
        val n = TarjetaContexto.Nivel.entries
        assertEquals(TarjetaContexto.Nivel.ALERTA, TarjetaContexto.textoAntiguedad("dias")?.second)
        assertEquals(TarjetaContexto.Nivel.CUIDADO, TarjetaContexto.textoAntiguedad("semanas")?.second)
        assertEquals(TarjetaContexto.Nivel.NORMAL, TarjetaContexto.textoAntiguedad("anios")?.second)
        assertEquals("Su cuenta se creó esta semana.", TarjetaContexto.textoAntiguedad("dias")?.first)
        // Sin dato (sin red, o no te escribio) no hay linea: nada de inventar.
        assertNull(TarjetaContexto.textoAntiguedad(null))
        assertNull(TarjetaContexto.textoAntiguedad("algo-nuevo"))
        assertTrue(n.size == 3)
    }

    @Test
    fun `como llego`() {
        assertEquals("Te escribió con tu enlace o tu QR de contacto.", TarjetaContexto.textoOrigen("enlace"))
        assertEquals("Conocía tu clave de usuario.", TarjetaContexto.textoOrigen("clave"))
        assertEquals("Te encontró por un grupo que comparten.", TarjetaContexto.textoOrigen("grupo"))
        assertEquals("Llegó con tu @usuario: lo buscó o alguien se lo pasó.", TarjetaContexto.textoOrigen("usuario"))
        assertNull(TarjetaContexto.textoOrigen(null))
        assertNull(TarjetaContexto.textoOrigen("otro"))
        // El servidor decide en este orden: lo mas fuerte que pudo comprobar.
        assertEquals("enlace", com.wtfuck.protocol.OrigenDirecta.de(porEnlace = true, conClave = true, compartenGrupo = true))
        assertEquals("clave", com.wtfuck.protocol.OrigenDirecta.de(porEnlace = false, conClave = true, compartenGrupo = true))
        assertEquals("grupo", com.wtfuck.protocol.OrigenDirecta.de(porEnlace = false, conClave = false, compartenGrupo = true))
        assertEquals("usuario", com.wtfuck.protocol.OrigenDirecta.de(porEnlace = false, conClave = false, compartenGrupo = false))
    }

    @Test
    fun `tramos del protocolo`() {
        val dia = 24L * 60 * 60 * 1000
        assertEquals("dias", com.wtfuck.protocol.Antiguedad.tramo(0))
        assertEquals("dias", com.wtfuck.protocol.Antiguedad.tramo(7 * dia - 1))
        assertEquals("semanas", com.wtfuck.protocol.Antiguedad.tramo(7 * dia))
        assertEquals("meses", com.wtfuck.protocol.Antiguedad.tramo(30 * dia))
        assertEquals("anios", com.wtfuck.protocol.Antiguedad.tramo(365 * dia))
    }
}
