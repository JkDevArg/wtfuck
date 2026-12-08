package com.wtfuck.app

import com.wtfuck.app.datos.VistaPreviaHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VistaPreviaTest {

    @Test
    fun `encuentra el enlace y le quita la puntuacion final`() {
        val e = VistaPreviaHtml.enlacesEn("mira esto: https://cientifica.edu.pe/noticias. Esta bueno")
        assertEquals("https://cientifica.edu.pe/noticias", e.single().second)
    }

    @Test
    fun `la posicion coincide con el texto`() {
        val t = "ver (https://a.com/x) ya"
        val (rango, url) = VistaPreviaHtml.enlacesEn(t).single()
        assertEquals(url, t.substring(rango))
    }

    @Test
    fun `solo http y https`() {
        assertTrue(VistaPreviaHtml.enlacesEn("javascript:alert(1) file:///etc ftp://x").isEmpty())
    }

    @Test
    fun `sin enlace no hay primero`() {
        assertNull(VistaPreviaHtml.primerEnlace("hola que tal"))
    }

    @Test
    fun `lee open graph con cualquier orden de atributos`() {
        val html = """<html><head>
            <meta content="Titulo OG" property="og:title">
            <meta property='og:description' content='Una descripcion'>
            <meta property="og:site_name" content="Sitio">
            <meta property="og:image" content="/img/portada.jpg">
            </head><body>...</body></html>"""
        val m = VistaPreviaHtml.extraer(html, "https://ejemplo.com/nota/1")
        assertEquals("Titulo OG", m.titulo)
        assertEquals("Una descripcion", m.descripcion)
        assertEquals("Sitio", m.sitio)
        assertEquals("https://ejemplo.com/img/portada.jpg", m.imagen)
    }

    @Test
    fun `sin open graph usa el title y el dominio`() {
        val m = VistaPreviaHtml.extraer("<head><title> Hola   mundo </title></head>", "https://www.ejemplo.com/a")
        assertEquals("Hola mundo", m.titulo)
        assertEquals("ejemplo.com", m.sitio)
        assertEquals("", m.imagen)
    }

    @Test
    fun `decodifica entidades`() {
        assertEquals("Peña & Cía \"2026\" é", VistaPreviaHtml.decodificar("Pe&ntilde;a &amp; C&iacute;a &quot;2026&quot; &#233;"))
    }

    @Test
    fun `imagen relativa al protocolo`() {
        assertEquals("https://cdn.x.com/a.png", VistaPreviaHtml.resolver("https://x.com/p", "//cdn.x.com/a.png"))
    }

    @Test
    fun `el dominio que se muestra es el real`() {
        // Lo que va antes de una arroba es un usuario, no el sitio: es el
        // truco de siempre para que un enlace parezca de otro lado.
        assertEquals("malo.com", VistaPreviaHtml.dominio("https://banco.com@malo.com/login"))
        assertEquals("ejemplo.com", VistaPreviaHtml.dominio("https://www.Ejemplo.com:8443/x?y=1"))
    }

    @Test
    fun `textos largos se recortan`() {
        val largo = "a".repeat(500)
        val m = VistaPreviaHtml.extraer("<head><meta property=\"og:title\" content=\"$largo\"></head>", "https://x.com")
        assertEquals(200, m.titulo.length)
    }

    @Test
    fun `leer con tope corta en el tope`() {
        val datos = ByteArray(100_000) { it.toByte() }
        val leido = VistaPreviaHtml.leerConTope(datos.inputStream(), 20_000)
        assertTrue(datos.copyOf(20_000).contentEquals(leido))
    }

    @Test
    fun `leer con tope devuelve todo si es mas corto`() {
        val datos = "<html>hola</html>".toByteArray()
        assertTrue(datos.contentEquals(VistaPreviaHtml.leerConTope(datos.inputStream(), 512 * 1024)))
        assertEquals(0, VistaPreviaHtml.leerConTope(ByteArray(0).inputStream(), 10).size)
    }

    @Test
    fun `leer con tope junta lecturas parciales`() {
        // Como un socket: entrega de a pocos bytes por vez.
        val datos = ByteArray(30_000) { (it * 7).toByte() }
        val goteo = object : java.io.InputStream() {
            var i = 0
            override fun read(): Int = if (i < datos.size) datos[i++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (i >= datos.size) return -1
                val n = minOf(len, 3, datos.size - i)
                System.arraycopy(datos, i, b, off, n); i += n
                return n
            }
        }
        assertTrue(datos.copyOf(25_000).contentEquals(VistaPreviaHtml.leerConTope(goteo, 25_000)))
    }
}
