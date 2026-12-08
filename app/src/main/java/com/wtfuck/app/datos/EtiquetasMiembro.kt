package com.wtfuck.app.datos

/**
 * Etiquetas de miembro: lo que cada persona dice de sí misma en un grupo
 * ("Mamá de Lucas", "Diseño", "Tesorero"). Se ve junto a su nombre.
 *
 * ## Cómo viaja, y lo que eso implica
 *
 * Cifrada, pegada a cada mensaje que la persona manda en el grupo
 * (`Carga.Texto.etiquetaMiembro` y su par en el adjunto). No hay ruta en el
 * servidor ni mensaje de aviso. Por eso:
 *  - los demás la ven **desde mi próximo mensaje**: así lo dice la pantalla;
 *  - quien entra al grupo después la aprende igual, del siguiente mensaje;
 *  - la web y las versiones viejas no la ven, y no ven nada raro.
 *
 * ## La pone cada uno, no los admins
 *
 * Cada mensaje trae la etiqueta de QUIEN lo escribió, así que nadie puede
 * ponerle una a otro. Lo que llega lo escribió otra persona: se limpia.
 */
object EtiquetasMiembro {

    const val MAX = 30

    /**
     * La etiqueta lista para guardar o mostrar: sin saltos ni caracteres de
     * control, espacios colapsados, hasta [MAX] caracteres (contados por
     * código, para no partir un emoji). `null` sigue siendo `null`: "no la
     * toco" no es lo mismo que "la quité" (`""`).
     */
    fun limpiar(s: String?, max: Int = MAX): String? {
        if (s == null) return null
        val sinControl = buildString {
            s.codePoints().forEach { c ->
                val tipo = Character.getType(c)
                val control = tipo == Character.CONTROL.toInt() || tipo == Character.FORMAT.toInt() ||
                    tipo == Character.LINE_SEPARATOR.toInt() || tipo == Character.PARAGRAPH_SEPARATOR.toInt()
                // Los de formato fuera, salvo el ZWJ, que une los emojis compuestos.
                if (!control || c == 0x200D) appendCodePoint(c) else append(' ')
            }
        }
        val colapsada = sinControl.trim().replace(Regex("\\s+"), " ")
        val n = colapsada.codePointCount(0, colapsada.length)
        return if (n <= max) colapsada
        else colapsada.substring(0, colapsada.offsetByCodePoints(0, max)).trimEnd()
    }

    /**
     * Si una etiqueta que llega con un mensaje de hora [llega] reemplaza a la
     * guardada (de hora [desde], o ninguna). Un mensaje viejo —un reintento,
     * uno que estuvo esperando en el buzón— no pisa una más nueva.
     */
    fun reemplaza(desde: Long?, llega: Long): Boolean = desde == null || llega >= desde

    /** Cómo se dibuja junto al nombre. */
    fun conNombre(nombre: String, etiqueta: String): String =
        if (etiqueta.isBlank()) nombre else "$nombre · $etiqueta"
}
