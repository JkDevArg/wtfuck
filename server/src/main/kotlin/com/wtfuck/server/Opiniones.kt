package com.wtfuck.server

import com.wtfuck.protocol.*
import java.sql.ResultSet
import java.time.Duration
import java.util.UUID

/**
 * Opiniones: el buzon de sugerencias de la app.
 *
 * Tercera excepcion declarada al buzon tonto (ver V62 y el protocolo): el
 * texto llega en claro porque lo lee el equipo. Lo que este modulo cuida:
 *
 *  - **Cupo diario en la base** ([Cupos.OPINIONES_POR_DIA]) ademas de la rafaga
 *    en memoria: igual que con las denuncias, el cupo protege la BANDEJA. Sin
 *    el, una persona la llena en una tarde y nadie lee ninguna.
 *  - **La persona ve en que quedo lo suyo** (`mias`): estado y respuesta. Una
 *    sugerencia que se pierde en silencio es la razon de que no llegue la
 *    segunda.
 *  - **Solo staff lee la bandeja** y quien no lo es recibe 404, no 403, como
 *    en el resto del panel.
 */
object Opiniones {

    fun enviar(yo: Auth, req: OpinionReq): MiOpinion {
        if (req.tipo !in TipoOpinion.TODOS) throw ErrorNegocio(400, "Tipo de opinion desconocido.")
        val texto = req.texto.trim()
        if (texto.length < OpinionReq.MIN_TEXTO) {
            throw ErrorNegocio(400, "Cuentanos un poco mas (al menos ${OpinionReq.MIN_TEXTO} caracteres).")
        }
        if (texto.length > OpinionReq.MAX_TEXTO) {
            throw ErrorNegocio(400, "Maximo ${OpinionReq.MAX_TEXTO} caracteres.")
        }
        // La rafaga corta el doble toque y el script; el cupo de la base, el
        // goteo sostenido. Dos limitadores por la misma razon que en el resto.
        Limitador.exigir(yo.usuarioId, yo.usuarioId.toString(), "opinion", Limitador.ENVIAR_OPINION)

        return Db.tx { c ->
            Cupos.exigir(c, yo.usuarioId, "opinion", Cupos.OPINIONES_POR_DIA, Duration.ofDays(1))
            c.prepareStatement(
                """INSERT INTO opinion (usuario_id, tipo, texto, plataforma, version)
                   VALUES (?, ?, ?, ?, ?)
                   RETURNING id, (EXTRACT(EPOCH FROM creado_en) * 1000)::bigint"""
            ).use { st ->
                st.setObject(1, yo.usuarioId)
                st.setString(2, req.tipo)
                st.setString(3, texto)
                // Etiquetas cortas y sin control: son para filtrar, no para leer.
                st.setString(4, limpiarEtiqueta(req.plataforma))
                st.setString(5, limpiarEtiqueta(req.version))
                st.executeQuery().use { rs ->
                    rs.next()
                    MiOpinion(
                        id = rs.getObject(1, UUID::class.java).toString(),
                        tipo = req.tipo,
                        texto = texto,
                        estado = EstadoOpinion.NUEVA,
                        creadoEn = rs.getLong(2),
                    )
                }
            }
        }
    }

    fun mias(yo: Auth): List<MiOpinion> = Db.query { c ->
        c.prepareStatement(
            """SELECT id, tipo, texto, estado, respuesta,
                      (EXTRACT(EPOCH FROM creado_en) * 1000)::bigint,
                      (EXTRACT(EPOCH FROM actualizado_en) * 1000)::bigint
               FROM opinion WHERE usuario_id = ?
               ORDER BY creado_en DESC LIMIT 50"""
        ).use { st ->
            st.setObject(1, yo.usuarioId)
            st.executeQuery().use { rs ->
                rs.mapear {
                    MiOpinion(
                        id = it.getObject(1, UUID::class.java).toString(),
                        tipo = it.getString(2),
                        texto = it.getString(3),
                        estado = it.getString(4),
                        respuesta = it.getString(5),
                        creadoEn = it.getLong(6),
                        actualizadoEn = it.getLong(7).takeIf { v -> v > 0 },
                    )
                }
            }
        }
    }

    /** La bandeja de la consola. `estado` vacio o null = todas. */
    fun bandeja(yo: Auth, estado: String?, limite: Int = 100): OpinionesPanel = Db.query { c ->
        Moderacion.exigirStaff(c, yo.usuarioId)
        val filtro = estado?.takeIf { it.isNotBlank() }
        if (filtro != null && filtro !in EstadoOpinion.TODOS) {
            throw ErrorNegocio(400, "Estado desconocido.")
        }
        val sql = """SELECT o.id, u.username, o.tipo, o.texto, o.plataforma, o.version,
                            o.estado, o.respuesta, r.username,
                            (EXTRACT(EPOCH FROM o.creado_en) * 1000)::bigint,
                            (EXTRACT(EPOCH FROM o.actualizado_en) * 1000)::bigint
                     FROM opinion o
                     JOIN usuario u ON u.id = o.usuario_id
                     LEFT JOIN usuario r ON r.id = o.revisor_id
                     ${if (filtro != null) "WHERE o.estado = ?" else ""}
                     ORDER BY o.creado_en DESC
                     LIMIT ?"""
        val lista = c.prepareStatement(sql).use { st ->
            var i = 1
            if (filtro != null) st.setString(i++, filtro)
            st.setInt(i, limite.coerceIn(1, 200))
            st.executeQuery().use { rs -> rs.mapear(::leerPanel) }
        }
        val nuevas = c.prepareStatement("SELECT count(*) FROM opinion WHERE estado = 'nueva'").use { st ->
            st.executeQuery().use { rs -> rs.primero { it.getInt(1) } ?: 0 }
        }
        OpinionesPanel(lista, nuevas)
    }

    fun revisar(yo: Auth, id: UUID, req: RevisarOpinionReq): OpinionPanel {
        if (req.estado !in EstadoOpinion.TODOS) throw ErrorNegocio(400, "Estado desconocido.")
        val respuesta = req.respuesta?.trim()
        if (respuesta != null && respuesta.length > RevisarOpinionReq.MAX_RESPUESTA) {
            throw ErrorNegocio(400, "La respuesta admite hasta ${RevisarOpinionReq.MAX_RESPUESTA} caracteres.")
        }
        Db.tx { c ->
            Moderacion.exigirStaff(c, yo.usuarioId)
            // Dos sentencias segun si se toca la respuesta: un `COALESCE(?, ...)`
            // con un parametro que solo aparece ahi es el caso en que Postgres
            // no sabe inferir el tipo (ver la trampa del IS NULL).
            val filas = if (respuesta == null) {
                c.prepareStatement(
                    """UPDATE opinion SET estado = ?, revisor_id = ?, actualizado_en = now()
                       WHERE id = ?"""
                ).use { st ->
                    st.setString(1, req.estado); st.setObject(2, yo.usuarioId); st.setObject(3, id)
                    st.executeUpdate()
                }
            } else {
                c.prepareStatement(
                    """UPDATE opinion SET estado = ?, respuesta = ?, revisor_id = ?, actualizado_en = now()
                       WHERE id = ?"""
                ).use { st ->
                    st.setString(1, req.estado)
                    st.setString(2, respuesta.ifBlank { null })
                    st.setObject(3, yo.usuarioId)
                    st.setObject(4, id)
                    st.executeUpdate()
                }
            }
            if (filas == 0) throw ErrorNegocio(404, "Esa opinion no existe.")
            Autz.auditar(c, yo.usuarioId, "opinion.revisar", "opinion", id)
        }
        // Se lee DESPUES de cerrar la transaccion (trampa de Panel.suspender:
        // otra conexion no ve lo no confirmado).
        return Db.query { c ->
            c.prepareStatement(
                """SELECT o.id, u.username, o.tipo, o.texto, o.plataforma, o.version,
                          o.estado, o.respuesta, r.username,
                          (EXTRACT(EPOCH FROM o.creado_en) * 1000)::bigint,
                          (EXTRACT(EPOCH FROM o.actualizado_en) * 1000)::bigint
                   FROM opinion o
                   JOIN usuario u ON u.id = o.usuario_id
                   LEFT JOIN usuario r ON r.id = o.revisor_id
                   WHERE o.id = ?"""
            ).use { st ->
                st.setObject(1, id)
                st.executeQuery().use { rs -> rs.primero(::leerPanel) }
            } ?: throw ErrorNegocio(404, "Esa opinion no existe.")
        }
    }

    private fun leerPanel(rs: ResultSet) = OpinionPanel(
        id = rs.getObject(1, UUID::class.java).toString(),
        autor = rs.getString(2),
        tipo = rs.getString(3),
        texto = rs.getString(4),
        plataforma = rs.getString(5),
        version = rs.getString(6),
        estado = rs.getString(7),
        respuesta = rs.getString(8),
        revisor = rs.getString(9),
        creadoEn = rs.getLong(10),
        actualizadoEn = rs.getLong(11).takeIf { it > 0 },
    )

    private fun limpiarEtiqueta(s: String): String =
        s.trim().filter { it.isLetterOrDigit() || it in ".-_ " }.take(32)
}
