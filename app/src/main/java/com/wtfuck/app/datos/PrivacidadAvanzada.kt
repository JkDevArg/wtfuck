package com.wtfuck.app.datos

/**
 * Privacidad avanzada de un chat: una bandera que vale para TODOS en ese chat.
 *
 * Con ella activada, nadie puede:
 *  - **exportar la conversacion** a texto plano;
 *  - **capturar ni grabar la pantalla** mientras el chat esta abierto
 *    (`FLAG_SECURE`; en "recientes" la ventana sale en negro).
 *
 * ## Por que viaja cifrada y no en el servidor
 *
 * Que un chat la tenga no es asunto del servidor. Va como un campo de
 * `Carga.Texto` en un mensaje normal, y el `cuerpo` lo cuenta en palabras:
 * un cliente viejo o la web muestran ese texto y nada mas. **La web no la
 * respeta**, y una persona con un cliente modificado o con otro telefono
 * apuntando a la pantalla tampoco: es una cortesia entre clientes de esta
 * app, no un candado. Asi se dice en la pantalla del ajuste.
 *
 * ## Quien la cambia
 *
 * Cualquiera del chat, como en WhatsApp por defecto. En un grupo el telefono
 * no sabe el rol de quien escribe (los permisos los resuelve el servidor, y
 * esto no pasa por el), asi que exigir "solo admins" seria una regla que el
 * receptor no puede comprobar. Cada cambio deja una linea con su autor.
 *
 * ## Dos cambios cruzados
 *
 * Si dos personas la tocan a la vez, cada telefono recibe los dos en orden
 * distinto. Gana el de hora de envio mayor y, a igual hora, el de id mayor:
 * asi todos los telefonos terminan en el mismo estado, lleguen como lleguen.
 *
 * Lo que no cubre: quien entra a un grupo despues no recibe los mensajes de
 * antes, y por lo tanto tampoco la bandera, hasta el proximo cambio.
 */
object PrivacidadAvanzada {

    /** La marca de un cambio: su hora de envio y su id, para desempatar. */
    data class Marca(val en: Long, val id: String) {
        /** Si esta marca va DESPUES de [otra]: hora mayor o, si empatan, id mayor. */
        fun despuesDe(otra: Marca?): Boolean =
            otra == null || en > otra.en || (en == otra.en && id > otra.id)

        /** Como se guarda en la base: `hora|id`. */
        fun codificar(): String = "$en|$id"

        companion object {
            /** Lo contrario de [codificar]; `null` si no hay marca o esta rota. */
            fun leer(s: String): Marca? {
                val i = s.indexOf('|')
                if (i <= 0) return null
                val en = s.substring(0, i).toLongOrNull() ?: return null
                return Marca(en, s.substring(i + 1))
            }
        }
    }

    /**
     * Lo que ven un cliente viejo y la web: el cambio contado en palabras,
     * porque para ellos es un mensaje de texto mas.
     */
    fun cuerpoParaOtros(activar: Boolean): String =
        if (activar) {
            "Activé la privacidad avanzada de este chat: no se puede exportar ni capturar la pantalla. " +
                "Si no lo ves aplicado, actualiza la app."
        } else {
            "Desactivé la privacidad avanzada de este chat."
        }

    /** La linea de sistema en el telefono de quien lo cambio. */
    fun lineaMia(activar: Boolean): String =
        if (activar) "Activaste la privacidad avanzada: nadie puede exportar este chat ni capturar la pantalla."
        else "Desactivaste la privacidad avanzada."

    /** La linea de sistema en el telefono de los demas. */
    fun lineaDe(autor: String, activar: Boolean): String =
        if (activar) "@$autor activó la privacidad avanzada: nadie puede exportar este chat ni capturar la pantalla."
        else "@$autor desactivó la privacidad avanzada."

    /** Lo que se le dice a quien intenta exportar con la bandera puesta. */
    const val NO_EXPORTA = "Este chat tiene la privacidad avanzada activada: no se puede exportar."
}
