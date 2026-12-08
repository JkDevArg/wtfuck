package com.wtfuck.app

import com.wtfuck.app.datos.HistoriaEnt
import com.wtfuck.app.ui.FilaBarra
import com.wtfuck.app.ui.SINCRONIZAR_BARRA_CADA_MS
import com.wtfuck.app.ui.filaBarraEstados
import com.wtfuck.app.ui.tocaSincronizarBarra
import org.junit.Assert.*
import org.junit.Test

/**
 * La barra de estados de arriba de la lista de chats: cuando aparece, en que
 * orden, y que no anuncia.
 */
class BarraEstadosTest {

    private val ahora = 1_800_000_000_000L
    private val hora = 3_600_000L

    private fun h(
        id: String,
        autor: String,
        creadaEn: Long = ahora - hora,
        vista: Boolean = false,
        conContenido: Boolean = true,
        expiraEn: Long = ahora + 20 * hora,
    ) = HistoriaEnt(
        id = id,
        autor = autor,
        texto = if (conContenido) "algo" else "",
        conContenido = conContenido,
        vista = vista,
        mia = autor == "yo",
        creadaEn = creadaEn,
        expiraEn = expiraEn,
    )

    @Test
    fun `sin estados de nadie la barra no existe`() {
        assertFalse(filaBarraEstados(emptyList(), "yo", ahora).visible)
        assertSame(FilaBarra.VACIA, filaBarraEstados(emptyList(), "yo", ahora))
    }

    @Test
    fun `los mios solos no encienden la barra, pero se cuentan`() {
        val fila = filaBarraEstados(listOf(h("1", "yo"), h("2", "yo")), "yo", ahora)
        assertFalse(fila.visible)
        assertEquals(2, fila.mios)
    }

    @Test
    fun `basta un contacto con algo abrible para que aparezca`() {
        val fila = filaBarraEstados(listOf(h("1", "ana")), "yo", ahora)
        assertTrue(fila.visible)
        assertEquals(listOf("ana"), fila.otros.map { it.autor })
    }

    @Test
    fun `lo que no se pudo abrir no se anuncia`() {
        val fila = filaBarraEstados(listOf(h("1", "ana", conContenido = false)), "yo", ahora)
        assertFalse(fila.visible)
    }

    @Test
    fun `lo vencido no se anuncia aunque la consulta no se haya rehecho`() {
        // La lista de chats vive horas abierta.
        val fila = filaBarraEstados(listOf(h("1", "ana", expiraEn = ahora - 1)), "yo", ahora)
        assertFalse(fila.visible)
    }

    @Test
    fun `lo no visto primero, y dentro de cada grupo lo mas reciente primero`() {
        val fila = filaBarraEstados(
            listOf(
                h("1", "vieja-sin-ver", creadaEn = ahora - 10 * hora),
                h("2", "nueva-vista", creadaEn = ahora - 1 * hora, vista = true),
                h("3", "nueva-sin-ver", creadaEn = ahora - 2 * hora),
                h("4", "vieja-vista", creadaEn = ahora - 12 * hora, vista = true),
                h("5", "yo"),
            ),
            "yo",
            ahora,
        )
        assertEquals(
            listOf("nueva-sin-ver", "vieja-sin-ver", "nueva-vista", "vieja-vista"),
            fila.otros.map { it.autor },
        )
        assertEquals("los mios no van entre los otros", 1, fila.mios)
    }

    @Test
    fun `con una sola sin ver, la persona cuenta como sin ver y ordena por la mas reciente`() {
        val fila = filaBarraEstados(
            listOf(
                h("1", "ana", creadaEn = ahora - 9 * hora, vista = true),
                h("2", "ana", creadaEn = ahora - 3 * hora, vista = false),
                h("3", "beto", creadaEn = ahora - 5 * hora, vista = false),
            ),
            "yo",
            ahora,
        )
        assertEquals(listOf("ana", "beto"), fila.otros.map { it.autor })
        val ana = fila.otros.first()
        assertTrue(ana.sinVer)
        assertEquals(2, ana.cuantas)
        assertEquals(ahora - 3 * hora, ana.ultimo)
    }

    @Test
    fun `a igual hora el orden no baila`() {
        val l = listOf(h("1", "zoe"), h("2", "ana"), h("3", "mia"))
        assertEquals(listOf("ana", "mia", "zoe"), filaBarraEstados(l, "yo", ahora).otros.map { it.autor })
        assertEquals(
            listOf("ana", "mia", "zoe"),
            filaBarraEstados(l.reversed(), "yo", ahora).otros.map { it.autor },
        )
    }

    @Test
    fun `el nombre es mi alias si lo tengo, y sale saneado`() {
        val fila = filaBarraEstados(
            listOf(h("1", "ana"), h("2", "beto")),
            "yo",
            ahora,
            // U+202E da vuelta lo que sigue: "Tatiana" se leeria distinto.
            nombres = mapOf("ana" to "Ana del trabajo", "beto" to "‮anaitat"),
        )
        val porAutor = fila.otros.associate { it.autor to it.nombre }
        assertEquals("Ana del trabajo", porAutor["ana"])
        assertEquals("anaitat", porAutor["beto"])
    }

    @Test
    fun `sin alias se usa el usuario, y un nombre vacio no deja la etiqueta en blanco`() {
        val fila = filaBarraEstados(
            listOf(h("1", "ana"), h("2", "beto")),
            "yo",
            ahora,
            nombres = mapOf("beto" to "   "),
        )
        val porAutor = fila.otros.associate { it.autor to it.nombre }
        assertEquals("ana", porAutor["ana"])
        assertEquals("?", porAutor["beto"])
    }

    @Test
    fun `las fotos salen del mapa, y la mia aparte`() {
        val fila = filaBarraEstados(
            listOf(h("1", "ana"), h("2", "beto")),
            "yo",
            ahora,
            fotos = mapOf("ana" to "https://x/ana", "yo" to "https://x/yo"),
        )
        assertEquals("https://x/yo", fila.miUrl)
        assertEquals("https://x/ana", fila.otros.first { it.autor == "ana" }.url)
        assertNull(fila.otros.first { it.autor == "beto" }.url)
    }

    @Test
    fun `la misma entrada da una barra igual, que es lo que deja saltarse el repintado`() {
        val l = listOf(h("1", "ana"), h("2", "beto", vista = true))
        assertEquals(filaBarraEstados(l, "yo", ahora), filaBarraEstados(l.toList(), "yo", ahora))
    }

    @Test
    fun `se pregunta al servidor como mucho una vez por minuto`() {
        assertTrue("la primera vez si", tocaSincronizarBarra(0, ahora))
        assertFalse(tocaSincronizarBarra(ahora - 10_000, ahora))
        assertTrue(tocaSincronizarBarra(ahora - SINCRONIZAR_BARRA_CADA_MS, ahora))
        assertTrue("un reloj que fue para atras no la bloquea", tocaSincronizarBarra(ahora + 5 * hora, ahora))
    }
}
