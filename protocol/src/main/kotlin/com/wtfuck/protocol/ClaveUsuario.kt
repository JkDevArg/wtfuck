package com.wtfuck.protocol

import kotlinx.serialization.Serializable

/**
 * Clave de usuario: un filtro contra el spam para el PRIMER contacto.
 *
 * Inspirada en la de WhatsApp (diciembre de 2026). Es opcional: quien la
 * activa sigue siendo encontrable por su @usuario, pero quien todavia no
 * tiene un chat directo con el necesita la clave para abrirlo. La clave se
 * reparte aparte, por el canal que uno quiera, igual que se reparte el numero
 * de telefono.
 *
 * ## Que NO es
 *
 *  - **No es una contrasena de la cuenta.** No protege nada de la cuenta y no
 *    sirve para entrar; por eso es corta. Lo que la hace resistente a probar
 *    combinaciones es el limite de intentos fallidos del servidor (por quien
 *    intenta y por destino, con rafaga y cupo diario), no su largo.
 *  - **No reemplaza los ajustes de privacidad.** Se mira DESPUES de ellos: si
 *    "quien me puede escribir" o un bloqueo ya cierran la puerta, la respuesta
 *    es la de siempre y la clave ni se menciona. Ver `Repo.crearDirecta`.
 *
 * ## Lo que guarda el servidor
 *
 * Solo un hash Argon2id con su sal, nunca la clave. Es un dato de CONTROL, no
 * contenido: el buzon tonto no se toca. La consecuencia visible es que la app
 * no puede mostrarte tu clave despues: si la olvidas, pones otra.
 */

/** GET: si la tengo activa. PUT: activarla o cambiarla. DELETE: quitarla. */
const val RUTA_CLAVE_USUARIO = "/v1/perfil/clave-usuario"

@Serializable
data class ClaveUsuarioEstado(val activa: Boolean)

@Serializable
data class ClaveUsuarioReq(val clave: String)

object ClaveUsuario {

    const val MIN = 4
    const val MAX = 6

    /**
     * Letras y numeros sin los que se confunden al dictarlos o copiarlos: sin
     * I (con el 1), sin O (con el 0) y sin U (con la V). Mismo criterio que
     * WhatsApp y que el alfabeto de Crockford.
     */
    const val ALFABETO = "0123456789ABCDEFGHJKLMNPQRSTVWXYZ"

    /**
     * El `codigo` de [ErrorResp] cuando hace falta la clave y no vino.
     *
     * Un codigo de texto y no solo el HTTP: un 403 lo da tambien "no acepta
     * mensajes de desconocidos", y el cliente tiene que saber cual de los dos
     * es para ofrecer el dialogo en vez de un portazo.
     */
    const val ERROR_REQUERIDA = "clave_requerida"

    /** El `codigo` cuando la clave vino y no es. */
    const val ERROR_INCORRECTA = "clave_incorrecta"

    /**
     * La forma canonica para GUARDARLA: sin espacios ni guiones alrededor, en
     * mayusculas. Devuelve null si no cumple el formato.
     *
     * Aqui NO se corrigen la O ni la I: al crearla, cambiarle letras a alguien
     * sin decirselo es peor que pedirle que elija otra.
     */
    fun paraGuardar(cruda: String): String? {
        val c = limpiar(cruda)
        return c.takeIf { esValida(it) }
    }

    /**
     * La forma canonica para COMPARAR lo que escribio quien intenta.
     *
     * Aqui si se corrige: como una clave nunca lleva O ni I, quien las teclea
     * quiso decir 0 y 1. Corregirlo no regala nada a un atacante -no amplia
     * lo que acierta, solo junta escrituras de la misma clave- y le ahorra un
     * intento fallido a quien copio a mano.
     *
     * Devuelve null si ni asi tiene el formato: una clave asi no puede ser la
     * de nadie, y el servidor no gasta un Argon2 en compararla.
     */
    fun paraComparar(cruda: String): String? {
        val c = limpiar(cruda).replace('O', '0').replace('I', '1')
        return c.takeIf { esValida(it) }
    }

    fun esValida(c: String): Boolean = c.length in MIN..MAX && c.all { it in ALFABETO }

    /**
     * Que le falta a lo que se esta escribiendo, para decirlo ANTES de enviar.
     * null = esta bien. Lleva tildes porque es texto de pantalla, no del
     * servidor.
     */
    fun problema(cruda: String): String? {
        val c = limpiar(cruda)
        return when {
            c.length < MIN -> "Usa al menos $MIN caracteres."
            c.length > MAX -> "Usa como máximo $MAX caracteres."
            c.any { it == 'I' || it == 'O' || it == 'U' } -> "Sin I, O ni U: se confunden con 1, 0 y V."
            c.any { it !in ALFABETO } -> "Solo letras y números."
            else -> null
        }
    }

    /** Se quitan espacios y guiones: es como se dicta o se copia ("AB-12"). */
    private fun limpiar(s: String): String =
        s.filterNot { it.isWhitespace() || it == '-' }.uppercase()
}
