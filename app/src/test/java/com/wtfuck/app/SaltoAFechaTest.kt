package com.wtfuck.app

import com.wtfuck.app.datos.SaltoAFecha
import com.wtfuck.app.datos.SaltoAFecha.Resultado
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Buscar por fecha. Lo que se rompe aqui son los bordes: la medianoche, la
 * zona horaria y los dias sin mensajes.
 */
class SaltoAFechaTest {

    private val lima = ZoneId.of("America/Lima")
    private fun t(dia: Int, hora: Int, min: Int = 0, zona: ZoneId = lima): Long =
        LocalDateTime.of(2026, 5, dia, hora, min).atZone(zona).toInstant().toEpochMilli()

    @Test
    fun `lleva al primer mensaje del dia`() {
        val creados = listOf(t(2, 23), t(3, 9), t(3, 18), t(4, 8))
        assertEquals(Resultado.EseDia(1), SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 3), lima))
    }

    @Test
    fun `la medianoche es del dia que empieza`() {
        val creados = listOf(t(2, 23, 59), t(3, 0, 0))
        assertEquals(Resultado.EseDia(1), SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 3), lima))
    }

    @Test
    fun `un dia sin mensajes lleva al siguiente que tiene, y lo dice`() {
        val creados = listOf(t(1, 10), t(5, 12), t(6, 9))
        assertEquals(
            Resultado.Siguiente(1, LocalDate.of(2026, 5, 5)),
            SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 3), lima),
        )
    }

    @Test
    fun `despues de la fecha no hay nada`() {
        val creados = listOf(t(1, 10), t(2, 10))
        assertEquals(Resultado.Ninguno, SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 9), lima))
    }

    @Test
    fun `el dia se corta con la zona del telefono, no con UTC`() {
        // 3 de mayo a las 21:00 en Lima ya es 4 de mayo en UTC.
        val creados = listOf(t(3, 21))
        assertEquals(Resultado.EseDia(0), SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 3), lima))
        assertEquals(Resultado.Ninguno, SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 4), lima))
    }

    @Test
    fun `ignora las lineas de sistema y no asume orden`() {
        val creados = listOf(t(3, 18), null, t(3, 9), t(4, 1))
        assertEquals(Resultado.EseDia(2), SaltoAFecha.buscar(creados, LocalDate.of(2026, 5, 3), lima))
    }
}
