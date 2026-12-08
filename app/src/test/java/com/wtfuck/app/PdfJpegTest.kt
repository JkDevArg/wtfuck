package com.wtfuck.app

import com.wtfuck.app.datos.PdfJpeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * El PDF del escaner, leido como lo leeria un visor: por la tabla de
 * desplazamientos. Si un numero de esa tabla esta corrido un byte, muchos
 * visores lo "reparan" en silencio y otros no abren el archivo.
 */
class PdfJpegTest {

    private fun jpeg(w: Int, h: Int): ByteArray {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until w) for (y in 0 until h) img.setRGB(x, y, (x * 7 + y * 3) and 0xFFFFFF)
        return ByteArrayOutputStream().also { ImageIO.write(img, "jpg", it) }.toByteArray()
    }

    private fun armar(vararg paginas: PdfJpeg.Pagina): ByteArray {
        val out = ByteArrayOutputStream()
        val pdf = PdfJpeg(out, paginas.size)
        paginas.forEach { pdf.agregar(it) }
        pdf.terminar()
        return out.toByteArray()
    }

    private fun texto(b: ByteArray) = String(b, Charsets.ISO_8859_1)

    @Test
    fun `la tabla de desplazamientos apunta a cada objeto`() {
        val pdf = armar(PdfJpeg.Pagina(jpeg(40, 60), 40, 60), PdfJpeg.Pagina(jpeg(80, 30), 80, 30))
        val t = texto(pdf)
        assertTrue(t.startsWith("%PDF-1.4"))
        assertTrue(t.endsWith("%%EOF\n"))

        val inicioXref = Regex("startxref\n(\\d+)\n").find(t)!!.groupValues[1].toInt()
        assertTrue(t.startsWith("xref", inicioXref))

        val filas = Regex("(\\d{10}) 00000 n ").findAll(t).map { it.groupValues[1].toInt() }.toList()
        assertEquals(2 + 2 * 3, filas.size)
        filas.forEachIndexed { i, off -> assertTrue("objeto ${i + 1}", t.startsWith("${i + 1} 0 obj", off)) }
        assertTrue(t.contains("/Size ${filas.size + 1} /Root 1 0 R"))
    }

    @Test
    fun `cada pagina lleva su jpeg entero y su hoja`() {
        val j = jpeg(40, 60)
        val pdf = armar(PdfJpeg.Pagina(j, 40, 60), PdfJpeg.Pagina(jpeg(80, 30), 80, 30))
        val t = texto(pdf)
        assertTrue(t.contains("/Kids [3 0 R 6 0 R] /Count 2"))
        // Vertical en A4 vertical, apaisada en A4 apaisada.
        assertTrue(t.contains("/MediaBox [0 0 595 842]"))
        assertTrue(t.contains("/MediaBox [0 0 842 595]"))
        assertTrue(t.contains("/Width 40 /Height 60"))
        assertTrue(t.contains("/Filter /DCTDecode /Length ${j.size} >>"))
        // Los bytes del JPEG estan tal cual dentro del flujo.
        val inicio = t.indexOf("stream\n", t.indexOf("/Length ${j.size}")) + "stream\n".length
        assertEquals(texto(j), t.substring(inicio, inicio + j.size))
    }

    @Test
    fun `la imagen se dibuja centrada desde abajo`() {
        // 40x60 en 595x842: escala por el alto -> 561.33 x 842, centrada en x.
        val t = texto(armar(PdfJpeg.Pagina(jpeg(40, 60), 40, 60)))
        assertTrue(t, t.contains("q 561.33 0 0 842.00 16.83 0.00 cm /Im0 Do Q"))
    }

    @Test(expected = IllegalStateException::class)
    fun `no se cierra un pdf al que le faltan paginas`() {
        val pdf = PdfJpeg(ByteArrayOutputStream(), 2)
        pdf.agregar(PdfJpeg.Pagina(jpeg(10, 10), 10, 10))
        pdf.terminar()
    }

    @Test(expected = IllegalStateException::class)
    fun `no se agregan mas paginas de las anunciadas`() {
        val pdf = PdfJpeg(ByteArrayOutputStream(), 1)
        pdf.agregar(PdfJpeg.Pagina(jpeg(10, 10), 10, 10))
        pdf.agregar(PdfJpeg.Pagina(jpeg(10, 10), 10, 10))
    }
}
