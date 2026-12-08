package com.wtfuck.server

import com.wtfuck.protocol.EventoSeguridad
import java.sql.Connection
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Limites de ritmo.
 *
 * Hay dos limitadores y no uno, porque hay dos problemas distintos:
 *
 *  - [Limitador]: ventana deslizante. Para rafagas. Reiniciar el servidor
 *    perdona la rafaga en curso, y eso esta bien: el castigo dura segundos, y
 *    quien espera un reinicio para mandar tres mensajes mas no es un problema.
 *
 *    **Con una excepcion, y es importante**: los limites de FALLO —los del
 *    ingreso— van por Redis cuando lo hay. La razon de arriba vale para tres
 *    mensajes de mas y no para probar contrasenas: en memoria, el limite se
 *    multiplica por cada instancia que haya detras del balanceador, y un
 *    despliegue lo perdona entero. Ver `Bus.marcasEnVentana`.
 *
 *  - [Cupos]: en la base, ventanas redondeadas. Para lo que se cuenta por hora
 *    o por dia. Aqui reiniciar NO debe perdonar: si el limite de denuncias
 *    diarias se olvidara en cada despliegue, bastaria con esperar uno.
 *
 * Meter todo en la base seria una escritura extra en cada mensaje enviado.
 * Meter todo en memoria regalaria los limites largos en cada reinicio. La
 * division es por la duracion del limite **y por lo que protege**: la frase
 * original decia "no por su importancia", y el ingreso es justo el caso donde
 * la importancia manda.
 */

// ============================================================
//  En memoria: rafagas
// ============================================================

data class Regla(val cuantas: Int, val ventana: Duration)

object Limitador {

    /**
     * Los numeros.
     *
     * Estan altos a proposito para lo que una persona hace de verdad: 30
     * mensajes por minuto es imposible de sostener escribiendo, y trivial para
     * un script. Un limite que molesta al usuario normal se acaba subiendo
     * hasta que deja de servir.
     */
    val ENVIAR_MENSAJE get() = efectiva("enviar_mensaje", Regla(30, Duration.ofMinutes(1)))

    /**
     * Avisos de "estoy escribiendo".
     *
     * El cliente manda uno cada cuatro segundos como maximo, asi que 40 por
     * minuto cubre diez conversaciones a la vez. El limite no esta por carga
     * -no toca la base- sino porque es la senal mas facil de usar como
     * zumbido: sin tope, un cliente modificado puede hacer aparecer y
     * desaparecer "escribiendo..." treinta veces por segundo en el telefono de
     * otra persona.
     */
    val ESCRIBIENDO get() = efectiva("escribiendo", Regla(40, Duration.ofMinutes(1)))
    val CREAR_GRUPO get() = efectiva("crear_grupo", Regla(10, Duration.ofMinutes(10)))
    val CREAR_CANAL get() = efectiva("crear_canal", Regla(20, Duration.ofHours(1)))
    val PUBLICAR_CANAL get() = efectiva("publicar_canal", Regla(20, Duration.ofMinutes(10)))
    val BUSCAR get() = efectiva("buscar", Regla(60, Duration.ofMinutes(1)))

    /**
     * Cambiar el enlace de contacto. No es peligroso, pero cada cambio
     * invalida todos los QR repartidos: diez por hora sobran para una persona.
     */
    val ROTAR_ENLACE get() = efectiva("rotar_enlace", Regla(10, Duration.ofHours(1)))

    /**
     * Pedir el sobre de frase de recuperacion (Fase 1), por IP y sin sesion.
     * Estricto a proposito: el sobre esconde el codigo cifrado con una frase, y
     * aunque el KDF es caro, no hay razon para dejar bajar sobres a mansalva.
     */
    val SOBRE_FRASE get() = efectiva("sobre_frase", Regla(10, Duration.ofHours(1)))

    /**
     * Guardar la ficha de empresa. **La rafaga, no el uso sostenido.**
     *
     * La ficha es lo unico que una cuenta escribe y otra gente lee como dato
     * de la plataforma, y cada guardado deja una fila de auditoria y retira la
     * verificacion. Sin ningun tope, un script la reescribe a la velocidad de
     * la red.
     *
     * 30 en diez minutos parece mucho para un limite de abuso, y lo es a
     * proposito: **este limite no es el que protege del abuso**. Lo que
     * protege de la rotacion sostenida es [Cupos.FICHAS_POR_DIA], que vive en
     * la base. Este de aqui solo corta la rafaga, y por eso puede ser holgado:
     * llenar un formulario de siete campos y guardarlo varias veces mientras
     * se corrigen erratas es lo normal, y un tope que salta al tercer guardado
     * convierte corregir una coma en un error.
     */
    val FICHA_EMPRESA get() = efectiva("ficha_empresa", Regla(30, Duration.ofMinutes(10)))

    /**
     * Cambiar el tipo de cuenta propio (`normal` <-> `empresa`).
     *
     * Presupuesto **aparte** del de la ficha, y la separacion importa: si
     * compartieran cuenta, agotar el de la ficha impediria volver a cuenta
     * personal, que es justamente como uno se quita la ficha de encima. Un
     * limite que bloquea la salida no es un limite, es una trampa.
     *
     * No lleva cupo diario porque no hay nada publico que rotar —es una
     * columna con tres valores—: lo unico rotable es la ficha, y escribirla
     * sigue costando su propio cupo.
     *
     * **20 por hora, y el numero empezo en 10.** La ventana de una hora es
     * larga para un limitador de rafagas, y quien esta decidiendo de verdad
     * hace varias vueltas dentro de ella: declararse empresa, llenar la ficha,
     * mirarla desde otra cuenta, volver a personal, probar otra vez. Quien
     * desarrolla contra esta API hace exactamente eso. El dato que lo dejo
     * claro es que `pruebas/cuentas.mjs` consume **9** cambios de tipo en una
     * sola pasada haciendo uso legitimo del modulo: con 10, el margen era de
     * uno, y la primera prueba que alguien anadiera habria fallado con un 429
     * que no se parece en nada a su causa.
     *
     * Entre 10 y 20 no hay diferencia de seguridad —las dos cifras dicen "no
     * sos un script"— y si la hay de usabilidad, asi que gana la holgura.
     */
    val TIPO_CUENTA get() = efectiva("tipo_cuenta", Regla(20, Duration.ofHours(1)))

    /**
     * Enviar una opinion. Solo corta el doble toque y el script; el techo de
     * verdad es [Cupos.OPINIONES_POR_DIA], en la base.
     */
    val ENVIAR_OPINION get() = efectiva("enviar_opinion", Regla(3, Duration.ofMinutes(5)))

    /**
     * Clave de usuario: intentos FALLIDOS de quien prueba, y del destino que
     * recibe las pruebas. Mismo esquema que el ingreso ([FALLOS_POR_USUARIO] y
     * [FALLOS_POR_IP]): se cuentan los fallos y no los intentos, porque quien
     * sabe la clave acierta a la primera y no necesita reintentar.
     *
     * ## Por que hacen falta las dos
     *
     *  - Por quien intenta (5 cada 15 minutos): una persona se equivoca al
     *    copiar una o dos veces, no cinco. Corta al que prueba desde UNA cuenta.
     *  - Por destino (20 cada 15 minutos): una clave de 4 caracteres son
     *    33^4 = 1,2 millones de combinaciones, y con cuentas de sobra el limite
     *    por quien intenta se reparte entre todas. El que pone el techo de
     *    verdad es este, porque no depende de cuantas cuentas tenga el otro.
     *
     * El precio del de destino, dicho: quien rocia fallos contra alguien puede
     * dejarlo un rato sin contactos NUEVOS por usuario. Los chats que ya
     * existen no se enteran -no piden clave-, el enlace de contacto sigue
     * funcionando, y el techo es la ventana. Es el mismo trato que hace
     * WhatsApp: un rato sin desconocidos es mejor que una clave adivinable.
     *
     * Los cupos diarios ([Cupos.CLAVE_FALLOS_DIA] y
     * [Cupos.CLAVE_FALLOS_DESTINO_DIA]) cortan el goteo que respeta la rafaga.
     */
    val CLAVE_FALLOS_QUIEN get() = efectiva("clave_usuario_fallos", Regla(5, Duration.ofMinutes(15)))
    val CLAVE_FALLOS_DESTINO get() = efectiva("clave_usuario_fallos_destino", Regla(20, Duration.ofMinutes(15)))

    /**
     * Activar o cambiar la PROPIA clave de usuario. Cada cambio calcula un
     * Argon2 de 64 MiB: sin tope, la ruta es una forma barata de hacer
     * trabajar al servidor. Diez por hora sobran para quien la cambia porque
     * la repartio de mas.
     */
    val CAMBIAR_CLAVE_USUARIO get() = efectiva("cambiar_clave_usuario", Regla(10, Duration.ofHours(1)))
    val SUBIR_ARCHIVO get() = efectiva("subir_archivo", Regla(40, Duration.ofMinutes(5)))

    /**
     * Ingreso: se limitan los FALLOS, no los intentos, y con dos reglas.
     *
     * La primera version contaba intentos por IP, 10 cada 15 minutos, y estaba
     * mal por dos motivos distintos:
     *
     *  1. Detras de un NAT -un campus, una oficina- comparten IP cientos de
     *     personas. Diez ingresos cada quince minutos dejaba afuera a una
     *     facultad entera por usar bien la app.
     *  2. Contar los ingresos CORRECTOS no protege de nada. Quien prueba
     *     contrasenas falla; el que acierta no necesita reintentar.
     *
     * Por eso ahora son dos reglas sobre fallos:
     *
     *  - [FALLOS_POR_USUARIO] protege UNA cuenta de que le prueben claves.
     *    Es la estricta, porque nadie se equivoca ocho veces en su propia
     *    contrasena en quince minutos.
     *  - [FALLOS_POR_IP] atrapa al que rocia muchos usuarios desde un sitio.
     *    Es holgada a proposito: tiene que tolerar el NAT.
     *
     * ## Por que 300 y no 50
     *
     * Eran 50, y 50 no tolera el NAT que este mismo comentario dice tolerar.
     * La cuenta es facil de hacer y nadie la habia hecho: detras de una sola
     * salida a internet puede haber decenas de miles de personas, y basta con
     * que una de cada mil se equivoque de contrasena en un cuarto de hora para
     * dejar fuera a TODAS las demas. En una institucion con cuarenta mil
     * cuentas eso no es un caso raro, es la hora punta de un lunes.
     *
     * Se vio al hacer compartido el contador: con las marcas en la memoria de
     * cada proceso, el limite se repartia entre instancias y se borraba en
     * cada reinicio, asi que nunca llegaba a 50 y el problema no existia
     * todavia. El arreglo no lo causo — lo destapo.
     *
     * Subirlo no afloja la proteccion de una cuenta, porque **no es la que
     * protege una cuenta**: eso lo hace [FALLOS_POR_USUARIO], que son 8 y no
     * se tocan. Esta regla es un tope grueso contra el que rocia contrasenas
     * desde un sitio, y contra eso 300 sigue siendo un tope: quien ataque en
     * serio usa muchas direcciones y ninguna regla por IP lo va a parar.
     *
     * Un limite que deja fuera a gente que no hizo nada se acaba subiendo
     * hasta que deja de servir, o peor, se apaga entero.
     */
    val FALLOS_POR_USUARIO get() = efectiva("fallos_por_usuario", Regla(8, Duration.ofMinutes(15)))
    val FALLOS_POR_IP get() = efectiva("fallos_por_ip", Regla(300, Duration.ofMinutes(15)))

    /**
     * Pedir un codigo por SMS. Dos reglas, y la division importa.
     *
     * Cada peticion manda un mensaje de verdad a una persona de verdad y
     * **cuesta dinero**, asi que el limite no es por carga: sin el, la ruta es
     * un generador de SMS gratis para quien la encuentre.
     *
     * Pero el limite fuerte tiene que ser **por destino**, no por IP. Cinco
     * codigos a cinco personas distintas desde una red compartida es un martes
     * normal; cinco codigos al MISMO numero es acosar a alguien con mensajes.
     * La primera version tenia 10/hora por IP y era el mismo error que ya se
     * habia cometido con el ingreso: detras de un NAT deja afuera a todo un
     * edificio. Lo destapo la regresion, otra vez.
     *
     * El 10 por destino sale de mirar las dos puntas. Contra el abuso no cambia
     * casi nada: la espera de 60 segundos entre codigos -que vive en la base y
     * no en memoria- ya pone el techo de flujo, asi que la diferencia entre 5 y
     * 10 mensajes por hora no es lo que salva a nadie de ser molestado. Para el
     * usuario legitimo si cambia: verificar un numero equivocandose al teclear,
     * mas recuperar la cuenta, mas un SMS que no llego, se come cinco intentos
     * sin hacer nada raro.
     */
    val PEDIR_CODIGO_DESTINO get() = efectiva("pedir_codigo_destino", Regla(10, Duration.ofHours(1)))
    val PEDIR_CODIGO_IP get() = efectiva("pedir_codigo_ip", Regla(60, Duration.ofHours(1)))

    /**
     * Descubrir por telefono. Es la unica ruta que responde "esta persona
     * existe", asi que es la que hay que acotar.
     *
     * 20 peticiones de hasta 500 numeros por hora son 10 000 telefonos: de
     * sobra para subir una agenda de verdad -las agendas grandes tienen unos
     * cientos- y nada frente a los mil millones que habria que probar para
     * enumerar. Bajarlo mas romperia el caso legitimo sin mejorar el otro.
     */
    val DESCUBRIR get() = efectiva("descubrir", Regla(20, Duration.ofHours(1)))

    /**
     * Emitir un codigo de vinculacion.
     *
     * **Tiene que ser >= `Dispositivos.MAX_DISPOSITIVOS`**, y esa relacion no
     * es opcional: la primera version tenia 5 aqui y 8 de tope, asi que llegar
     * al tope era imposible en una sola sesion. Dos constantes que se
     * contradicen, y el sintoma habria sido un 429 inexplicable a mitad de
     * configurar los aparatos. Lo destapo la prueba del tope.
     *
     * 12 = los 8 del tope mas margen para los que se teclean mal. Emitir ya
     * exige la contrasena y el segundo factor, asi que este limite es higiene
     * contra el abuso, no la defensa principal.
     */
    val EMITIR_VINCULACION get() = efectiva("emitir_vinculacion", Regla(12, Duration.ofHours(1)))

    /**
     * Iniciar una llamada.
     *
     * Esto no es un limite de carga: una llamada **hace sonar el telefono de
     * otra persona**. Sin tope, colgar y volver a llamar veinte veces es una
     * forma de acoso que no necesita ninguna habilidad tecnica, y el ajuste de
     * privacidad no protege de quien ya esta en tus contactos.
     *
     * 20 en 10 minutos deja margen para el caso real -se corto, vuelvo a
     * llamar, no me oye, cuelgo y llamo- y corta el uso como timbre.
     */
    val INICIAR_LLAMADA get() = efectiva("iniciar_llamada", Regla(20, Duration.ofMinutes(10)))

    /**
     * Consumir un codigo, por IP.
     *
     * ## Este limite NO es la defensa, y confundirlo salio caro
     *
     * La primera version puso 20/hora pensando "este es el que frena la fuerza
     * bruta". No lo es. Lo que hace imposible adivinar un codigo son otras dos
     * cosas, y las dos son por CODIGO y no por IP:
     *
     *   * ocho caracteres de un alfabeto de 31 son 8.5e11 combinaciones;
     *   * cada codigo admite 5 intentos y vive 5 minutos.
     *
     * Con eso, un atacante tiene cinco tiros contra 8.5e11 antes de que el
     * codigo muera. El limite por IP no mueve esa cuenta.
     *
     * Y contarlo bajo por IP repite el error del NAT que ya se cometio dos
     * veces en este proyecto -en el ingreso y en los codigos por SMS-: detras
     * de una red compartida, veinte vinculaciones por hora son de toda la
     * oficina, no de una persona. Lo destapo la regresion, otra vez la misma
     * senal.
     *
     * Queda alto, como higiene contra un bucle descontrolado, y no como
     * defensa: la defensa vive en el codigo mismo.
     */
    val CONSUMIR_VINCULACION get() = efectiva("consumir_vinculacion", Regla(100, Duration.ofHours(1)))

    /**
     * Registrarse, por red (`Seguridad.redDe`: la IPv4, o el /64 de IPv6). La
     * rafaga; el tope del dia es [Cupos.REGISTROS_POR_RED_DIA].
     *
     * ## Por que hace falta
     *
     * Nivel, hash de hardware e identidad son DECLARADOS: el servidor no
     * verifica atestacion (docs/04-DEVICE-BINDING.md, "Lo que el servidor
     * verifica hoy"). Con el registro abierto, que es el defecto, un script
     * inventa un hash por cuenta y crea las que quiera. Lo unico que queda del
     * lado del servidor para frenarlo es de donde viene.
     *
     * ## Por que es tan alto
     *
     * Es el mismo error del NAT que ya costo tres correcciones en este
     * proyecto (ingreso, SMS, vinculacion), y esta vez se midio ANTES de fijar
     * el numero (2026-10-08). Una corrida completa de la regresion, sola: 277
     * altas en cuatro minutos y medio, con un pico de 127 en un minuto. El
     * historial de la maquina de desarrollo, donde varias sesiones comparten
     * `::1` como comparte la salida de un campus: hasta 784 en 13 minutos y
     * 164 en un minuto. Eso es lo que hace una red compartida de verdad, y con
     * 300 por minuto entra con casi el doble de margen.
     *
     * Contra un script, este limite no es el que pone el techo: eso lo hace el
     * cupo diario. Este existe para que una avalancha se corte en memoria,
     * antes de tocar la base y antes de calcular un Argon2 por intento, y la
     * ventana es de un minuto para que dos corridas seguidas de la regresion
     * no se sumen.
     *
     * Cuenta los INTENTOS, no las altas: un 409 de "ese usuario ya existe"
     * tambien gasta. Si no, la ruta seria un oraculo gratis para saber que
     * usernames existen, sin importar lo que cada uno haya elegido en
     * privacidad.
     */
    val REGISTRO_RED get() = efectiva("registro_red", Regla(300, Duration.ofMinutes(1)))

    // ==================================================================
    //  H.6 · Los limites se pueden ajustar sin recompilar
    // ==================================================================
    //
    // ## Como encaja sin tocar ni un punto de uso
    //
    // Cada regla de arriba dejo de ser un valor y paso a ser un `get()`: el
    // numero por defecto sigue escrito ahi -con su explicacion, que es lo que
    // de verdad importa- y `efectiva` decide si hay algo en la base que lo
    // sobreescriba. Las rutas siguen escribiendo `Limitador.ENVIAR_MENSAJE` y
    // no saben que esto existe.
    //
    // ## Por que hay cache y de cuanto
    //
    // `exigir` corre en CADA peticion. Ir a la base ahi convertiria el
    // limitador -que existe para que la plataforma aguante- en una consulta
    // mas por mensaje, justo cuando hay carga. Con 30 segundos de cache, un
    // cambio tarda medio minuto en verse en toda la plataforma y el camino
    // normal no toca la base nunca. Un cambio hecho desde el panel invalida la
    // cache de ese proceso al instante; medio minuto es el techo para los
    // demas.
    //
    // ## Por que los defectos viven en el codigo y no en una fila
    //
    // Para que una base vacia se comporte exactamente como antes, y para que
    // BORRAR una fila sea volver al valor probado en vez de quedarse sin
    // limite. Un limite que se puede apagar borrando una fila es un limite que
    // alguien apaga.

    private val overrides = ConcurrentHashMap<String, Regla>()

    @Volatile private var overridesCargados = 0L
    private val REFRESCO_MS = 30_000L

    /**
     * Cuando esta puesto, `efectiva` devuelve el valor del codigo y NO mira la
     * base ni la cache.
     *
     * Existe por un defecto real y silencioso: `porDefecto` leia el getter
     * para obtener el valor de fabrica, el getter llamaba a `efectiva`, y
     * `efectiva` refrescaba la cache. Como `ajustarLimite` llama a
     * `porDefecto` **dentro de su transaccion**, ese refresco consultaba la
     * base con el INSERT todavia sin confirmar: leia el estado ANTERIOR y lo
     * dejaba cacheado 30 segundos. El sintoma era el peor posible - la
     * pantalla guardaba el limite nuevo, contestaba "guardado", y el limitador
     * seguia aplicando el viejo medio minuto-. Lo destapo la prueba que
     * comprueba el limite en la ruta de verdad en vez de creerle a la
     * respuesta.
     *
     * Es un ThreadLocal y no un booleano suelto porque hay una peticion por
     * hilo: un flag global lo apagaria para todos los demas.
     */
    private val leyendoDefecto = ThreadLocal.withInitial { false }

    /** El valor que manda: lo de la base si hay, y si no el del codigo. */
    fun efectiva(clave: String, porDefecto: Regla): Regla {
        if (leyendoDefecto.get()) return porDefecto
        refrescarSiToca()
        return overrides[clave] ?: porDefecto
    }

    private fun refrescarSiToca() {
        val ahora = System.currentTimeMillis()
        if (ahora - overridesCargados < REFRESCO_MS) return
        // Se marca ANTES de consultar: si la consulta falla, no se reintenta en
        // cada peticion. Un fallo de base no puede convertirse en una tormenta
        // de consultas que empeore lo que ya esta mal.
        overridesCargados = ahora
        runCatching {
            val nuevos = Db.query { c ->
                c.prepareStatement("SELECT clave, tope, ventana_s FROM limite_config").use { st ->
                    st.executeQuery().use { rs ->
                        rs.mapear { it.getString(1) to Regla(it.getInt(2), Duration.ofSeconds(it.getLong(3))) }
                    }
                }
            }
            overrides.keys.retainAll(nuevos.map { it.first }.toSet())
            nuevos.forEach { (k, r) -> overrides[k] = r }
        }
    }

    /** Lo llama el panel al cambiar algo: el cambio se ve sin esperar. */
    fun invalidarCache() {
        overridesCargados = 0L
    }

    /**
     * Los limites que se pueden ajustar, con su nombre para la pantalla.
     *
     * La lista esta escrita a mano a proposito: no todos los limites del
     * sistema deberian ser ajustables desde una pantalla, y descubrirlos por
     * reflexion convertiria cualquier constante nueva en una palanca publica
     * sin que nadie lo decida.
     */
    val AJUSTABLES: List<Ajustable> = listOf(
        Ajustable("enviar_mensaje", "Enviar mensajes", "Por persona") { ENVIAR_MENSAJE },
        Ajustable(
            "escribiendo", "Avisos de \"escribiendo\"",
            "No toca la base; el tope evita usarlo como zumbido",
        ) { ESCRIBIENDO },
        Ajustable("crear_grupo", "Crear grupos", "Por persona") { CREAR_GRUPO },
        Ajustable("crear_canal", "Crear canales", "Por persona") { CREAR_CANAL },
        Ajustable("publicar_canal", "Publicar en canales", "Por persona") { PUBLICAR_CANAL },
        Ajustable("buscar", "Buscar", "Por persona") { BUSCAR },
        Ajustable("subir_archivo", "Subir archivos", "Por persona") { SUBIR_ARCHIVO },
        Ajustable(
            "fallos_por_usuario", "Ingresos fallidos por cuenta",
            "Protege una cuenta de que le prueben claves",
        ) { FALLOS_POR_USUARIO },
        Ajustable(
            "fallos_por_ip", "Ingresos fallidos por IP",
            "Holgado a proposito: detras de un NAT comparten IP muchas personas",
        ) { FALLOS_POR_IP },
        Ajustable(
            "pedir_codigo_destino", "Codigos SMS por numero",
            "Cada envio cuesta dinero y molesta a una persona real",
        ) { PEDIR_CODIGO_DESTINO },
        Ajustable("pedir_codigo_ip", "Codigos SMS por IP", "Por red") { PEDIR_CODIGO_IP },
        Ajustable(
            "descubrir", "Descubrir por telefono",
            "La unica ruta que responde si alguien existe",
        ) { DESCUBRIR },
        Ajustable(
            "emitir_vinculacion", "Emitir codigos de vinculacion",
            "Tiene que ser mayor o igual que el tope de dispositivos",
        ) { EMITIR_VINCULACION },
        Ajustable(
            "iniciar_llamada", "Iniciar llamadas",
            "Una llamada hace sonar el telefono de otra persona",
        ) { INICIAR_LLAMADA },
        Ajustable(
            "consumir_vinculacion", "Consumir codigos de vinculacion",
            "Higiene, no defensa: la defensa son los 5 intentos por codigo",
        ) { CONSUMIR_VINCULACION },
        Ajustable(
            "ficha_empresa", "Guardar la ficha de empresa",
            "Solo la rafaga; la rotacion sostenida la corta el cupo diario",
        ) { FICHA_EMPRESA },
        Ajustable(
            "tipo_cuenta", "Cambiar el tipo de cuenta propio",
            "Presupuesto aparte del de la ficha, para no bloquear la salida",
        ) { TIPO_CUENTA },
        Ajustable(
            "enviar_opinion", "Enviar opiniones (rafaga)",
            "El techo real es el cupo diario por persona",
        ) { ENVIAR_OPINION },
        // Clave de usuario. Los cuatro de fallos se ajustan aqui porque son
        // los que deciden cuanto tarda en caer una clave corta: con un ataque
        // en curso se bajan sin desplegar.
        Ajustable(
            "clave_usuario_fallos", "Clave de usuario: fallos de quien intenta",
            "Rafaga por cuenta; quien sabe la clave acierta a la primera",
        ) { CLAVE_FALLOS_QUIEN },
        Ajustable(
            "clave_usuario_fallos_destino", "Clave de usuario: fallos contra un destino",
            "Rafaga por destino: el techo real contra quien tiene muchas cuentas",
        ) { CLAVE_FALLOS_DESTINO },
        Ajustable(
            "clave_usuario_fallos_dia", "Clave de usuario: fallos de quien intenta (cupo diario)",
            "Vive en la base; corta el goteo que respeta la rafaga",
        ) { Cupos.CLAVE_FALLOS_DIA },
        Ajustable(
            "clave_usuario_fallos_destino_dia", "Clave de usuario: fallos contra un destino (cupo diario)",
            "Vive en la base; con 100 al dia, 4 caracteres aguantan decadas",
        ) { Cupos.CLAVE_FALLOS_DESTINO_DIA },
        Ajustable(
            "cambiar_clave_usuario", "Activar o cambiar la propia clave de usuario",
            "Cada cambio calcula un Argon2 de 64 MiB",
        ) { CAMBIAR_CLAVE_USUARIO },
        // Los dos del registro son ajustables por el NAT: el dia que una
        // institucion anuncia la app, toda su gente se registra desde la misma
        // salida a internet, y subir el tope ese dia no puede esperar a un
        // despliegue. Y al reves: con un script en curso, bajarlo tampoco.
        Ajustable(
            "registro_red", "Registros por red (rafaga)",
            "Por IPv4 o /64 de IPv6; cuenta intentos, tambien los rechazados",
        ) { REGISTRO_RED },
        Ajustable(
            "registro_red_dia", "Registros por red (cupo diario)",
            "Vive en la base; subirlo el dia que una institucion se registra en masa",
        ) { Cupos.REGISTROS_POR_RED_DIA },
    )

    class Ajustable(
        val clave: String,
        val etiqueta: String,
        val detalle: String,
        /**
         * El valor por defecto se obtiene LLAMANDO al getter con la cache
         * vacia, no guardando una copia: asi no hay dos fuentes de verdad que
         * se puedan desincronizar cuando alguien cambie el numero del codigo.
         */
        val leer: () -> Regla,
    )

    /**
     * El valor de fabrica de una clave, ignorando la base y sin tocar la cache.
     *
     * Lo segundo es lo importante: ver un valor por defecto no puede tener
     * efectos. Ver [leyendoDefecto].
     */
    fun porDefecto(clave: String): Regla? {
        val a = AJUSTABLES.firstOrNull { it.clave == clave } ?: return null
        leyendoDefecto.set(true)
        return try {
            a.leer()
        } finally {
            leyendoDefecto.set(false)
        }
    }

    // Una marca de tiempo por intento. Se guardan solo las de la ventana viva,
    // asi que la lista de un usuario normal tiene un pun~ado de elementos.
    private val marcas = ConcurrentHashMap<String, ArrayDeque<Long>>()

    /**
     * ¿Puede hacerlo? Cuenta el intento si la respuesta es si.
     *
     * Devuelve los segundos que faltan para poder reintentar, o null si paso.
     * Devolver el tiempo y no solo un booleano es lo que permite responder
     * "espera 12 segundos" en vez de "no", que no le dice nada a nadie.
     */
    fun intentar(clave: String, accion: String, r: Regla): Long? {
        val k = "$accion:$clave"
        val ahora = System.currentTimeMillis()
        val desde = ahora - r.ventana.toMillis()

        val cola = marcas.computeIfAbsent(k) { ArrayDeque() }
        synchronized(cola) {
            while (cola.isNotEmpty() && cola.first() < desde) cola.removeFirst()
            if (cola.size >= r.cuantas) {
                val libera = cola.first() + r.ventana.toMillis()
                return ((libera - ahora) / 1000).coerceAtLeast(1)
            }
            cola.addLast(ahora)
            return null
        }
    }

    /**
     * Version que lanza 429. Es la que usan las rutas.
     *
     * Abre su propia conexion para anotar, y solo cuando el limite salta: el
     * camino normal no toca la base, que es justamente el motivo de tener el
     * contador en memoria. La primera version recibia la conexion de la ruta y
     * como casi ninguna ruta tenia una abierta todavia, se le pasaba null y no
     * se anotaba NADA: el panel contaba cero limites excedidos para siempre.
     *
     * `usuarioId` puede ser null: en el ingreso todavia no hay usuario, y lo
     * unico que se sabe es la IP. Anotarlo sin usuario sigue sirviendo, porque
     * lo que interesa es cuantas veces salto el limite.
     */
    fun exigir(usuarioId: UUID?, clave: String, accion: String, r: Regla) {
        val espera = intentar(clave, accion, r) ?: return

        // Una rafaga aislada es un dedo pesado; la misma rafaga cien veces al
        // dia es otra cosa. Sin registro, las dos se ven igual.
        runCatching {
            Db.tx { c ->
                Seguridad.anotar(
                    c, usuarioId, "limite_excedido",
                    detalle = """{"accion":"$accion","espera_s":$espera}""",
                )
            }
        }
        throw ErrorNegocio(429, "Vas muy rapido. Intenta de nuevo en $espera segundos.")
    }

    /**
     * Mira si queda cupo SIN consumirlo.
     *
     * Hace falta para los limites que cuentan fallos: antes de intentar hay
     * que saber si esta bloqueado, pero el intento solo cuenta si sale mal.
     */
    fun exigirSinContar(clave: String, accion: String, r: Regla) {
        val vivos = compartido(clave, accion, r, contar = false) ?: enMemoria(clave, accion, r)
        if (vivos >= r.cuantas) {
            throw ErrorNegocio(429, "Demasiados intentos fallidos. Espera unos minutos.")
        }
    }

    /** Anota un fallo. No lanza: el error que lo provoco ya se esta lanzando. */
    fun anotarFallo(clave: String, accion: String, r: Regla) {
        // Se anota en LOS DOS sitios cuando hay Redis.
        //
        // No es redundancia: si Redis se cae a mitad de un ataque, el limite
        // no puede quedarse en cero. Con la marca puesta tambien en memoria,
        // la instancia que atiende sigue frenando por su cuenta — mas flojo
        // que antes, pero no abierto de par en par, que es lo que pasaria si
        // el unico contador fuera el que acaba de desaparecer.
        compartido(clave, accion, r, contar = true)
        intentar(clave, accion, r)
    }

    /**
     * El recuento compartido, o `null` si no hay con quien compartirlo.
     *
     * Solo para los limites de FALLO. Ver `Bus.marcasEnVentana` para por que
     * estos no pueden vivir en la memoria de un proceso.
     */
    private fun compartido(clave: String, accion: String, r: Regla, contar: Boolean): Int? =
        Bus.marcasEnVentana("$accion:$clave", r.ventana.toMillis(), contar)?.toInt()

    /** Lo que hay en la memoria de ESTE proceso, sin tocarlo. */
    private fun enMemoria(clave: String, accion: String, r: Regla): Int {
        val cola = marcas["$accion:$clave"] ?: return 0
        val desde = System.currentTimeMillis() - r.ventana.toMillis()
        return synchronized(cola) { cola.count { it >= desde } }
    }

    /** Solo para las pruebas: vuelve a cero. */
    fun olvidarTodo() = marcas.clear()

    /** Cuantos intentos quedan en la ventana. Solo informativo. */
    fun restantes(clave: String, accion: String, r: Regla): Int {
        val cola = marcas["$accion:$clave"] ?: return r.cuantas
        val desde = System.currentTimeMillis() - r.ventana.toMillis()
        synchronized(cola) { return (r.cuantas - cola.count { it >= desde }).coerceAtLeast(0) }
    }
}

// ============================================================
//  En la base: cupos largos
// ============================================================

object Cupos {

    /**
     * Denuncias por dia.
     *
     * Existe por un motivo concreto: denunciar es un arma. Sin cupo, una
     * persona puede abrir cincuenta denuncias contra alguien en una tarde y
     * ahogar la cola de revision hasta que nadie mire ninguna. El cupo no
     * protege al denunciado, protege a la cola.
     */
    const val DENUNCIAS_POR_DIA = 20

    /**
     * Guardados de la ficha de empresa por dia.
     *
     * Este es **el limite que importa** de los dos que tiene la ficha, y el
     * motivo no es la carga: es que rotar el nombre comercial es una forma de
     * evadir la moderacion. Se denuncia una ficha que dice "Banco Nacional",
     * y cuando el moderador abre el caso la ficha dice otra cosa. El cupo pone
     * un techo a cuantas veces al dia puede cambiar el dato que otros leen.
     *
     * Va en la base y no en memoria por la misma razon que las denuncias: un
     * limite diario que se olvida en cada despliegue se evade esperando uno.
     *
     * 40 al dia deja de sobra para montar la ficha, corregirla y retocarla
     * durante semanas; lo que no deja es rotarla como mecanica.
     */
    const val FICHAS_POR_DIA = 40

    /**
     * Opiniones por dia y por persona. Protege la BANDEJA, como el de las
     * denuncias: diez al dia sobran para quien tiene algo que decir y cortan a
     * quien quiere llenarla.
     */
    const val OPINIONES_POR_DIA = 10

    /**
     * Altas por red y por dia. **El limite que de verdad pone techo** a un
     * script que crea cuentas; [Limitador.REGISTRO_RED] solo corta la rafaga.
     *
     * Va en la base por la razon de siempre: un tope diario que se olvida en
     * cada despliegue se evade esperando uno. Y tiene tabla propia,
     * `contador_red`, porque `contador_uso` cuelga de un usuario y al
     * registrarse todavia no hay ninguno.
     *
     * ## El numero, y lo que no puede hacer
     *
     * 2000 es mucho para un script y poco para una institucion el dia que
     * se anuncia la app: una salida a internet de un campus puede tener detras
     * a miles de personas registrandose la misma manana. Por eso es ajustable
     * desde el panel (`registro_red_dia`): ese dia se sube, y con un abuso en
     * curso se baja, sin desplegar. La regresion gasta 277 en una corrida sola
     * y hasta 784 cuando otras sesiones comparten la IP (ver
     * [Limitador.REGISTRO_RED]); `pruebas/correr.mjs` vacia este contador al
     * empezar, igual que vacia los de Redis, para que varias corridas en el
     * mismo dia no se sumen.
     *
     * Lo que NO hace es frenar a quien tiene muchas IPs. Ningun limite por IP
     * lo hace. Contra eso las dos salidas reales son el registro por
     * invitacion (`WTFUCK_REGISTRO=invitacion`) o verificar la atestacion de
     * hardware, que hoy no se verifica. Esto convierte "sin tope" en "un tope
     * por sitio", y nada mas.
     */
    // Holgado a proposito: bajo para cortar el abuso (registros masivos con
    // correos temporales), pero no tanto que rompa una IP compartida (una
    // oficina, un campus). Ajustable desde el panel de Limites sin recompilar.
    val REGISTROS_POR_RED_DIA get() = Limitador.efectiva("registro_red_dia", Regla(10, Duration.ofDays(1)))

    /**
     * Clave de usuario: fallos por dia de quien intenta y contra un destino.
     * La rafaga la cortan [Limitador.CLAVE_FALLOS_QUIEN] y
     * [Limitador.CLAVE_FALLOS_DESTINO]; esto es el techo que no perdona un
     * despliegue.
     *
     * La cuenta del de destino: 33^4 = 1,2 millones de claves de 4 caracteres,
     * a 100 fallos por dia, son unos 16 anos para recorrer la mitad. Con 6
     * caracteres, siglos. Y no depende de cuantas cuentas tenga el atacante.
     *
     * Se cuentan en `contador_uso`, colgados del usuario que intenta o del que
     * recibe: los dos existen, no hace falta tabla nueva.
     */
    val CLAVE_FALLOS_DIA get() = Limitador.efectiva("clave_usuario_fallos_dia", Regla(20, Duration.ofDays(1)))
    val CLAVE_FALLOS_DESTINO_DIA get() =
        Limitador.efectiva("clave_usuario_fallos_destino_dia", Regla(100, Duration.ofDays(1)))

    /**
     * Cuanto lleva la ventana actual, SIN sumar.
     *
     * Para los cupos que cuentan fallos: antes de intentar hay que saber si
     * esta agotado, pero solo un fallo suma. Es la version diaria de
     * [Limitador.exigirSinContar].
     */
    fun leer(c: Connection, usuarioId: UUID, accion: String, ventana: Duration): Int {
        val inicio = redondear(Instant.now(), ventana)
        return c.prepareStatement(
            "SELECT n FROM contador_uso WHERE usuario_id = ? AND accion = ? AND ventana = ?"
        ).use { st ->
            st.setObject(1, usuarioId)
            st.setString(2, accion)
            st.setObject(3, java.sql.Timestamp.from(inicio))
            st.executeQuery().use { rs -> rs.primero { it.getInt(1) } ?: 0 }
        }
    }

    /**
     * Suma uno y devuelve el total de la ventana. Una sola ida a la base:
     * `ON CONFLICT ... RETURNING` hace el insert-o-incrementa y responde con el
     * valor ya actualizado, asi que no hay hueco entre leer y escribir por el
     * que se cuelen dos peticiones a la vez.
     */
    fun sumar(c: Connection, usuarioId: UUID, accion: String, ventana: Duration): Int {
        val inicio = redondear(Instant.now(), ventana)
        return c.prepareStatement(
            """INSERT INTO contador_uso (usuario_id, accion, ventana, n)
               VALUES (?, ?, ?, 1)
               ON CONFLICT (usuario_id, accion, ventana)
                 DO UPDATE SET n = contador_uso.n + 1
               RETURNING n"""
        ).use { st ->
            st.setObject(1, usuarioId)
            st.setString(2, accion)
            st.setObject(3, java.sql.Timestamp.from(inicio))
            st.executeQuery().use { rs -> rs.primero { it.getInt(1) } ?: 1 }
        }
    }

    fun exigir(c: Connection, usuarioId: UUID, accion: String, tope: Int, ventana: Duration) {
        val n = sumar(c, usuarioId, accion, ventana)
        if (n > tope) {
            // El evento va en su PROPIA transaccion (no en `c`): el throw de
            // abajo dispara el ROLLBACK de la transaccion del caller, y si el
            // evento se anotara en `c` se iria con ella y el intento excedido
            // no quedaria registrado. Mismo motivo y mismo patron que
            // exigirPorRed. runCatching: perder el log no debe tapar el 429.
            runCatching {
                Db.tx { cc ->
                    Seguridad.anotar(
                        cc, usuarioId, "limite_excedido",
                        detalle = """{"accion":"$accion","tope":$tope,"ventana_h":${ventana.toHours()}}""",
                    )
                }
            }
            throw ErrorNegocio(429, "Alcanzaste el limite de $tope por ${etiqueta(ventana)}.")
        }
    }

    /**
     * Lo mismo que [exigir], pero por red y sin usuario: para lo que pasa
     * antes de que exista una cuenta.
     *
     * Se suma en una transaccion PROPIA y se confirma siempre, tambien cuando
     * se pasa del tope. Dos motivos:
     *
     *  - Cuenta intentos y no altas, igual que la rafaga. Si se sumara dentro
     *    de la transaccion del alta, un registro que falla despues -un
     *    username tomado- desharia la suma, y el 409 volveria a ser gratis.
     *  - [exigir] anota el evento DENTRO de la transaccion y despues lanza, asi
     *    que el ROLLBACK se lleva el evento con todo lo demas. Aqui el evento
     *    va en su propia transaccion, como hace `Limitador.exigir`.
     *
     * El contador sigue subiendo por encima del tope mientras insistan. No
     * molesta -es una fila- y dice cuanto se insistio.
     */
    fun exigirPorRed(red: String, ip: String?, accion: String, r: Regla) {
        val n = Db.tx { c -> sumarPorRed(c, red, accion, r.ventana) }
        if (n <= r.cuantas) return
        runCatching {
            Db.tx { c ->
                Seguridad.anotar(
                    c, null, "limite_excedido", ip = ip,
                    detalle = """{"accion":"$accion","tope":${r.cuantas},"ventana_h":${r.ventana.toHours()}}""",
                )
            }
        }
        throw ErrorNegocio(429, "Se alcanzo el limite de ${r.cuantas} por ${etiqueta(r.ventana)} desde esta red.")
    }

    fun sumarPorRed(c: Connection, red: String, accion: String, ventana: Duration): Int {
        val inicio = redondear(Instant.now(), ventana)
        return c.prepareStatement(
            """INSERT INTO contador_red (red, accion, ventana, n)
               VALUES (?, ?, ?, 1)
               ON CONFLICT (red, accion, ventana)
                 DO UPDATE SET n = contador_red.n + 1
               RETURNING n"""
        ).use { st ->
            st.setString(1, red)
            st.setString(2, accion)
            st.setObject(3, java.sql.Timestamp.from(inicio))
            st.executeQuery().use { rs -> rs.primero { it.getInt(1) } ?: 1 }
        }
    }

    /** Barre ventanas que ya no le importan a nadie, de los dos contadores. */
    fun barrer(c: Connection, masViejasQue: Duration = Duration.ofDays(2)): Int {
        val limite = java.sql.Timestamp.from(Instant.now().minus(masViejasQue))
        return listOf("contador_uso", "contador_red").sumOf { tabla ->
            c.prepareStatement("DELETE FROM $tabla WHERE ventana < ?").use { st ->
                st.setObject(1, limite)
                st.executeUpdate()
            }
        }
    }

    /**
     * Redondea al inicio de la ventana.
     *
     * Ventanas fijas y no deslizantes: una ventana deslizante exigiria guardar
     * cada intento, y para un limite diario eso son miles de filas por usuario
     * para responder una pregunta que un contador responde igual. El precio es
     * que justo en el cambio de ventana caben dos cupos seguidos; para un
     * limite de 20 denuncias diarias, da igual.
     */
    private fun redondear(t: Instant, ventana: Duration): Instant {
        val s = ventana.seconds.coerceAtLeast(1)
        return Instant.ofEpochSecond(t.epochSecond / s * s)
    }

    private fun etiqueta(v: Duration) = when {
        v.toHours() >= 24 -> "dia"
        v.toHours() >= 1 -> "hora"
        else -> "minuto"
    }
}

// ============================================================
//  Registro de eventos de seguridad
// ============================================================

object Seguridad {

    /**
     * Anota algo que le paso a una cuenta.
     *
     * ## El `runCatching` a secas era una trampa, y costo encontrarla
     *
     * La idea era razonable: un fallo al registrar no deberia tumbar la
     * operacion que se estaba registrando. La implementacion estaba mal, y de
     * una forma que no se ve leyendo el codigo.
     *
     * En Postgres, **cuando una sentencia falla dentro de una transaccion, la
     * transaccion entera queda abortada**. Todo lo que venga despues falla, y un
     * `commit()` sobre una transaccion abortada se convierte en un ROLLBACK
     * silencioso. Asi que atrapar la excepcion aqui no protegia la operacion:
     * la BORRABA, y encima sin ruido. La ruta devolvia 200, el usuario veia su
     * codigo de verificacion en pantalla, y en la base no habia ninguna fila.
     *
     * La forma correcta de tener un efecto opcional dentro de una transaccion
     * ajena es un SAVEPOINT: si esto falla, se deshace SOLO esto y la
     * transaccion sigue viva. Es literalmente para lo que existen.
     */
    fun anotar(
        c: Connection,
        usuarioId: UUID?,
        tipo: String,
        ip: String? = null,
        agente: String? = null,
        detalle: String? = null,
    ) {
        // Si la conexion no esta en transaccion, un savepoint no aplica ni hace
        // falta: un fallo solo afecta a esta sentencia.
        val enTransaccion = runCatching { !c.autoCommit }.getOrDefault(false)
        val punto = if (enTransaccion) runCatching { c.setSavepoint("seguridad") }.getOrNull() else null

        try {
            c.prepareStatement(
                """INSERT INTO evento_seguridad (usuario_id, tipo, ip, agente, detalle)
                   VALUES (?, ?, ?::inet, ?, ?::jsonb)"""
            ).use { st ->
                st.setObject(1, usuarioId)
                st.setString(2, tipo)
                st.setString(3, ipValida(ip))
                st.setString(4, agente?.take(200))
                st.setString(5, detalle)
                st.executeUpdate()
            }
            punto?.let { runCatching { c.releaseSavepoint(it) } }
        } catch (e: Exception) {
            // Se deshace solo esta insercion. La transaccion de afuera sigue.
            if (punto != null) runCatching { c.rollback(punto) }
            org.slf4j.LoggerFactory.getLogger("Seguridad")
                .warn("No se pudo anotar el evento {}: {}", tipo, e.message)
        }
    }

    /**
     * Solo una IP literal, nunca un nombre.
     *
     * `'localhost'::inet` **es un error en Postgres**, no un null. Y
     * `remoteHost` de Ktor puede devolver justamente un nombre: detras de
     * `adb reverse` devolvia "localhost", asi que todo lo que pasaba por el
     * emulador rompia la insercion. Con el savepoint ya no seria grave, pero
     * validar aqui evita el ruido en la bitacora y el trabajo perdido.
     *
     * Se valida con una forma textual y no resolviendo el nombre: resolver
     * seria una consulta de DNS dentro de una transaccion de base de datos.
     */
    fun ipValida(crudo: String?): String? {
        val s = crudo?.trim()?.takeIf { it.isNotEmpty() && it != "unknown" } ?: return null
        val esIpv4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(s) &&
            s.split('.').all { (it.toIntOrNull() ?: 256) <= 255 }
        // IPv6: hexadecimal y dos puntos, incluida la forma comprimida "::1".
        val esIpv6 = s.contains(':') && Regex("""^[0-9a-fA-F:.]+$""").matches(s)
        return if (esIpv4 || esIpv6) s else null
    }

    /**
     * De donde viene una peticion, a partir de `X-Forwarded-For` y de quien
     * abrio la conexion (`par`).
     *
     * ## La version anterior le creia a cualquiera, y eso desarmaba los limites
     *
     * Tomaba la PRIMERA entrada de `X-Forwarded-For`, viniera de donde viniera.
     * Esa entrada la escribe el cliente: nginx con `$proxy_add_x_forwarded_for`
     * (lo que trae `despliegue/nginx-tras-panel.conf`) agrega la IP real AL
     * FINAL y deja intacto lo que el cliente mando delante. El comentario de
     * entonces decia que "en el peor caso alguien se regala su propio cupo, no
     * el de otro", y las dos mitades eran falsas:
     *
     *  - Con una cabecera inventada por peticion, cada intento estrenaba cupo:
     *    ningun limite por IP limitaba nada. Al anadir el limite del registro
     *    eso dejo de ser teorico, porque ese limite es por IP y nada mas.
     *  - Y si se gasta el de otro: poner la IP de salida de un campus en la
     *    cabecera llena SU contador de ingresos fallidos, y deja sin entrar a
     *    todo el campus sin haber tocado ninguna de sus cuentas.
     *
     * ## La regla
     *
     *  1. La cabecera solo cuenta si la conexion viene de un proxy nuestro:
     *     loopback o red privada. Es donde estan en los dos despliegues
     *     documentados (Caddy en la red de Docker, nginx en el anfitrion
     *     entrando por el puerto publicado en 127.0.0.1). Una conexion desde
     *     una IP publica es el cliente mismo, y lo que diga la cabecera es lo
     *     que el quiera.
     *  2. De la cabecera se toma la ULTIMA entrada, que es la que escribio
     *     nuestro proxy con lo que vio. Las anteriores las trajo el cliente.
     *
     * El precio: con DOS proxies en cadena (una CDN delante de nginx) la
     * ultima entrada seria la CDN y todo el mundo compartiria IP. Ese
     * despliegue no existe hoy; el dia que exista, esto es lo que hay que
     * tocar, y docs/09-DESPLIEGUE.md lo dice.
     *
     * Tambien confia en la red privada, y eso supone que nadie llega al
     * servidor directo desde la LAN: si el puerto del servidor quedara abierto
     * dentro de un campus, un alumno con una IP 10.x podria escribir la
     * cabecera. Los dos compose publican el puerto solo en 127.0.0.1 o no lo
     * publican.
     */
    fun ipDeCliente(xForwardedFor: String?, par: String): String {
        if (!esProxyPropio(par)) return par
        return xForwardedFor?.split(",")?.lastOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: par
    }

    private fun esProxyPropio(par: String): Boolean {
        val ip = literal(par) ?: return false
        if (ip.isLoopbackAddress || ip.isSiteLocalAddress || ip.isLinkLocalAddress) return true
        // `isSiteLocalAddress` en IPv6 solo reconoce fec0::/10, que esta en
        // desuso. Las privadas de hoy son las ULA, fc00::/7.
        return ip is java.net.Inet6Address && (ip.address[0].toInt() and 0xFE) == 0xFC
    }

    /**
     * La clave con la que se limita una IP: la direccion si es IPv4, y su /64
     * si es IPv6.
     *
     * Contar IPv6 por direccion no limita nada. A un hogar, un telefono o una
     * VM barata se les asigna un /64 entero —dieciocho trillones de
     * direcciones— y estrenar una por peticion no cuesta nada. El /64 es lo que
     * de verdad identifica "un sitio", igual que una IPv4 detras de un NAT.
     *
     * Una IPv4 escrita en forma IPv6 (`::ffff:1.2.3.4`) cuenta como la IPv4:
     * si no, la misma persona tendria dos cupos segun como se la escriba.
     *
     * Lo que no es una IP literal se devuelve tal cual. Es un unico balde y no
     * da ventaja: el texto no lo elige quien llama, porque la cabecera solo se
     * lee cuando viene de un proxy propio.
     */
    fun redDe(ip: String): String {
        val a = literal(ip) ?: return ip.trim()
        if (a is java.net.Inet4Address) return a.hostAddress
        val b = a.address
        val grupos = (0 until 4).map { i ->
            Integer.toHexString(((b[2 * i].toInt() and 0xFF) shl 8) or (b[2 * i + 1].toInt() and 0xFF))
        }
        return grupos.joinToString(":") + "::/64"
    }

    /**
     * Una IP literal como `InetAddress`, sin resolver nombres.
     *
     * `InetAddress.getByName` con un literal no consulta el DNS, pero con un
     * nombre SI. Por eso pasa primero por [ipValida], que solo deja pasar
     * digitos, puntos, hexadecimal y dos puntos: un nombre no llega aqui.
     */
    private fun literal(s: String): java.net.InetAddress? {
        val v = ipValida(s) ?: return null
        return runCatching { java.net.InetAddress.getByName(v) }.getOrNull()
    }

    /**
     * Lo que le paso a MI cuenta. Solo el dueno lo pide, y por eso no incluye
     * nada de moderacion: quien te denuncio no es un evento de tu cuenta, es
     * una decision sobre ti que vive en `auditoria`.
     *
     * La IP se lee con `host()` y no con `::text`: Postgres normaliza un `inet`
     * a `10.0.0.7/32`, y la mascara de un host suelto es ruido para quien esta
     * mirando desde donde entraron a su cuenta.
     */
    fun mios(c: Connection, usuarioId: UUID, limite: Int = 50): List<EventoSeguridad> =
        c.prepareStatement(
            """SELECT tipo, host(ip), agente, detalle::text,
                      (EXTRACT(EPOCH FROM creado_en) * 1000)::bigint
               FROM evento_seguridad
               WHERE usuario_id = ?
               ORDER BY creado_en DESC
               LIMIT ?"""
        ).use { st ->
            st.setObject(1, usuarioId)
            st.setInt(2, limite.coerceIn(1, 200))
            st.executeQuery().use { rs ->
                rs.mapear {
                    EventoSeguridad(
                        tipo = it.getString(1),
                        ip = it.getString(2),
                        agente = it.getString(3),
                        detalle = it.getString(4),
                        cuando = it.getLong(5),
                    )
                }
            }
        }
}
