package com.wtfuck.server

import com.wtfuck.protocol.Antiguedad
import com.wtfuck.protocol.ContextoDirecta
import java.util.UUID

/**
 * El dato de la tarjeta de contexto que solo el servidor tiene: que tan nueva
 * es la cuenta de quien te escribe. Ver [ContextoDirecta].
 *
 * ## Por que solo si el otro te escribio
 *
 * Participar del chat no alcanza. Si alcanzara, abrirle un chat a cualquiera
 * —lo que la privacidad de esa persona permita— bastaria para saber cuando
 * creo su cuenta, sin que se entere. Exigir que el otro haya mandado al menos
 * un mensaje ahi pone el dato donde hace falta: en manos de quien RECIBE un
 * mensaje, y solo sobre quien se lo mando.
 *
 * ## Por que un tramo
 *
 * La tarjeta solo necesita "es de esta semana". La fecha exacta no ayuda a
 * decidir si contestar y si ayuda a cruzar una cuenta con otros datos.
 *
 * ## Como llego (V64)
 *
 * [ContextoDirecta.origen] se le dice solo a quien NO abrio el chat: es la
 * respuesta a "¿y este como me encontro?". A quien lo abrio no le cuenta nada
 * que no sepa, y devolverselo no le sirve a nadie.
 */
object ContextoDirectas {

    fun de(yo: Auth, convId: UUID): ContextoDirecta = Db.query { c ->
        Autz.exigir(c, yo.usuarioId, convId, Permisos.MIEMBRO_VER)
        val (tipo, creador, origen) = c.prepareStatement(
            "SELECT tipo, creador_id, origen FROM conversacion WHERE id = ?"
        ).use { st ->
            st.setObject(1, convId)
            st.executeQuery().use { rs ->
                rs.primero { Triple(it.getString(1), it.getObject(2, UUID::class.java), it.getString(3)) }
            }
        } ?: throw ErrorNegocio(404, "Esa conversacion no existe.")
        if (tipo != "directa") throw ErrorNegocio(400, "Solo hay contexto para chats directos.")

        // El otro participante, cuanto hace que creo su cuenta (en ms, medido
        // por la base para no depender del reloj de este proceso), y solo si
        // escribio al menos un mensaje en este chat.
        val edadMs = c.prepareStatement(
            """SELECT (EXTRACT(EPOCH FROM (now() - u.creado_en)) * 1000)::bigint
               FROM participante p
               JOIN usuario u ON u.id = p.usuario_id
               WHERE p.conversacion_id = ? AND p.usuario_id <> ?
                 AND EXISTS (SELECT 1 FROM mensaje_meta m
                             WHERE m.conversacion_id = p.conversacion_id
                               AND m.autor_id = p.usuario_id)
               LIMIT 1"""
        ).use { st ->
            st.setObject(1, convId)
            st.setObject(2, yo.usuarioId)
            st.executeQuery().use { rs -> rs.primero { it.getLong(1) } }
        }
        ContextoDirecta(
            antiguedad = edadMs?.let { Antiguedad.tramo(it) },
            origen = origen?.takeIf { creador != null && creador != yo.usuarioId },
        )
    }
}
