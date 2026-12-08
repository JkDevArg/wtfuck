package com.wtfuck.app

import com.wtfuck.app.datos.IdiomaDestino
import com.wtfuck.app.datos.TraducirAntesDeEnviar
import com.wtfuck.app.datos.TraducirAntesDeEnviar.Motivo
import com.wtfuck.app.datos.TraducirAntesDeEnviar.Version
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/**
 * "Traducir antes de enviar": que idioma se propone, que no se toca y que sale.
 *
 * ## La invariante que cruza todo el archivo
 *
 * **Lo que sale es exactamente lo que la persona eligio, y lo fijo (enlaces,
 * menciones, codigo) sale intacto.** Una mencion traducida no avisa a nadie y
 * un enlace traducido no lleva a ningun lado; las dos cosas fallan en
 * silencio, que es lo peor.
 */
class TraducirAntesDeEnviarTest {

    private val listos = listOf(
        IdiomaDestino("en", true),
        IdiomaDestino("pt-BR", true),
        IdiomaDestino("fr", false),
    )

    // ============================================================
    //  Memoria por chat
    // ============================================================

    @Test fun `las claves son por chat y no se pisan entre si`() {
        assertNotEquals(TraducirAntesDeEnviar.claveIdioma("a"), TraducirAntesDeEnviar.claveIdioma("b"))
        assertNotEquals(TraducirAntesDeEnviar.claveIdioma("a"), TraducirAntesDeEnviar.claveVisto("a"))
    }

    @Test fun `lo guardado vacio o en blanco es no recordar nada`() {
        assertNull(TraducirAntesDeEnviar.leerIdioma(null))
        assertNull(TraducirAntesDeEnviar.leerIdioma(""))
        assertNull(TraducirAntesDeEnviar.leerIdioma("   "))
        assertEquals("en", TraducirAntesDeEnviar.leerIdioma(" en "))
    }

    // ============================================================
    //  Que idioma se propone
    // ============================================================

    @Test fun `lo recordado en el chat gana a la sugerencia`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = "en", visto = "pt-BR", origen = "es", destinos = listos)
        assertEquals(Eleccion("en", Motivo.RECORDADO), e)
    }

    @Test fun `sin nada recordado se sugiere el idioma en que escribe la otra persona`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = null, visto = "pt", origen = "es", destinos = listos)
        // "pt" detectado se empareja con la variante que el telefono ofrece.
        assertEquals(Eleccion("pt-BR", Motivo.SUGERIDO), e)
    }

    @Test fun `sin nada recordado ni visto no se adivina`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = null, visto = null, origen = "es", destinos = listos)
        assertEquals(Eleccion(null, Motivo.NINGUNO), e)
    }

    @Test fun `no se sugiere un idioma que el telefono no sabe traducir`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = "de", visto = "ja", origen = "es", destinos = listos)
        assertEquals(Eleccion(null, Motivo.NINGUNO), e)
    }

    @Test fun `si la otra persona escribe en mi mismo idioma no hay sugerencia`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = null, visto = "es-PE", origen = "es", destinos = listos)
        assertEquals(Motivo.NINGUNO, e.motivo)
    }

    @Test fun `si ya escribi en el idioma del chat no hay que traducir`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = "en", visto = null, origen = "en-US", destinos = listos)
        assertEquals(Motivo.YA_ESTA, e.motivo)
    }

    @Test fun `un idioma por descargar si se propone, para poder decir donde bajarlo`() {
        val e = TraducirAntesDeEnviar.elegir(recordado = "fr", visto = null, origen = "es", destinos = listos)
        assertEquals(Eleccion("fr", Motivo.RECORDADO), e)
    }

    @Test fun `el origen es lo detectado y si no, el idioma del telefono`() {
        assertEquals("en", TraducirAntesDeEnviar.origenDeLoEscrito("en", "es-PE"))
        assertEquals("es-PE", TraducirAntesDeEnviar.origenDeLoEscrito(null, "es-PE"))
        assertEquals("es-PE", TraducirAntesDeEnviar.origenDeLoEscrito("", "es-PE"))
    }

    @Test fun `la fila pone primero el elegido, luego los listos, y quita el origen`() {
        val todos = listos + IdiomaDestino("es", true) + IdiomaDestino("de", true)
        val fila = TraducirAntesDeEnviar.ordenarDestinos(todos, origen = "es-PE", elegido = "fr").map { it.tag }
        assertEquals(listOf("fr", "de", "en", "pt-BR"), fila)
    }

    // ============================================================
    //  Lo que no se traduce
    // ============================================================

    @Test fun `enlaces menciones codigo y saltos quedan fuera del traductor`() {
        val t = "hola @tatiana mira https://a.com/x y `git pull`\nchau"
        val fijos = TraducirAntesDeEnviar.trozos(t).filter { !it.traducible }.map { it.texto }
        assertEquals(listOf("@tatiana", "https://a.com/x", "`git pull`", "\n"), fijos)
        // Partir y pegar no pierde ni un caracter.
        assertEquals(t, TraducirAntesDeEnviar.trozos(t).joinToString("") { it.texto })
    }

    @Test fun `un correo no es una mencion`() {
        val fijos = TraducirAntesDeEnviar.trozos("escribe a juan@correo.com").filter { !it.traducible }
        assertTrue(fijos.isEmpty())
    }

    @Test fun `si el texto entero conserva lo fijo, se usa la traduccion entera`() = runBlocking {
        val llamadas = mutableListOf<String>()
        val r = TraducirAntesDeEnviar.traducirCuidando("hola @tatiana, mira https://a.com") {
            llamadas += it
            "hi @tatiana, look https://a.com"
        }
        assertEquals("hi @tatiana, look https://a.com", r)
        assertEquals(1, llamadas.size)
    }

    @Test fun `si el traductor rompe una mencion, se traduce por trozos y la mencion sale intacta`() = runBlocking {
        val dic = mapOf(
            "dile a @tatiana que venga" to "tell @Tatiana to come",
            "dile a" to "tell",
            "que venga" to "to come",
        )
        val r = TraducirAntesDeEnviar.traducirCuidando("dile a @tatiana que venga") { dic.getValue(it) }
        assertEquals("tell @tatiana to come", r)
    }

    @Test fun `si el traductor rompe el enlace, el enlace sale igual y la vista previa lo encuentra`() = runBlocking {
        val original = "mira esto https://ejemplo.com/a_b"
        val r = TraducirAntesDeEnviar.traducirCuidando(original) {
            if (it == original) "look at this https://ejemplo.com/a b" else "look at this"
        }
        assertEquals("look at this https://ejemplo.com/a_b", r)
        assertEquals(
            com.wtfuck.app.datos.VistaPreviaHtml.primerEnlace(original),
            com.wtfuck.app.datos.VistaPreviaHtml.primerEnlace(r),
        )
    }

    @Test fun `los parrafos se conservan aunque el traductor junte las lineas`() = runBlocking {
        val r = TraducirAntesDeEnviar.traducirCuidando("hola\nchau") {
            when (it) { "hola\nchau" -> "hi bye"; "hola" -> "hi"; else -> "bye" }
        }
        assertEquals("hi\nbye", r)
    }

    @Test fun `solo un enlace o un emoji no se le pasa al traductor`() = runBlocking {
        var llamado = false
        val r = TraducirAntesDeEnviar.traducirCuidando("https://a.com 👍") { llamado = true; it }
        assertEquals("https://a.com 👍", r)
        assertFalse(llamado)
    }

    @Test fun `se avisa si el formato cambio al traducir`() {
        assertFalse(TraducirAntesDeEnviar.formatoCambio("es *muy* importante", "it is *very* important"))
        assertTrue(TraducirAntesDeEnviar.formatoCambio("es *muy* importante", "it is * very * important"))
        assertFalse(TraducirAntesDeEnviar.formatoCambio("sin marcas", "no marks"))
    }

    // ============================================================
    //  Que se envia
    // ============================================================

    @Test fun `enviar la traduccion manda lo editado y recuerda el idioma`() {
        val e = TraducirAntesDeEnviar.queSeEnvia("hola", "hi there!", Version.TRADUCCION, "en")
        assertEquals(TraducirAntesDeEnviar.Envio("hi there!", "en"), e)
    }

    @Test fun `enviar el original manda el original y no toca lo recordado`() {
        val e = TraducirAntesDeEnviar.queSeEnvia("hola", "hi", Version.ORIGINAL, "en")
        assertEquals(TraducirAntesDeEnviar.Envio("hola", null), e)
    }

    @Test fun `una traduccion vacia o sin idioma no se manda`() {
        assertNull(TraducirAntesDeEnviar.queSeEnvia("hola", "   ", Version.TRADUCCION, "en"))
        assertNull(TraducirAntesDeEnviar.queSeEnvia("hola", null, Version.TRADUCCION, "en"))
        assertNull(TraducirAntesDeEnviar.queSeEnvia("hola", "hi", Version.TRADUCCION, null))
        assertNull(TraducirAntesDeEnviar.queSeEnvia("  ", "hi", Version.ORIGINAL, "en"))
    }

    private fun Eleccion(idioma: String?, motivo: Motivo) = TraducirAntesDeEnviar.Eleccion(idioma, motivo)
}
