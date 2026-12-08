package com.wtfuck.app.datos

import java.util.Locale

/**
 * "Traducir antes de enviar": lo que escribi, pasado a otro idioma **en el
 * telefono**, mirado y corregido antes de mandarlo.
 *
 * ## Las reglas que no se negocian
 *
 *  - **Nada sale a internet.** Igual que al traducir lo recibido -ver
 *    `Traductor`-: mandar el borrador a un traductor en linea es entregarle el
 *    mensaje antes de cifrarlo. Si el telefono no puede, se dice y punto.
 *  - **Nada se envia sin que la persona lo confirme.** La traduccion es una
 *    propuesta editable; el original sigue a un toque.
 *  - **La descarga de un idioma es del sistema**, no de esta app: se dice
 *    donde bajarlo, como ya se hace con lo recibido.
 *
 * ## Lo que hay aqui
 *
 * Solo logica pura, con pruebas: que idioma se propone en cada chat, que
 * partes del texto no se tocan (enlaces, menciones, codigo) y que texto se
 * manda al final. La hoja esta en `ui/TraducirAntesDeEnviarHoja.kt`.
 */
object TraducirAntesDeEnviar {

    // ------------------------------------------------------------------
    //  Memoria por chat
    // ------------------------------------------------------------------
    //
    // Va en `ajuste_local`, dentro de la base cifrada, y no en las prefs:
    // "con esta persona hablo en ingles" es un dato sobre la persona, de la
    // misma clase que el tono de piel. Ver `AjusteLocalEnt`.

    /** El idioma al que traduzco lo que escribo en ese chat. */
    fun claveIdioma(conversacionId: String) = "traducir_envio:$conversacionId"

    /**
     * El idioma en que me escribe la otra persona, segun el detector del
     * telefono, la ultima vez que traduje algo suyo. Solo en directas: en un
     * grupo cada uno escribe en lo suyo y "el idioma del chat" no existe.
     */
    fun claveVisto(conversacionId: String) = "idioma_visto:$conversacionId"

    /** Lo guardado, limpio: vacio o basura = no hay nada recordado. */
    fun leerIdioma(guardado: String?): String? =
        guardado?.trim()?.takeIf { it.isNotEmpty() && Locale.forLanguageTag(it).language.isNotEmpty() }

    // ------------------------------------------------------------------
    //  Que idioma se propone
    // ------------------------------------------------------------------

    /** Mismo idioma = mismo subtag de idioma: "en-US" y "en" son ingles los dos. */
    fun mismoIdioma(a: String, b: String): Boolean {
        val x = Locale.forLanguageTag(a).language
        return x.isNotEmpty() && x == Locale.forLanguageTag(b).language
    }

    /**
     * El idioma de lo que escribi: lo que dijo el detector o, si no supo -un
     * "ok", un "jaja"-, el del telefono. Se muestra en la hoja ("Desde:
     * español"), asi que si es una suposicion, al menos esta a la vista.
     */
    fun origenDeLoEscrito(detectado: String?, delTelefono: String): String =
        leerIdioma(detectado) ?: delTelefono

    enum class Motivo {
        /** Lo elegi yo antes, en este chat. */
        RECORDADO,
        /** No elegi nada, pero la otra persona me escribe en ese idioma. */
        SUGERIDO,
        /** Lo que escribi ya esta en el idioma recordado: no hay nada que traducir. */
        YA_ESTA,
        /** Nada que proponer: la persona elige. */
        NINGUNO,
    }

    data class Eleccion(val idioma: String?, val motivo: Motivo)

    /**
     * Que idioma se propone al abrir la hoja.
     *
     * Por orden: lo que elegi en este chat; si no, el idioma en que me escribe
     * la otra persona (solo si el telefono lo detecto al traducir sus
     * mensajes: no se adivina a partir del nombre ni del pais); si no, nada.
     * Solo se propone un idioma al que el telefono sepa traducir desde
     * `origen` -este o no descargado: si falta, la hoja lo dice-. Lo que no esta
     * en la lista no se propone: seria prometer algo que este aparato no hace.
     */
    fun elegir(
        recordado: String?,
        visto: String?,
        origen: String,
        destinos: List<IdiomaDestino>,
    ): Eleccion {
        val r = leerIdioma(recordado)
        if (r != null) {
            if (mismoIdioma(r, origen)) return Eleccion(r, Motivo.YA_ESTA)
            enLista(r, destinos)?.let { return Eleccion(it, Motivo.RECORDADO) }
        }
        val v = leerIdioma(visto)
        if (v != null && !mismoIdioma(v, origen)) {
            enLista(v, destinos)?.let { return Eleccion(it, Motivo.SUGERIDO) }
        }
        return Eleccion(null, Motivo.NINGUNO)
    }

    /** La entrada de la lista para `tag`: la exacta si esta; si no, la del mismo idioma. */
    private fun enLista(tag: String, destinos: List<IdiomaDestino>): String? =
        (destinos.firstOrNull { it.tag.equals(tag, ignoreCase = true) }
            ?: destinos.firstOrNull { mismoIdioma(it.tag, tag) })?.tag

    /**
     * La fila de idiomas de la hoja: sin el idioma de origen (traducir al
     * mismo idioma no es traducir), el elegido primero -para que no haya que
     * buscarlo-, luego los que ya estan en el telefono y al final los que
     * habria que descargar. Dentro de cada grupo, por nombre en español.
     */
    fun ordenarDestinos(destinos: List<IdiomaDestino>, origen: String, elegido: String?): List<IdiomaDestino> =
        destinos
            .filterNot { mismoIdioma(it.tag, origen) }
            .distinctBy { it.tag.lowercase() }
            .sortedWith(
                compareBy<IdiomaDestino>(
                    { !(elegido != null && it.tag.equals(elegido, ignoreCase = true)) },
                    { !it.listo },
                    { nombreIdioma(it.tag).lowercase() },
                ),
            )

    /** "inglés", "portugués (Brasil)": en español, que es el idioma de la app. */
    fun nombreIdioma(tag: String): String {
        val l = Locale.forLanguageTag(tag)
        val es = Locale.forLanguageTag("es")
        val base = l.getDisplayLanguage(es).ifBlank { tag }
        val region = l.getDisplayCountry(es)
        return if (region.isBlank()) base else "$base ($region)"
    }

    // ------------------------------------------------------------------
    //  Lo que no se traduce
    // ------------------------------------------------------------------

    /** Un pedazo del texto, y si se le puede pasar al traductor. */
    data class Trozo(val texto: String, val traducible: Boolean)

    /** `@usuario`: la misma forma que el contrato, sin importar mayusculas al escribir. */
    private val MENCION = Regex("(?<![A-Za-z0-9_])@[A-Za-z0-9_]{3,24}(?![A-Za-z0-9_])")

    /** `` `codigo` ``: en una linea, como lo entiende `Formato`. */
    private val CODIGO = Regex("`[^`\\n]+`")

    /**
     * El texto partido en lo que se puede traducir y lo que no.
     *
     * No se traducen: los **enlaces** (la vista previa se arma con el texto
     * final y tiene que seguir encontrando la URL; y una URL "traducida" ya no
     * lleva a ningun lado), las **menciones** (el servidor avisa por el
     * `@usuario` exacto: `@tatiana` traducido no le llega a Tatiana) y el
     * **codigo** entre comillas invertidas (es para pegar codigo). Los saltos
     * de linea tambien quedan fuera, para conservar los parrafos tal cual.
     */
    fun trozos(texto: String): List<Trozo> {
        val fijos = mutableListOf<IntRange>()
        VistaPreviaHtml.enlacesEn(texto).forEach { fijos += it.first }
        CODIGO.findAll(texto).forEach { m -> if (fijos.none { it.solapa(m.range) }) fijos += m.range }
        MENCION.findAll(texto).forEach { m -> if (fijos.none { it.solapa(m.range) }) fijos += m.range }
        texto.forEachIndexed { i, c -> if (c == '\n' && fijos.none { i in it }) fijos += i..i }
        fijos.sortBy { it.first }

        val out = mutableListOf<Trozo>()
        var i = 0
        for (r in fijos) {
            if (r.first > i) out += Trozo(texto.substring(i, r.first), true)
            out += Trozo(texto.substring(r.first, r.last + 1), false)
            i = r.last + 1
        }
        if (i < texto.length) out += Trozo(texto.substring(i), true)
        return out
    }

    private fun IntRange.solapa(o: IntRange) = first <= o.last && o.first <= last

    /** Si hay algo que traducir: letras. Un emoji o un "!!!" se quedan como estan. */
    fun hayQueTraducir(texto: String): Boolean = texto.any { it.isLetter() }

    /**
     * Si la traduccion conserva intacto todo lo que no se debia tocar: cada
     * enlace, mencion y bloque de codigo, al menos tantas veces como en el
     * original, y los mismos saltos de linea.
     */
    fun conservaLoFijo(original: String, traducido: String): Boolean {
        val fijos = trozos(original).filter { !it.traducible && it.texto != "\n" }
        val veces = fijos.groupingBy { it.texto }.eachCount()
        for ((t, n) in veces) {
            if (traducido.ocurrencias(t) < n) return false
        }
        return traducido.count { it == '\n' } == original.count { it == '\n' }
    }

    private fun String.ocurrencias(t: String): Int {
        var n = 0
        var i = indexOf(t)
        while (i >= 0) { n++; i = indexOf(t, i + t.length) }
        return n
    }

    /**
     * La traduccion, cuidando lo fijo.
     *
     * Primero el texto entero, que es lo que mejor traduce (el traductor ve la
     * frase completa). Si en el camino rompio un enlace, una mencion, el codigo
     * o los parrafos, se vuelve a hacer por trozos: peor redactado quiza, pero
     * con lo fijo intacto, y la persona lo puede corregir en la vista previa.
     * `traducir` es el traductor del telefono; aqui se recibe como funcion para
     * poder probar la regla sin telefono.
     */
    suspend fun traducirCuidando(texto: String, traducir: suspend (String) -> String): String {
        val partes = trozos(texto)
        if (partes.none { it.traducible && hayQueTraducir(it.texto) }) return texto
        val entero = traducir(texto)
        if (conservaLoFijo(texto, entero)) return entero
        val sb = StringBuilder()
        for (p in partes) {
            if (!p.traducible || !hayQueTraducir(p.texto)) {
                sb.append(p.texto)
                continue
            }
            // El traductor se come los espacios de los bordes, y son los que
            // separan este pedazo del enlace o la mencion de al lado.
            val antes = p.texto.takeWhile { it.isWhitespace() }
            val despues = p.texto.takeLastWhile { it.isWhitespace() }
            val centro = p.texto.trim()
            sb.append(antes).append(traducir(centro).trim()).append(despues)
        }
        return sb.toString()
    }

    /**
     * Si el formato (`*negrita*`, `_cursiva_`...) no sobrevivio igual. El
     * traductor no sabe que un asterisco es negrita; no se intenta arreglarlo
     * a ciegas, se avisa para que la persona lo mire en la vista previa.
     */
    fun formatoCambio(original: String, traducido: String): Boolean {
        if (!Formato.tieneMarcas(original) && !Formato.tieneMarcas(traducido)) return false
        fun estilos(t: String) = Formato.tramos(t).flatMap { it.estilos }.toSet()
        return estilos(original) != estilos(traducido)
    }

    // ------------------------------------------------------------------
    //  Que se envia
    // ------------------------------------------------------------------

    enum class Version { ORIGINAL, TRADUCCION }

    /**
     * Lo que sale al final, y que idioma recordar para este chat.
     *
     * @property recordar null = no tocar lo recordado. Mandar el original una
     *   vez no borra la costumbre: un "jaja" en español no significa que ya no
     *   se hable en ingles con esa persona.
     */
    data class Envio(val texto: String, val recordar: String?)

    /**
     * Null = no hay nada que enviar (la traduccion quedo vacia, o no hubo
     * traduccion): el boton no deberia estar activo, y si lo esta, no se manda
     * un mensaje vacio.
     */
    fun queSeEnvia(original: String, traduccion: String?, version: Version, idioma: String?): Envio? =
        when (version) {
            Version.ORIGINAL -> original.takeIf { it.isNotBlank() }?.let { Envio(it, null) }
            Version.TRADUCCION -> {
                val t = traduccion?.takeIf { it.isNotBlank() }
                val i = leerIdioma(idioma)
                if (t == null || i == null) null else Envio(t, i)
            }
        }
}
