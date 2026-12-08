package com.wtfuck.app.datos

import java.io.OutputStream

/**
 * Un PDF cuyas paginas son una imagen JPEG cada una: lo que produce un escaner.
 *
 * Por que no `android.graphics.pdf.PdfDocument`: guarda los bitmaps sin
 * perdida (Flate), y una foto de un papel pesa asi varios megas por pagina;
 * con JPEG dentro del PDF (DCTDecode) la misma pagina pesa unos cientos de KB.
 * El formato para esto es chico y fijo -catalogo, paginas, imagen, contenido
 * y la tabla de desplazamientos-, asi que se escribe aqui y se prueba en JVM.
 *
 * Se escribe pagina por pagina: quien llama entrega un JPEG por vez y nunca
 * hay mas de uno en memoria.
 */
class PdfJpeg(private val salida: OutputStream, private val paginas: Int) {

    /** Una pagina: el JPEG y sus medidas en pixeles. */
    class Pagina(val jpeg: ByteArray, val ancho: Int, val alto: Int)

    private var pos = 0L
    private val desplazamientos = LongArray(2 + paginas * 3)
    private var escritas = 0

    init {
        require(paginas > 0)
        escribir("%PDF-1.4\n%âãÏÓ\n")
        objeto(1, "<< /Type /Catalog /Pages 2 0 R >>")
        val hijos = (0 until paginas).joinToString(" ") { "${idPagina(it)} 0 R" }
        objeto(2, "<< /Type /Pages /Kids [$hijos] /Count $paginas >>")
    }

    private fun idPagina(i: Int) = 3 + i * 3
    private fun idImagen(i: Int) = 4 + i * 3
    private fun idContenido(i: Int) = 5 + i * 3

    private fun escribir(s: String) = escribir(s.toByteArray(Charsets.ISO_8859_1))

    private fun escribir(b: ByteArray) {
        salida.write(b)
        pos += b.size
    }

    private fun objeto(id: Int, cuerpo: String) {
        desplazamientos[id - 1] = pos
        escribir("$id 0 obj\n$cuerpo\nendobj\n")
    }

    private fun flujo(id: Int, diccionario: String, datos: ByteArray) {
        desplazamientos[id - 1] = pos
        escribir("$id 0 obj\n<< $diccionario /Length ${datos.size} >>\nstream\n")
        escribir(datos)
        escribir("\nendstream\nendobj\n")
    }

    /** Agrega la siguiente pagina, en una A4 (ver `Escaneo.hojaA4`). */
    fun agregar(p: Pagina) {
        check(escritas < paginas) { "Ya se escribieron las $paginas paginas." }
        val i = escritas
        val hoja = Escaneo.hojaA4(p.ancho, p.alto)
        objeto(
            idPagina(i),
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${hoja.ancho} ${hoja.alto}] " +
                "/Resources << /XObject << /Im0 ${idImagen(i)} 0 R >> >> /Contents ${idContenido(i)} 0 R >>",
        )
        flujo(
            idImagen(i),
            "/Type /XObject /Subtype /Image /Width ${p.ancho} /Height ${p.alto} " +
                "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode",
            p.jpeg,
        )
        // El PDF cuenta y desde abajo; la hoja, desde arriba.
        val w = hoja.der - hoja.izq
        val h = hoja.abajo - hoja.arriba
        val y = hoja.alto - hoja.abajo
        val dibujo = "q ${n(w)} 0 0 ${n(h)} ${n(hoja.izq)} ${n(y)} cm /Im0 Do Q"
        flujo(idContenido(i), "", dibujo.toByteArray(Charsets.ISO_8859_1))
        escritas++
    }

    /** Cierra el PDF: la tabla de desplazamientos y el pie. No cierra el flujo. */
    fun terminar() {
        check(escritas == paginas) { "Faltan paginas: ${paginas - escritas}." }
        val inicioXref = pos
        val sb = StringBuilder()
        sb.append("xref\n0 ${desplazamientos.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        desplazamientos.forEach { sb.append(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", it)) }
        sb.append("trailer\n<< /Size ${desplazamientos.size + 1} /Root 1 0 R >>\n")
        sb.append("startxref\n$inicioXref\n%%EOF\n")
        escribir(sb.toString())
        salida.flush()
    }

    private fun n(f: Float): String = String.format(java.util.Locale.ROOT, "%.2f", f)
}
