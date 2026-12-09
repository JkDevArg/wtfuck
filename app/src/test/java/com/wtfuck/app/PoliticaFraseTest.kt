package com.wtfuck.app

import com.wtfuck.app.datos.CajaFuerte
import com.wtfuck.app.datos.PoliticaFrase
import com.wtfuck.app.datos.PoliticaFrase.Decision
import com.wtfuck.app.datos.PoliticaFrase.Fallo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.AEADBadTagException

/**
 * Cuando la frase de SQLCipher no abre, borrar el historial solo si de verdad
 * no hay vuelta atras. Ver `PoliticaFrase` y `ClaveBase.obtener`.
 */
class PoliticaFraseTest {

    // ------------------------------------------------------------ clasificar

    @Test
    fun `la clave no corresponde a lo guardado es definitivo`() {
        assertEquals(Fallo.DEFINITIVO, PoliticaFrase.clasificar(AEADBadTagException("tag")))
    }

    @Test
    fun `la clave ya no esta en el almacen es definitivo`() {
        assertEquals(Fallo.DEFINITIVO, PoliticaFrase.clasificar(CajaFuerte.ClavePerdida("wtfuck_db_v1")))
    }

    @Test
    fun `lo guardado sin forma es definitivo`() {
        assertEquals(Fallo.DEFINITIVO, PoliticaFrase.clasificar(CajaFuerte.FormatoInvalido()))
    }

    @Test
    fun `el almacen que no contesta es pasajero`() {
        // Lo que se ve en un arranque en frio: el Keystore todavia no esta.
        assertEquals(Fallo.PASAJERO, PoliticaFrase.clasificar(KeyStoreException("keystore2 no responde")))
        assertEquals(Fallo.PASAJERO, PoliticaFrase.clasificar(ProviderException("System error")))
        assertEquals(Fallo.PASAJERO, PoliticaFrase.clasificar(InvalidKeyException("binder")))
        assertEquals(Fallo.PASAJERO, PoliticaFrase.clasificar(IllegalStateException("cualquier otra cosa")))
    }

    @Test
    fun `un definitivo envuelto se reconoce`() {
        val envuelto = ProviderException("envoltorio", AEADBadTagException("tag"))
        assertEquals(Fallo.DEFINITIVO, PoliticaFrase.clasificar(envuelto))
    }

    @Test
    fun `una cadena de causas circular no cuelga`() {
        val a = RuntimeException("a")
        val b = RuntimeException("b", a)
        a.initCause(b)
        assertEquals(Fallo.PASAJERO, PoliticaFrase.clasificar(a))
    }

    // ------------------------------------------------------------ decidir

    @Test
    fun `lo definitivo empieza de nuevo enseguida`() {
        assertEquals(Decision.EMPEZAR_DE_NUEVO, PoliticaFrase.decidir(Fallo.DEFINITIVO, 0))
    }

    @Test
    fun `un fallo pasajero nunca borra en el primer arranque`() {
        assertEquals(Decision.NO_ARRANCAR, PoliticaFrase.decidir(Fallo.PASAJERO, 0))
    }

    @Test
    fun `tras el tope de arranques seguidos ya no parece pasajero`() {
        val tope = PoliticaFrase.MAX_ARRANQUES_FALLIDOS
        assertEquals(Decision.NO_ARRANCAR, PoliticaFrase.decidir(Fallo.PASAJERO, tope - 2))
        assertEquals(Decision.EMPEZAR_DE_NUEVO, PoliticaFrase.decidir(Fallo.PASAJERO, tope - 1))
    }

    @Test
    fun `el tope deja al menos dos arranques de margen`() {
        // Con 1, un solo tropiezo del Keystore volveria a borrar el historial.
        assert(PoliticaFrase.MAX_ARRANQUES_FALLIDOS >= 2)
        assert(PoliticaFrase.ESPERAS_MS.size >= 2) { "sin reintento dentro del arranque" }
    }
}
