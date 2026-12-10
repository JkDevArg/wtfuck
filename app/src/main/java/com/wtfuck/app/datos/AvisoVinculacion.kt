package com.wtfuck.app.datos

/**
 * Avisos alrededor de vincular un navegador u otro aparato.
 *
 * ## El engaño que cubren
 *
 * Aquí el código se genera en el teléfono principal y se escribe en el aparato
 * nuevo, así que no existe la estafa de "aprueba este QR" (ver la doc de
 * `DispositivosPantalla`). Lo que queda es la versión de siempre del robo de
 * cuentas: alguien convence a la persona de generar el código y PASÁRSELO
 * ("soy de soporte", "es para verificar tu cuenta", "mándame captura"). Con
 * ese código, el estafador vincula SU navegador y lee todo lo que llegue.
 *
 * Por eso hay tres puntos:
 *
 * 1. **Antes de generar**: se pregunta si el aparato es tuyo y lo tienes
 *    delante. Corta el guion justo cuando el estafador lo necesita.
 * 2. **En el código**: se repite que no se pasa a nadie.
 * 3. **Después**: los demás aparatos reciben una notificación con el nombre
 *    del aparato nuevo. Si no fuiste tú, la ves y lo revocas.
 */
object AvisoVinculacion {

    const val TITULO_ANTES = "¿Vas a vincular un aparato tuyo?"

    const val TEXTO_ANTES =
        "Genera un código solo para un navegador o teléfono tuyo que tengas delante. " +
            "Con ese código, quien lo escriba ve todos tus mensajes desde ahora."

    const val ALERTA_ANTES =
        "Si alguien te lo pidió por chat o por llamada, es para robarte la cuenta. " +
            "wtfuck no te pide códigos nunca, ni para verificar nada."

    const val EN_EL_CODIGO = "No se lo pases a nadie: ni por chat, ni en una captura, ni a \"soporte\"."

    const val TITULO_DESPUES = "Se vinculó un aparato nuevo a tu cuenta"

    /** El texto de la notificación. */
    fun textoDespues(etiqueta: String): String {
        val e = etiquetaSegura(etiqueta)
        val quien = if (e.isEmpty()) "Un aparato nuevo" else "«$e»"
        return "$quien ya puede leer tus mensajes nuevos. Si no fuiste tú, revócalo ahora en Dispositivos."
    }

    /**
     * El nombre del aparato lo escribe quien lo vincula, o sea, posiblemente
     * el atacante. Va a una notificación: sin saltos de línea ni caracteres de
     * control (que podrían fingir una segunda línea "oficial") y corto.
     */
    fun etiquetaSegura(s: String): String =
        s.filterNot { Character.getType(it) == Character.FORMAT.toInt() }
            // Un salto de linea separa dos palabras: se vuelve espacio, no se pega.
            .map { if (it.isISOControl()) ' ' else it }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(40)
}
