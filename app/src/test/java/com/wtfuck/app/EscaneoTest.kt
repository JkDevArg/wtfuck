package com.wtfuck.app

import com.wtfuck.app.datos.Escaneo
import com.wtfuck.app.datos.Escaneo.P
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** La geometria del escaner. Ver `Escaneo`. */
class EscaneoTest {

    private val hoja = listOf(P(100f, 120f), P(900f, 80f), P(950f, 1300f), P(60f, 1250f))

    @Test
    fun `el contorno inicial es valido`() = assertTrue(Escaneo.esConvexo(Escaneo.inicial()))

    @Test
    fun `ordena las esquinas aunque lleguen mezcladas`() {
        val mezcla = listOf(hoja[2], hoja[0], hoja[3], hoja[1])
        assertEquals(hoja, Escaneo.ordenar(mezcla))
    }

    @Test
    fun `una hoja en perspectiva es convexa`() = assertTrue(Escaneo.esConvexo(hoja))

    @Test
    fun `un contorno cruzado no vale`() {
        // Se intercambian las dos de abajo: el contorno se cruza en X.
        assertFalse(Escaneo.esConvexo(listOf(hoja[0], hoja[1], hoja[3], hoja[2])))
    }

    @Test
    fun `una esquina hundida hacia adentro no vale`() {
        val hundida = hoja.toMutableList().also { it[2] = P(400f, 500f) }
        assertFalse(Escaneo.esConvexo(hundida))
    }

    @Test
    fun `tres esquinas en linea no valen`() {
        assertFalse(Escaneo.esConvexo(listOf(P(0f, 0f), P(5f, 0f), P(10f, 0f), P(0f, 10f))))
    }

    @Test
    fun `toca la esquina mas cercana dentro del radio`() {
        assertEquals(1, Escaneo.cercana(hoja, P(890f, 95f), 48f))
        assertEquals(-1, Escaneo.cercana(hoja, P(500f, 600f), 48f))
    }

    @Test
    fun `la pagina toma el lado mas largo de cada par`() {
        val (w, h) = Escaneo.tamanoSalida(hoja, 10_000)
        // arriba: ~801, abajo: ~891.4 ; izquierda: ~1130.7, derecha: ~1221.0
        assertEquals(891, w)
        assertEquals(1221, h)
    }

    @Test
    fun `la pagina se acota sin deformarse`() {
        val (w, h) = Escaneo.tamanoSalida(hoja, 1000)
        assertEquals(1000, h)
        assertEquals(730, w)
    }

    @Test
    fun `una imagen vertical cae en una A4 vertical, centrada`() {
        val a = Escaneo.hojaA4(1000, 2000)
        assertEquals(595, a.ancho)
        assertEquals(842, a.alto)
        assertEquals(0f, a.arriba, 0.01f)
        assertEquals(842f, a.abajo, 0.01f)
        assertEquals(595f - a.der, a.izq, 0.01f)
    }

    @Test
    fun `una imagen apaisada gira la hoja`() {
        val a = Escaneo.hojaA4(3000, 1000)
        assertEquals(842, a.ancho)
        assertEquals(595, a.alto)
    }

    @Test
    fun `el nombre del pdf no lleva dos puntos`() {
        val n = Escaneo.nombrePdf(LocalDateTime.of(2026, 12, 7, 21, 5))
        assertEquals("Escaneo 2026-12-07 21.05.pdf", n)
    }
}
