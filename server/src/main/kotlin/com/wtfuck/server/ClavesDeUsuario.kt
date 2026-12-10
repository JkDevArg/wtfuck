package com.wtfuck.server

import com.wtfuck.protocol.ClaveUsuario
import com.wtfuck.protocol.ClaveUsuarioEstado
import java.sql.Connection
import java.util.UUID

/**
 * Clave de usuario: el filtro opcional para el PRIMER contacto. Ver
 * `protocol/ClaveUsuario.kt` y V63.
 *
 * ## Donde se mira, y por que ahi
 *
 * En `Repo.crearDirecta`, **despues** de todo lo que ya se miraba: que exista,
 * el bloqueo y "quien me puede escribir" (con sus salidas, las solicitudes y
 * el enlace). Solo cuando todo eso ya dejaria pasar se pregunta por la clave.
 *
 * Ese orden es el que evita el oraculo. Quien prueba un @usuario recibe las
 * mismas respuestas de siempre -404 si no existe, 403 si su privacidad o un
 * bloqueo cierran- y "hace falta la clave" solo aparece donde hoy habria
 * abierto el chat. O sea: lo unico nuevo que se aprende es que esa persona
 * tiene clave, y eso es justamente lo que el cliente necesita saber para
 * pedirla. Al reves -la clave primero- un portazo de privacidad pasaria a
 * contestar "hace falta la clave", diciendo a cualquiera quien tiene clave
 * aunque no le dejara escribir, y una clave correcta pareceria abrir una
 * puerta que la privacidad tenia cerrada. La clave no abre puertas: agrega una.
 *
 * ## Quien NO la necesita
 *
 *  - Quien ya comparte con esa persona un chat directo vivo (de cualquier
 *    clase: normal, temporal o una solicitud pendiente). Activar la clave no
 *    corta a nadie con quien ya hablas.
 *  - Quien llega por el enlace de contacto de esa persona: repartir el enlace
 *    es invitar, igual que con las solicitudes (ver `EnlaceContacto`).
 *  - Los grupos: agregarte a uno lo decide "quien me puede agregar a grupos",
 *    no esto. La clave es sobre chats directos, como en WhatsApp.
 *
 * Y la libreta NO cuenta, a proposito, aunque WhatsApp si cuenta la agenda:
 * saltarse la clave porque el destino te tiene en SU libreta haria que la
 * respuesta dijera "te tiene agendado", algo que hoy no se puede averiguar en
 * una cuenta que no usa "conocidos" en ningun ajuste.
 *
 * ## Fuerza bruta
 *
 * Una clave de 4 caracteres son 33^4 = 1,2 millones de combinaciones: corta a
 * proposito, porque se dicta. La protege el limite de FALLOS, en cuatro
 * capas -rafaga y dia, por quien intenta y por destino-, y el de destino es
 * el techo de verdad porque no depende de cuantas cuentas tenga el atacante.
 * Ver [Limitador.CLAVE_FALLOS_DESTINO] y [Cupos.CLAVE_FALLOS_DESTINO_DIA].
 *
 * Los intentos contra un mismo destino se hacen DE A UNO (`FOR UPDATE` sobre
 * su fila): sin eso, cien peticiones a la vez leerian todas el contador antes
 * de que la primera anotara su fallo, y el limite dejaria pasar las cien.
 */
object ClavesDeUsuario {

    private const val ACCION_QUIEN = "clave_usuario_fallos"
    private const val ACCION_DESTINO = "clave_usuario_fallos_destino"

    fun estado(yo: Auth): ClaveUsuarioEstado = Db.query { c ->
        ClaveUsuarioEstado(activa = hashDe(c, yo.usuarioId, bloquear = false) != null)
    }

    /** Activa la clave, o la cambia si ya habia una. */
    fun fijar(yo: Auth, cruda: String): ClaveUsuarioEstado {
        val clave = ClaveUsuario.paraGuardar(cruda)
            ?: throw ErrorNegocio(
                400,
                "La clave tiene de ${ClaveUsuario.MIN} a ${ClaveUsuario.MAX} letras o numeros, sin I, O ni U.",
            )
        Limitador.exigir(yo.usuarioId, yo.usuarioId.toString(), "cambiar_clave_usuario", Limitador.CAMBIAR_CLAVE_USUARIO)

        // Un bot no la puede activar: a un bot se le escribe para usarlo, y
        // una clave lo volveria inalcanzable para quien lo encuentra en el
        // directorio. Se corta aqui y no al abrir el chat, que asi no tiene
        // que preguntar si el destino es un bot.
        Db.query { c ->
            if (esBot(c, yo)) throw ErrorNegocio(403, "Las cuentas de bot no usan clave de usuario.")
        }

        // El Argon2 se calcula FUERA de la transaccion: son 64 MiB y decenas
        // de milisegundos, y no hay por que tener una conexion del pool
        // esperando mientras tanto.
        val hash = Cripto.hashPassword(clave)
        return Db.tx { c ->
            Autz.exigirNoSuspendido(c, yo.usuarioId)
            val habia = hashDe(c, yo.usuarioId, bloquear = true) != null
            c.prepareStatement(
                """INSERT INTO clave_usuario (usuario_id, hash) VALUES (?, ?)
                   ON CONFLICT (usuario_id) DO UPDATE
                     SET hash = EXCLUDED.hash, cambiada_en = now()"""
            ).use { st ->
                st.setObject(1, yo.usuarioId)
                st.setString(2, hash)
                st.executeUpdate()
            }
            // Queda en "lo que le paso a mi cuenta": si alguien con el
            // telefono en la mano la cambia, el dueno lo ve.
            Seguridad.anotar(c, yo.usuarioId, if (habia) "clave_usuario_cambiada" else "clave_usuario_activada")
            ClaveUsuarioEstado(activa = true)
        }
    }

    fun quitar(yo: Auth): ClaveUsuarioEstado = Db.tx { c ->
        val borradas = c.prepareStatement("DELETE FROM clave_usuario WHERE usuario_id = ?").use { st ->
            st.setObject(1, yo.usuarioId)
            st.executeUpdate()
        }
        if (borradas > 0) Seguridad.anotar(c, yo.usuarioId, "clave_usuario_quitada")
        ClaveUsuarioEstado(activa = false)
    }

    /**
     * Lanza si [yo] necesita la clave de [destino] para abrirle un chat y no
     * la trae, o trae otra. Se llama dentro de la transaccion de
     * `crearDirecta`, ya pasada la privacidad. Ver el comentario del objeto.
     *
     * Devuelve `true` si paso PORQUE trajo la clave correcta: es el origen
     * `clave` del chat (V64). `false` si no hacia falta.
     */
    fun exigirParaAbrir(c: Connection, yo: UUID, destino: UUID, clave: String?): Boolean {
        if (hashDe(c, destino, bloquear = false) == null) return false
        if (compartenDirecta(c, yo, destino)) return false

        if (clave.isNullOrBlank()) {
            throw ErrorNegocio(
                403,
                "Para escribirle por primera vez hace falta su clave de usuario.",
                ClaveUsuario.ERROR_REQUERIDA,
            )
        }

        // Ahora si, de a uno por destino. Se vuelve a leer CON el candado: la
        // lectura de arriba pudo ser anterior a un cambio o a que la quitara.
        val hash = hashDe(c, destino, bloquear = true) ?: return false

        exigirQueQuedenIntentos(c, yo, destino)

        // Malformada no puede ser la de nadie: se rechaza sin gastar un Argon2
        // y sin contarla, porque no le dice nada a quien la mando que no
        // supiera ya (el formato es publico).
        val normal = ClaveUsuario.paraComparar(clave)
        // `verificarPassword` compara con `MessageDigest.isEqual`: tiempo
        // constante sobre el hash derivado.
        if (normal != null && Cripto.verificarPassword(normal, hash)) return true

        if (normal != null) anotarFallo(yo, destino)
        throw ErrorNegocio(403, "Esa no es su clave de usuario.", ClaveUsuario.ERROR_INCORRECTA)
    }

    /**
     * Las cuatro capas, sin contar nada: solo un fallo suma.
     *
     * Los cuatro 429 dicen lo mismo, a proposito. Si el de destino dijera
     * "a esta persona la estan probando", la ruta contaria a cualquiera quien
     * esta bajo ataque.
     */
    private fun exigirQueQuedenIntentos(c: Connection, yo: UUID, destino: UUID) {
        val agotado = runCatching {
            Limitador.exigirSinContar(yo.toString(), ACCION_QUIEN, Limitador.CLAVE_FALLOS_QUIEN)
            Limitador.exigirSinContar(destino.toString(), ACCION_DESTINO, Limitador.CLAVE_FALLOS_DESTINO)
        }.isFailure ||
            Cupos.leer(c, yo, ACCION_QUIEN, Cupos.CLAVE_FALLOS_DIA.ventana) >= Cupos.CLAVE_FALLOS_DIA.cuantas ||
            Cupos.leer(c, destino, ACCION_DESTINO, Cupos.CLAVE_FALLOS_DESTINO_DIA.ventana) >=
            Cupos.CLAVE_FALLOS_DESTINO_DIA.cuantas
        if (!agotado) return

        // En su propia transaccion: el throw de abajo deshace la de afuera.
        runCatching {
            Db.tx { cc ->
                Seguridad.anotar(cc, yo, "limite_excedido", detalle = """{"accion":"clave_usuario"}""")
            }
        }
        throw ErrorNegocio(429, "Demasiados intentos fallidos con claves de usuario. Espera un rato.")
    }

    /**
     * Anota el fallo en las cuatro capas. El cupo diario va en una transaccion
     * PROPIA y confirmada: dentro de la de `crearDirecta` se iria con el
     * ROLLBACK del 403, y los fallos saldrian gratis.
     */
    private fun anotarFallo(yo: UUID, destino: UUID) {
        Limitador.anotarFallo(yo.toString(), ACCION_QUIEN, Limitador.CLAVE_FALLOS_QUIEN)
        Limitador.anotarFallo(destino.toString(), ACCION_DESTINO, Limitador.CLAVE_FALLOS_DESTINO)
        runCatching {
            Db.tx { cc ->
                Cupos.sumar(cc, yo, ACCION_QUIEN, Cupos.CLAVE_FALLOS_DIA.ventana)
                Cupos.sumar(cc, destino, ACCION_DESTINO, Cupos.CLAVE_FALLOS_DESTINO_DIA.ventana)
            }
        }
    }

    /**
     * El hash, o null si no tiene clave. Con [bloquear], la fila queda tomada
     * hasta el final de la transaccion: es lo que pone en fila los intentos
     * contra un mismo destino.
     */
    private fun hashDe(c: Connection, usuarioId: UUID, bloquear: Boolean): String? =
        c.prepareStatement(
            "SELECT hash FROM clave_usuario WHERE usuario_id = ?" + if (bloquear) " FOR UPDATE" else ""
        ).use { st ->
            st.setObject(1, usuarioId)
            st.executeQuery().use { rs -> rs.primero { it.getString(1) } }
        }

    /**
     * Si ya comparten un chat directo en el que ninguno de los dos salio.
     *
     * Es la mitad "directa" de `Repo.quienesMeConocen`, sin la libreta: ver el
     * comentario del objeto para por que la libreta no cuenta aqui.
     */
    private fun compartenDirecta(c: Connection, yo: UUID, otro: UUID): Boolean =
        c.prepareStatement(
            """SELECT 1
               FROM participante p1
                 JOIN conversacion cv ON cv.id = p1.conversacion_id AND cv.tipo = 'directa'
                 JOIN participante p2 ON p2.conversacion_id = p1.conversacion_id
               WHERE p1.usuario_id = ? AND p2.usuario_id = ?
                 AND p1.salido_en IS NULL AND p2.salido_en IS NULL
               LIMIT 1"""
        ).use { st ->
            st.setObject(1, yo); st.setObject(2, otro)
            st.executeQuery().use { it.next() }
        }

    /** Un bot creado por un dueno (V59) o uno declarado en `WTFUCK_BOTS`. */
    private fun esBot(c: Connection, yo: Auth): Boolean =
        yo.username.lowercase() in Config.bots ||
            c.prepareStatement("SELECT 1 FROM bot WHERE usuario_id = ?").use { st ->
                st.setObject(1, yo.usuarioId)
                st.executeQuery().use { it.next() }
            }
}
