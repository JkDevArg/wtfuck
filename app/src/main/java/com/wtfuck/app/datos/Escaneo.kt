package com.wtfuck.app.datos

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * La geometria del escaner de documentos, sin Android: que es un contorno
 * valido, de que tamano sale la pagina enderezada y como cae en una hoja A4.
 *
 * Las esquinas se guardan NORMALIZADAS (0..1 sobre la foto) y siempre en el
 * mismo orden: arriba-izquierda, arriba-derecha, abajo-derecha,
 * abajo-izquierda. Asi el mismo contorno sirve para la foto en pantalla, que
 * esta reducida, y para la foto entera al generar el PDF.
 */
object Escaneo {

    data class P(val x: Float, val y: Float)

    /** Un margen del 8 %: la hoja casi nunca llena la foto, pero suele estar cerca. */
    fun inicial(): List<P> = listOf(P(0.08f, 0.08f), P(0.92f, 0.08f), P(0.92f, 0.92f), P(0.08f, 0.92f))

    /**
     * Pone cuatro puntos en el orden de siempre.
     *
     * Arriba-izquierda es el de menor x+y y abajo-derecha el de mayor; de los
     * otros dos, arriba-derecha es el de mayor x-y. Vale para cualquier hoja
     * que no este girada mas de 45 grados, que es como se fotografia una hoja.
     */
    fun ordenar(pts: List<P>): List<P> {
        require(pts.size == 4)
        val ai = pts.minBy { it.x + it.y }
        val ad = pts.maxBy { it.x + it.y }
        val resto = pts.filter { it !== ai && it !== ad }.let { if (it.size == 2) it else pts - ai - ad }
        val ar = resto.maxBy { it.x - it.y }
        val ab = resto.first { it !== ar }
        return listOf(ai, ar, ad, ab)
    }

    /**
     * Si las cuatro esquinas, en orden, forman un cuadrilatero convexo.
     *
     * Es lo que se exige al arrastrar una esquina: un contorno cruzado o con
     * una esquina hundida no es una hoja, y enderezarlo da una imagen dada
     * vuelta o con un pico.
     */
    fun esConvexo(q: List<P>): Boolean {
        if (q.size != 4) return false
        var signo = 0
        for (i in 0 until 4) {
            val a = q[i]; val b = q[(i + 1) % 4]; val c = q[(i + 2) % 4]
            val cruz = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (cruz == 0f) return false
            val s = if (cruz > 0) 1 else -1
            if (signo == 0) signo = s else if (s != signo) return false
        }
        return true
    }

    /**
     * La esquina que se esta tocando, o -1. [radio] en las mismas unidades que
     * los puntos: quien llama lo pasa ya convertido a pixeles de pantalla.
     */
    fun cercana(q: List<P>, toque: P, radio: Float): Int {
        var mejor = -1
        var dist = radio
        q.forEachIndexed { i, p ->
            val d = hypot(p.x - toque.x, p.y - toque.y)
            if (d <= dist) { dist = d; mejor = i }
        }
        return mejor
    }

    /**
     * Ancho y alto de la pagina enderezada, en pixeles, para un contorno en
     * pixeles de la foto. Se toma el lado MAS largo de cada par: la hoja se
     * ve en perspectiva y el lado mas lejano sale mas corto de lo que es.
     * Se acota a [ladoMax] para que un PDF de diez hojas no pese cien megas.
     */
    fun tamanoSalida(q: List<P>, ladoMax: Int): Pair<Int, Int> {
        val (ai, ar, ad, ab) = q
        val ancho = maxOf(hypot(ar.x - ai.x, ar.y - ai.y), hypot(ad.x - ab.x, ad.y - ab.y))
        val alto = maxOf(hypot(ab.x - ai.x, ab.y - ai.y), hypot(ad.x - ar.x, ad.y - ar.y))
        val f = minOf(1f, ladoMax / maxOf(ancho, alto, 1f))
        return (ancho * f).roundToInt().coerceAtLeast(1) to (alto * f).roundToInt().coerceAtLeast(1)
    }

    /** Una hoja del PDF, en puntos (1/72"), y donde cae la imagen dentro. */
    data class Hoja(val ancho: Int, val alto: Int, val izq: Float, val arriba: Float, val der: Float, val abajo: Float)

    private const val A4_CORTO = 595
    private const val A4_LARGO = 842

    /**
     * La imagen en una A4, entera y centrada. La hoja se gira si la imagen es
     * apaisada: un recibo largo y un cuadro de Excel no caben igual.
     */
    fun hojaA4(anchoImg: Int, altoImg: Int): Hoja {
        val apaisada = anchoImg > altoImg
        val w = if (apaisada) A4_LARGO else A4_CORTO
        val h = if (apaisada) A4_CORTO else A4_LARGO
        val f = minOf(w.toFloat() / anchoImg, h.toFloat() / altoImg)
        val iw = anchoImg * f
        val ih = altoImg * f
        val x = (w - iw) / 2
        val y = (h - ih) / 2
        return Hoja(w, h, x, y, x + iw, y + ih)
    }

    /** "Escaneo 2026-12-07 21.55.pdf": sin dos puntos, que algunos sistemas no aceptan. */
    fun nombrePdf(cuando: LocalDateTime): String =
        "Escaneo " + cuando.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm")) + ".pdf"
}
