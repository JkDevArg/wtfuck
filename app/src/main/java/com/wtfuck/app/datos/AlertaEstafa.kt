package com.wtfuck.app.datos

import java.text.Normalizer

/**
 * Alerta de posibles estafas: reglas simples sobre los mensajes que te manda
 * alguien que NO esta en tus contactos.
 *
 * ## Donde corre
 *
 * En el telefono, sobre el texto que el telefono ya descifro para mostrarlo.
 * Nada sale de aqui: ni el texto, ni que hubo alerta, ni cual. El servidor
 * sigue sin poder leer un solo mensaje, que es la razon de existir de la app.
 *
 * ## Por que reglas y no un modelo
 *
 * Las estafas por chat se repiten casi palabra por palabra: "pasame el codigo
 * que te llego", "cambie de numero", "yapeame", "invierte y duplica". Unas
 * reglas que se leen en un minuto atrapan lo comun, no pesan nada, se pueden
 * revisar y no fallan de formas raras. Lo que no atrapan, tampoco lo marcan
 * mal: el costo de un falso positivo es un aviso de mas en un chat con un
 * desconocido, que se quita con "Es de confianza".
 *
 * ## Por que viene encendida
 *
 * Porque no cuesta privacidad (ver arriba) y protege justo a quien no sabe
 * que existe. Se apaga en Privacidad > Este aparato.
 */
object AlertaEstafa {

    /** Por que se marco un chat. El texto completa "Te pide…/Dice…". */
    enum class Motivo(val texto: String) {
        CODIGO("Te pide un código de verificación. Nadie legítimo te lo pide: sirve para robarte la cuenta."),
        CAMBIO_CUENTA("Dice ser alguien conocido que cambió de número o de cuenta."),
        DINERO("Te pide dinero, un pago o datos de tu banco o tarjeta."),
        INVERSION("Te ofrece una inversión o ganancias fáciles."),
        ENLACE_URGENTE("Trae un enlace con prisa, amenaza o premio."),
        SOPORTE("Dice ser soporte o administración. wtfuck no te escribe por chat para pedirte datos."),
        REMOTO("Te pide instalar algo o compartir tu pantalla."),
    }

    /** Cuantos mensajes recientes se miran. Un chat con un desconocido es corto. */
    const val MAXIMO_MENSAJES = 50

    private val PIDE = "(pasa|pasame|manda|mandame|envia|enviame|reenvia|reenviame|dime|dame|comparte|compartime|dicta|dictame|escribe|escribeme)"
    private val CODIGO = "(codigo|otp|pin|token)"

    private val reglas: List<Pair<Motivo, List<Regex>>> = listOf(
        Motivo.CODIGO to listOf(
            Regex("\\b$PIDE\\w*\\b.{0,30}\\b$CODIGO\\b"),
            Regex("\\b$CODIGO\\b.{0,40}\\b(te (llego|llega|acaba de llegar|llegara|va a llegar)|que te (enviaron|mandaron|enviamos|mandamos)|por sms|de (6|seis) digitos)"),
            Regex("\\b(6|seis) digitos\\b"),
            Regex("\\bcodigo de (verificacion|seguridad|acceso|confirmacion|vinculacion)\\b"),
            // "Mandame captura del QR": el codigo de vincular un navegador
            // tambien es un QR, y con el se entra a tu cuenta.
            Regex("\\b(captura|pantallazo|screenshot)\\b.{0,30}\\b(qr|codigo)\\b"),
            Regex("\\bfoto\\b.{0,20}\\bqr\\b"),
        ),
        Motivo.CAMBIO_CUENTA to listOf(
            Regex("\\bcambie de (numero|cuenta|celular|telefono|chip|cel)\\b"),
            Regex("\\b(es|este es) mi (nuevo numero|nueva cuenta|numero nuevo|cuenta nueva)\\b"),
            Regex("\\bperdi mi (celular|telefono|cel|cuenta|chip)\\b"),
            Regex("\\bmi otra cuenta\\b"),
        ),
        Motivo.DINERO to listOf(
            Regex("\\b(yape|yapea|yapeame|yapear|plin|plinea|plineame)\\b"),
            Regex("\\b(transferencia|transfiere|transfiereme|transferir|deposita|depositame|depositar|deposito)\\b"),
            Regex("\\b(prestame|prestamo|me prestas)\\b"),
            Regex("\\b(cuenta bancaria|numero de (cuenta|tarjeta)|cvv|tarjeta de (credito|debito)|clave de tu tarjeta)\\b"),
            Regex("\\b(adelanto|comision|cuota) para (liberar|recibir|cobrar)\\b"),
        ),
        Motivo.INVERSION to listOf(
            Regex("\\b(invierte|invertir|inversion|inversiones)\\b"),
            Regex("\\b(rentabilidad|ingresos? pasivos?|ganancias? (diarias|seguras|garantizadas))\\b"),
            Regex("\\b(bitcoin|btc|cripto\\w*|usdt|forex|trading|binance)\\b"),
            Regex("\\b(duplica|triplica|multiplica)\\w* (tu|su) (dinero|plata|inversion)\\b"),
        ),
        Motivo.SOPORTE to listOf(
            Regex("\\b(soporte tecnico|equipo de soporte|soporte de wtfuck|equipo de wtfuck|wtfuck oficial|administracion de wtfuck|servicio al cliente|atencion al cliente)\\b"),
            Regex("\\b(soy|somos) (del|de|el) (equipo de )?(soporte|administrador|moderacion|moderador)\\b"),
        ),
        Motivo.REMOTO to listOf(
            Regex("\\b(anydesk|teamviewer|rustdesk|quicksupport|airdroid)\\b"),
            Regex("\\.apk\\b"),
            Regex("\\b(instala|descarga|baja)\\w* (esta|la|una|este) (app|aplicacion|programa)\\b"),
            Regex("\\bcompart\\w* (tu |la )?pantalla\\b"),
        ),
    )

    private val enlace = Regex("(https?://|www\\.|\\b[a-z0-9-]+\\.(com|pe|net|org|xyz|top|link|info|site|online|app|ly|io|me|click|shop)\\b)")
    private val urgencia = Regex(
        "\\b(urgente|ahora mismo|de inmediato|inmediatamente|ultimo aviso|bloquead\\w*|suspendid\\w*|desactivad\\w*|" +
            "vence hoy|expira|24 horas|verifica tu cuenta|confirma tus datos|actualiza tus datos|has ganado|ganaste|premio|sorteo)\\b"
    )

    /**
     * Los motivos que aparecen en estos textos, sin repetir y en el orden de
     * [Motivo] (de mas a menos grave). Vacio si no hay nada.
     */
    fun revisar(textos: List<String>): List<Motivo> {
        val encontrados = mutableSetOf<Motivo>()
        for (t in textos.takeLast(MAXIMO_MENSAJES)) {
            val n = normalizar(t)
            if (n.isBlank()) continue
            for ((motivo, rs) in reglas) {
                if (motivo !in encontrados && rs.any { it.containsMatchIn(n) }) encontrados += motivo
            }
            // El enlace solo no es nada: la gente se pasa enlaces. Con prisa,
            // amenaza o premio en el MISMO mensaje es el anzuelo de siempre.
            if (enlace.containsMatchIn(n) && urgencia.containsMatchIn(n)) encontrados += Motivo.ENLACE_URGENTE
        }
        return Motivo.entries.filter { it in encontrados }
    }

    /** Minusculas y sin tildes: "Código" y "codigo" son lo mismo para una regla. */
    internal fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
