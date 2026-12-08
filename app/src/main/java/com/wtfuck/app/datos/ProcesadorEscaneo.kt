package com.wtfuck.app.datos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import java.io.File

/**
 * Lo que el escaner hace con los pixeles: cargar la foto derecha, enderezar
 * la hoja, filtrarla y juntar las paginas en un PDF.
 *
 * Todo con el framework: `Matrix.setPolyToPoly` hace la correccion de
 * perspectiva y `PdfJpeg` el PDF. Sin ML Kit (exige Play Services) ni
 * OpenCV (decenas de megas para algo que cuatro esquinas resuelven). Lo que se
 * pierde es la deteccion automatica del borde: las esquinas las pone la persona.
 */
object ProcesadorEscaneo {

    enum class Filtro(val etiqueta: String) {
        COLOR("Color"),
        GRISES("Grises"),
        BN("Blanco y negro"),
    }

    /** Para dibujar la foto mientras se ajustan las esquinas. */
    const val LADO_PANTALLA = 1600

    /** La foto de la que se recorta cada pagina. */
    const val LADO_FUENTE = 3000

    /** Una A4 a 150 ppp: se lee bien impresa y diez paginas no pesan una fortuna. */
    const val LADO_PAGINA = 1754

    /** La foto, reducida a [ladoMax] y girada segun su EXIF, o null si no se pudo leer. */
    fun cargar(ctx: Context, foto: File, ladoMax: Int): Bitmap? {
        val op = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(foto.absolutePath, op)
        if (op.outWidth <= 0) return null
        var paso = 1
        while (maxOf(op.outWidth, op.outHeight) / (paso * 2) >= ladoMax) paso *= 2
        val b = BitmapFactory.decodeFile(foto.absolutePath, BitmapFactory.Options().apply { inSampleSize = paso })
            ?: return null
        return Media.girarSegunExif(ctx, Uri.fromFile(foto), b)
    }

    /**
     * La hoja enderezada: el contorno [esquinas] (normalizado, en el orden de
     * `Escaneo`) estirado a un rectangulo. Fondo blanco por si el contorno
     * se sale de la foto.
     */
    fun enderezar(foto: Bitmap, esquinas: List<Escaneo.P>, filtro: Filtro, ladoMax: Int): Bitmap {
        val px = esquinas.map { Escaneo.P(it.x * foto.width, it.y * foto.height) }
        val (w, h) = Escaneo.tamanoSalida(px, ladoMax)
        val origen = FloatArray(8).also { a -> px.forEachIndexed { i, p -> a[i * 2] = p.x; a[i * 2 + 1] = p.y } }
        val destino = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        val m = Matrix().apply { setPolyToPoly(origen, 0, destino, 0, 4) }
        val salida = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pintura = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = matrizDe(filtro)?.let { ColorMatrixColorFilter(it) }
        }
        Canvas(salida).apply {
            drawColor(Color.WHITE)
            drawBitmap(foto, m, pintura)
        }
        return salida
    }

    /**
     * Grises: sin color y algo mas de contraste. Blanco y negro: contraste
     * fuerte y un poco mas de luz, que quema el gris del papel a blanco y
     * deja la tinta negra; es lo que hace legible un papel mal iluminado.
     */
    private fun matrizDe(f: Filtro): ColorMatrix? {
        val (contraste, luz) = when (f) {
            Filtro.COLOR -> return null
            Filtro.GRISES -> 1.15f to 10f
            Filtro.BN -> 2.2f to 40f
        }
        val gris = ColorMatrix().apply { setSaturation(0f) }
        val t = (1 - contraste) * 128f + luz
        val c = ColorMatrix(
            floatArrayOf(
                contraste, 0f, 0f, 0f, t,
                0f, contraste, 0f, 0f, t,
                0f, 0f, contraste, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        return gris.apply { postConcat(c) }
    }

    /** JPEG 80: el texto se lee nitido y el papel no se llena de bloques. */
    private const val CALIDAD_JPEG = 80

    /**
     * Junta [paginas] paginas en un PDF A4 (ver `PdfJpeg`). Pide cada una de a
     * una y la suelta al terminarla: diez fotos enteras en memoria a la vez no
     * entran en cualquier telefono.
     */
    fun pdf(paginas: Int, destino: File, pagina: (Int) -> Bitmap) {
        destino.outputStream().buffered().use { out ->
            val pdf = PdfJpeg(out, paginas)
            for (i in 0 until paginas) {
                val b = pagina(i)
                val jpeg = java.io.ByteArrayOutputStream().use { o ->
                    b.compress(Bitmap.CompressFormat.JPEG, CALIDAD_JPEG, o)
                    o.toByteArray()
                }
                pdf.agregar(PdfJpeg.Pagina(jpeg, b.width, b.height))
                b.recycle()
            }
            pdf.terminar()
        }
    }
}
