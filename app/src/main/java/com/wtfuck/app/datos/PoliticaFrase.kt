package com.wtfuck.app.datos

import android.security.keystore.KeyPermanentlyInvalidatedException
import javax.crypto.AEADBadTagException

/**
 * Que hacer cuando la frase de SQLCipher guardada no se puede abrir.
 *
 * ## Lo que estaba mal
 *
 * `ClaveBase.obtener` trataba CUALQUIER fallo al abrir la frase como "la
 * clave del Keystore ya no sirve": tiraba la clave, generaba otra frase y
 * seguia. Pero el Keystore tambien falla de forma pasajera -un arranque en
 * frio con el demonio todavia levantandose, un error de binder, el sistema
 * ahogado-, y en ese caso la clave estaba bien.
 *
 * Y "la base vieja queda ilegible" se quedaba corto: con la frase nueva,
 * SQLCipher no reconoce el archivo y su `DefaultDatabaseErrorHandler` **lo
 * borra**. Un tropiezo de medio segundo del Keystore se llevaba el historial
 * entero, que en esta app solo existe en el telefono.
 *
 * ## La regla
 *
 * Empezar de nuevo SOLO cuando lo guardado es irrecuperable de verdad:
 * - la clave fue invalidada por el sistema (`KeyPermanentlyInvalidatedException`);
 * - la clave ya no esta en el almacen (`CajaFuerte.ClavePerdida`);
 * - la clave esta pero no corresponde a lo guardado (`AEADBadTagException`);
 * - lo guardado no tiene forma (`CajaFuerte.FormatoInvalido`).
 *
 * Cualquier otra cosa es pasajera: se reintenta, y si no abre, **la app no
 * arranca esta vez** pero no toca nada. Un cierre en un arranque se olvida;
 * un historial borrado no vuelve.
 *
 * ## Por que hay un tope
 *
 * Sin tope, un Keystore roto de una forma que no esta en la lista dejaria la
 * app cerrandose en cada arranque para siempre, que es exactamente lo que
 * `ClaveBase` vino a evitar. Tras [MAX_ARRANQUES_FALLIDOS] arranques seguidos
 * sin poder abrir, ya no parece pasajero y se empieza de nuevo como antes.
 */
object PoliticaFrase {

    /** Intentos dentro de un mismo arranque, con su espera previa. */
    val ESPERAS_MS = listOf(0L, 150L, 400L)

    const val MAX_ARRANQUES_FALLIDOS = 3

    enum class Fallo { DEFINITIVO, PASAJERO }

    enum class Decision {
        /** Tirar la clave y empezar con una frase nueva. Se pierde el historial. */
        EMPEZAR_DE_NUEVO,

        /** No tocar nada y no arrancar esta vez. */
        NO_ARRANCAR,
    }

    fun clasificar(t: Throwable): Fallo {
        var actual: Throwable? = t
        val vistos = HashSet<Throwable>()
        while (actual != null && vistos.add(actual)) {
            if (esDefinitivo(actual)) return Fallo.DEFINITIVO
            actual = actual.cause
        }
        return Fallo.PASAJERO
    }

    /**
     * @param arranquesFallidos arranques seguidos que ya terminaron sin poder
     *   abrir, SIN contar este.
     */
    fun decidir(fallo: Fallo, arranquesFallidos: Int): Decision = when {
        fallo == Fallo.DEFINITIVO -> Decision.EMPEZAR_DE_NUEVO
        arranquesFallidos + 1 >= MAX_ARRANQUES_FALLIDOS -> Decision.EMPEZAR_DE_NUEVO
        else -> Decision.NO_ARRANCAR
    }

    private fun esDefinitivo(t: Throwable): Boolean =
        t is AEADBadTagException ||
            t is CajaFuerte.ClavePerdida ||
            t is CajaFuerte.FormatoInvalido ||
            t is KeyPermanentlyInvalidatedException
}
