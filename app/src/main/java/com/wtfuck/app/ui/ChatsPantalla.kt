package com.wtfuck.app.ui

import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import com.wtfuck.app.datos.Media
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.*
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.Crossfade
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.TransporteCerca
import com.wtfuck.app.datos.ApiCliente
import com.wtfuck.app.datos.ChatFila
import com.wtfuck.app.datos.ResultadoBusqueda
import com.wtfuck.app.datos.EstadoConexion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.EstadoEnvio
import com.wtfuck.protocol.PreferenciasChat
import kotlinx.coroutines.launch
import com.wtfuck.app.ui.theme.TextoSobreAcento
import com.wtfuck.protocol.DuracionChat
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.filled.Timer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsPantalla(
    /**
     * Abrir una conversacion. Recibe el TIPO porque un canal no se abre como
     * un chat: tiene su propia pantalla, donde publicar y leer son papeles
     * distintos. Decidirlo aqui evita que la pantalla de chat tenga que
     * disfrazarse de canal.
     */
    onAbrir: (String, String) -> Unit,
    /**
     * Abrir un chat SALTANDO a un mensaje. Lo usa el aviso de "no se envio".
     *
     * Aparte de [onAbrir] y no un tercer argumento suyo porque es un gesto
     * distinto: los seis sitios que abren un chat no quieren saltar a nada, y
     * anadirles un parametro vacio seria pedirles que decidan algo que no les
     * toca.
     */
    onAbrirEnMensaje: (conversacionId: String, mensajeId: String) -> Unit = { _, _ -> },
    /**
     * Ir al perfil. Sigue aqui porque tocar tu propia foto es el gesto que la
     * gente ya trae aprendido, aunque ahora el perfil tambien sea una pestaña.
     */
    onPerfil: () -> Unit,
    onCanales: () -> Unit,
    /** Crear un canal se hace en la pestaña Canales; esto la abre pidiendolo. */
    onNuevoCanal: () -> Unit = {},
    /** La libreta, que salio de la barra de abajo. */
    onContactos: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** Las listas de difusion. Ver `DifusionesPantalla`. */
    onDifusiones: () -> Unit = {},
    /** Ir a la copia de seguridad, desde el aviso que empuja a activarla. */
    onCopiaSeguridad: () -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as WtfuckApp
    var cercaAbierto by remember { mutableStateOf(false) }
    val cercaEstado by app.repo.cerca.estado.collectAsStateWithLifecycle()
    val ambito = rememberCoroutineScope()
    val abridor = rememberAbridorDeDirectas()
    // Escanear el QR del enlace de alguien. Ver `HojaContactoPorEnlace`.
    var escaneandoEnlace by remember { mutableStateOf(false) }
    var enlaceLeido by remember { mutableStateOf<String?>(null) }
    if (escaneandoEnlace) {
        EscanerQr(
            onCodigo = { texto ->
                if (escaneandoEnlace) {
                    escaneandoEnlace = false
                    val c = com.wtfuck.app.datos.EnlaceDeContacto.codigoDe(texto)
                    if (c == null) {
                        Toast.makeText(app, "Ese código no es un enlace de wtfuck.", Toast.LENGTH_SHORT).show()
                    } else {
                        enlaceLeido = c
                    }
                }
            },
            onCerrar = { escaneandoEnlace = false },
            titulo = "Escanear un enlace",
            explicacion = "Apunta al QR de la otra persona: está en su Perfil, en \"Mi enlace y QR\".",
            ayuda = null,
        )
    }
    enlaceLeido?.let { c ->
        HojaContactoPorEnlace(
            codigo = c,
            onCerrar = { enlaceLeido = null },
            onAbrirChat = { onAbrir(it, "directa") },
        )
    }
    val contextoLista = LocalContext.current

    // Los estados (modulo O) tienen su pantalla en Social. Aqui vuelven solo
    // como la barra de arriba, y se puede apagar: ver `Ajustes.barraEstados`.
    // Apagada, ni se consulta la base ni se le pregunta nada al servidor.
    val conBarra = app.ajustes.barraEstados
    val yo = app.sesion.username.orEmpty()
    val puertaEstados = rememberPuertaEstados()
    val flujoHistorias = remember(conBarra) {
        if (conBarra) app.repo.historias() else kotlinx.coroutines.flow.flowOf(emptyList())
    }
    // Arranca con lo ultimo que vio la barra y no con una lista vacia: al
    // volver a la pestaña, la lista se compondria un instante sin barra, la
    // posicion guardada caeria un chat mas abajo y la barra llegaria despues.
    val historias by flujoHistorias.collectAsStateWithLifecycle(
        if (conBarra) historiasDeLaBarra.takeIf { it.first == yo }?.second.orEmpty() else emptyList()
    )
    SideEffect { if (conBarra) historiasDeLaBarra = yo to historias }
    LaunchedEffect(conBarra) {
        if (conBarra && tocaSincronizarBarra(ultimaSincronizacionBarra, System.currentTimeMillis())) {
            ultimaSincronizacionBarra = System.currentTimeMillis()
            app.repo.sincronizarHistorias()
        }
    }
    // Los borradores de estados vencidos se van aunque nadie abra el editor.
    // `podar` se limita solo a una vez por hora.
    LaunchedEffect(Unit) { app.repo.borradores.podar() }

    var verArchivados by rememberSaveable { mutableStateOf(false) }
    // Empujar la copia de seguridad: la unica red real contra perder el
    // historial local (que vive solo en el telefono). Se muestra si no hay
    // copia activa y no se descarto antes.
    val prefsUi = remember {
        contextoLista.getSharedPreferences("wtfuck_ui", android.content.Context.MODE_PRIVATE)
    }
    var avisoCopia by remember {
        mutableStateOf(
            !com.wtfuck.app.datos.CopiaAutomatica.Config(contextoLista).activa &&
                !prefsUi.getBoolean("copia_aviso_off", false)
        )
    }
    var filtro by rememberSaveable { mutableStateOf(Filtro.TODOS) }
    // Carpetas: ver `Carpetas`. Si hay una elegida, manda sobre `filtro`.
    val carpetas by app.repo.carpetas.collectAsStateWithLifecycle(emptyList())
    val enCarpetas by app.repo.chatsEnCarpetas.collectAsStateWithLifecycle(emptyList())
    var carpetaElegida by rememberSaveable { mutableStateOf<String?>(null) }
    // La elegida puede haberse borrado: entonces no hay ninguna elegida.
    val carpetaSel = carpetaElegida?.takeIf { id -> carpetas.any { it.id == id } }
    var hojaCarpetas by remember { mutableStateOf(false) }
    var verPendientes by remember { mutableStateOf(false) }
    var verDestacados by remember { mutableStateOf(false) }
    var carpetasDe by remember { mutableStateOf<String?>(null) }

    // `null` hasta que la base conteste: "todavia no se" no es "no tienes
    // chats". Con `emptyList()` de valor inicial, un arranque lento -un
    // emulador recien encendido, la maquina ahogada- pintaba el estado vacio
    // como si el historial no existiera. Ver `estadoLista`.
    val activosLeidos by app.repo.conversaciones.collectAsStateWithLifecycle<List<ChatFila>?>(null)
    val archivadosLeidos by app.repo.archivadas.collectAsStateWithLifecycle<List<ChatFila>?>(null)
    val activos = activosLeidos.orEmpty()
    val archivados = archivadosLeidos.orEmpty()
    val nArchivados by app.repo.cuantosArchivados.collectAsStateWithLifecycle(0)
    val chatsLeidos = if (verArchivados) archivadosLeidos else activosLeidos
    val chats = chatsLeidos.orEmpty()
    // Con gracia: una caida no se anuncia hasta que dura un par de segundos, asi
    // el reenganche normal al desbloquear el telefono no parpadea "sin conexion".
    val conexion = estadoConGracia(app.repo.estadoConexion.collectAsStateWithLifecycle().value)
    val enCola by app.repo.tamanoCola.collectAsStateWithLifecycle(0)
    val fallidos by app.repo.tamanoFallidos.collectAsStateWithLifecycle(0)
    val convsConFallidos by app.repo.conversacionesConFallidos
        .collectAsStateWithLifecycle(emptyList())

    /**
     * Abre el chat donde quedo un mensaje sin enviar, en el mensaje.
     *
     * Con nombre y no como lambda dentro del argumento: `ambito.launch`
     * devuelve un `Job`, asi que la lambda quedaba de tipo `() -> Job` y hacia
     * falta un `Unit` colgando al final para corregirlo. Un `Unit` suelto es
     * justo lo que el compilador marca como "expresion sin usar", y tenia
     * razon: no es lo que se queria decir.
     */
    fun irAlFallo(c: com.wtfuck.app.datos.ChatFila) {
        ambito.launch {
            val m = app.repo.primerFallidoDe(c.id)
            // Al mensaje si se sabe cual; si no, al chat, que ya es mucho
            // mejor que nada.
            if (m != null) onAbrirEnMensaje(c.id, m) else onAbrir(c.id, c.tipo)
        }
    }
    val perfil by app.repo.miPerfil.collectAsStateWithLifecycle()

    // La barra se arma aqui y no dentro del item: sin estados vivos sale al
    // instante (`FilaBarra.VACIA`) sin recorrer los chats, y con estados
    // recorre la lista una vez por cambio, no por fotograma. Ver `BarraEstados`.
    val filaBarra = remember(historias, activos, perfil?.avatarVersion, yo) {
        if (historias.isEmpty()) FilaBarra.VACIA
        else filaBarraEstados(
            historias = historias,
            yo = yo,
            ahora = System.currentTimeMillis(),
            nombres = nombresDeAutores(activos),
            fotos = fotosDeAutores(activos, yo, perfil?.avatarVersion),
        )
    }

    var mostrarNueva by remember { mutableStateOf(false) }
    var menuAbierto by remember { mutableStateOf(false) }
    var accionesDe by remember { mutableStateOf<ChatFila?>(null) }
    var arrancarEnGrupo by remember { mutableStateOf(false) }
    var busqueda by rememberSaveable { mutableStateOf("") }
    var errorDialogo by remember { mutableStateOf<String?>(null) }
    var denunciando by remember { mutableStateOf<ChatFila?>(null) }
    var enviandoDenuncia by remember { mutableStateOf(false) }
    var denunciaHecha by remember { mutableStateOf(false) }

    // Solo en la vista principal: dentro de Archivados, de una carpeta, de un
    // filtro o de una busqueda se esta buscando algo concreto, y la barra
    // seria ruido encima de eso.
    val barraEnLista = conBarra && filaBarra.visible && !verArchivados && busqueda.isBlank() &&
        carpetaSel == null && filtro == Filtro.TODOS
    val listaChats = rememberLazyListState()
    // La barra aparece ARRIBA de lo que ya se esta viendo -los estados llegan
    // medio segundo despues que los chats, o alguien publica con la lista
    // abierta- y la lista conserva su posicion por clave: quien estaba
    // arriba del todo se quedaba mirando el primer chat con la barra tapada
    // por encima. Si estaba arriba, se sube a mostrarla; si habia bajado, no
    // se le mueve la lista bajo el dedo.
    LaunchedEffect(barraEnLista) {
        if (!barraEnLista) return@LaunchedEffect
        withFrameNanos { }
        if (listaChats.firstVisibleItemIndex <= 1 && listaChats.firstVisibleItemScrollOffset == 0) {
            listaChats.scrollToItem(0)
        }
    }

    /**
     * Los chats marcados. Vacio = modo normal.
     *
     * Con `listSaver` y no con `remember` a secas: girar el telefono en mitad
     * de una seleccion de doce chats y encontrarsela vacia es de las cosas que
     * mas molestan, y cuesta tres lineas evitarlo.
     */
    var seleccion by rememberSaveable(
        saver = listSaver<MutableState<Set<String>>, String>(
            save = { it.value.toList() },
            restore = { mutableStateOf(it.toSet()) },
        ),
    ) { mutableStateOf(emptySet<String>()) }
    var confirmarBorrado by remember { mutableStateOf(false) }
    /** El menu de creacion desplegado. Ver [MenuDeCreacion]. */
    var creando by remember { mutableStateOf(false) }

    // Salir de la seleccion con Atras, antes de que Atras signifique otra cosa.
    // Sin esto, el gesto natural para "me arrepenti" cierra la pestaña.
    BackHandler(enabled = seleccion.isNotEmpty()) { seleccion = emptySet() }
    BackHandler(enabled = seleccion.isEmpty() && creando) { creando = false }

    LaunchedEffect(Unit) {
        app.repo.cerrarChat()
        app.repo.cargarMiPerfil()
        app.repo.sincronizar()
    }

    // El filtro decide QUE lista se mira; el buscador, que parte de esa lista.
    // En ese orden: buscar dentro de "No leidos" es util, filtrar un resultado
    // de busqueda no.
    val filtrados = remember(chats, filtro, verArchivados, carpetaSel, enCarpetas) {
        if (verArchivados) chats
        else if (carpetaSel != null) {
            val ids = enCarpetas.filter { it.carpetaId == carpetaSel }.map { it.conversacionId }.toSet()
            chats.filter { it.id in ids }
        } else when (filtro) {
            Filtro.TODOS -> chats
            Filtro.SIN_LEER -> chats.filter { it.sinLeer }
            Filtro.GRUPOS -> chats.filter { it.tipo == "grupo" }
        }
    }

    val visibles = remember(filtrados, busqueda) {
        if (busqueda.isBlank()) filtrados
        else filtrados.filter {
            it.titulo.contains(busqueda, true) ||
                it.nombre.contains(busqueda, true) ||
                it.ultimoTexto.orEmpty().contains(busqueda, true)
        }
    }

    /**
     * Mensajes que coinciden, de TODOS los chats.
     *
     * Con rebote de 250 ms: la consulta recorre la tabla entera -`LIKE '%x%'`
     * no puede usar indice- y lanzarla en cada tecla haria una busqueda
     * completa por letra escrita.
     *
     * Se relanza tambien al cambiar `chats` NO: solo depende de la consulta.
     * Un mensaje nuevo mientras se busca no deberia reordenar los resultados
     * bajo el dedo.
     */
    var resultados by remember { mutableStateOf<List<ResultadoBusqueda>>(emptyList()) }
    var buscandoMensajes by remember { mutableStateOf(false) }
    LaunchedEffect(busqueda) {
        val q = busqueda.trim()
        if (q.length < 2) {
            resultados = emptyList()
            buscandoMensajes = false
            return@LaunchedEffect
        }
        buscandoMensajes = true
        kotlinx.coroutines.delay(250)
        resultados = app.repo.buscarEnTodo(q)
        buscandoMensajes = false
    }

    // Los chats marcados, como objetos. Se resuelve una vez y no por boton: la
    // barra contextual necesita saber si TODOS estan fijados, si TODOS estan
    // silenciados, etc., para decidir si ofrece poner o quitar.
    val marcados = remember(visibles, chats, seleccion) {
        chats.filter { it.id in seleccion }
    }
    // Si una seleccion se queda sin chats -se archivaron, se borraron- hay que
    // salir del modo: una barra contextual sobre cero elementos no tiene que
    // hacer, y deja la pantalla sin buscador ni filtros sin motivo.
    LaunchedEffect(marcados.isEmpty(), seleccion.isEmpty()) {
        if (seleccion.isNotEmpty() && marcados.isEmpty()) seleccion = emptySet()
    }

    /** Aplica la misma preferencia a todo lo marcado y sale del modo. */
    fun aTodos(hacer: suspend (ChatFila) -> Unit) {
        val lote = marcados
        seleccion = emptySet()
        ambito.launch {
            // En serie y no en paralelo: son pocas y cada una es una escritura
            // en el servidor. Un `map { async { } }` sobre cincuenta chats
            // abriria cincuenta peticiones a la vez para ahorrar medio segundo.
            lote.forEach { c -> runCatching { hacer(c) }.onFailure { errorDialogo = it.message } }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = BgBase,
        topBar = {
            // En modo seleccion la barra normal se sustituye entera: el
            // buscador y los filtros no sirven mientras se opera sobre un lote,
            // y dejarlos invita a tocarlos y perder la seleccion.
            if (seleccion.isNotEmpty()) {
                val lote = loteDe(marcados)
                BarraSeleccion(
                    cuantos = lote.cuantos,
                    todosFijados = lote.todosFijados,
                    todosSilenciados = lote.todosSilenciados,
                    todosLeidos = lote.todosLeidos,
                    enArchivados = verArchivados,
                    unoSolo = lote.unoSolo,
                    onCerrar = { seleccion = emptySet() },
                    onFijar = { v -> aTodos { app.repo.preferencias(it.id, PreferenciasChat(fijado = v)) } },
                    onSilenciar = { v ->
                        aTodos {
                            app.repo.preferencias(
                                it.id, PreferenciasChat(silenciarMinutos = if (v) -1 else 0),
                            )
                        }
                    },
                    onArchivar = { v -> aTodos { app.repo.preferencias(it.id, PreferenciasChat(archivado = v)) } },
                    onLeidas = { leer ->
                        val lote = marcados
                        seleccion = emptySet()
                        ambito.launch {
                            lote.forEach {
                                // `marcarLeidaLocal` y no `abrirChat`: baja
                                // el globo sin mandar acuse de lectura. Nadie
                                // leyo nada, y decir que si es mentirle a la
                                // otra persona sobre el unico dato que esa
                                // confirmacion aporta.
                                if (leer) app.repo.marcarLeidaLocal(it.id)
                                else app.repo.marcarNoLeida(it.id)
                            }
                        }
                    },
                    onEliminar = { confirmarBorrado = true },
                    onMas = { c -> seleccion = emptySet(); accionesDe = c },
                )
            } else {
            Column {
                // Cabecera de cristal: titulo centrado y un boton redondo y
                // translucido a cada lado, sobre el mismo fondo que la lista.
                // Antes la barra tenia su propio color y una raya debajo, y
                // partia la pantalla en dos: arriba "la app", abajo "los
                // chats". Ahora es una sola superficie y los botones flotan.
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = BgBase),
                    navigationIcon = {
                        if (verArchivados) {
                            BotonCristal(onClick = { verArchivados = false }, descripcion = "Volver") {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack, null,
                                    tint = TextoPrimario, modifier = Modifier.size(21.dp),
                                )
                            }
                        } else {
                            // Tocar tu propia foto abre tu perfil. Es el gesto
                            // que la gente ya conoce de otras apps de mensajeria.
                            BotonCristal(onClick = onPerfil, descripcion = "Mi perfil") {
                                Avatar(
                                    nombre = perfil?.nombreMostrado?.ifBlank { null }
                                        ?: app.sesion.username.orEmpty(),
                                    url = ApiCliente.urlImagen(
                                        app.sesion.username.orEmpty(), "avatar",
                                        perfil?.avatarVersion ?: 0L,
                                    ),
                                    tamano = 34.dp,
                                )
                            }
                        }
                    },
                    title = {
                        if (verArchivados) {
                            Text(
                                "Archivados", color = TextoPrimario,
                                fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            Text(
                                "wtfuck", fontWeight = FontWeight.Bold, color = Cian,
                                fontSize = 20.sp, letterSpacing = 0.3.sp,
                            )
                        }
                    },
                    actions = {
                        // Menu de tres puntos. Cerrar sesion NO esta aqui: vive
                        // dentro del perfil, para que no se toque por accidente.
                        BotonCristal(onClick = { menuAbierto = true }, descripcion = "Más opciones") {
                            Icon(
                                Icons.Filled.MoreVert, null,
                                tint = TextoPrimario, modifier = Modifier.size(21.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuAbierto,
                            onDismissRequest = { menuAbierto = false },
                            containerColor = BgElev,
                        ) {
                            // Crear ya no esta aqui: esta en el boton de
                            // abajo, que lo dice con todas las letras. Dos
                            // caminos al mismo sitio solo obligan a decidir
                            // cual es el bueno, y era la misma razon por la
                            // que "Canales" y "Mi perfil" se fueron a las
                            // pestañas.
                            //
                            // Lo que SI hace falta aqui es esto: mantener
                            // pulsado no se descubre solo. Es el gesto que
                            // usan las apps de mensajeria para seleccionar y
                            // no lo anuncia ninguna, asi que quien no lo sabe
                            // no lo encuentra nunca.
                            OpcionMenu("Seleccionar chats", Icons.Filled.DoneAll) {
                                menuAbierto = false
                                visibles.firstOrNull()?.let { seleccion = setOf(it.id) }
                            }
                            HorizontalDivider(color = Slate.copy(alpha = 0.3f))
                            // Mensajeria sin internet (modulo AZ). Vive aqui y
                            // no en Ajustes porque no es una preferencia: se
                            // enciende en un momento y en un sitio —sin senal,
                            // con la otra persona enfrente— y se apaga al salir.
                            OpcionMenu(
                                if (cercaEstado == TransporteCerca.Estado.APAGADO) "Modo cerca"
                                else "Modo cerca · activo",
                                Icons.Filled.Bluetooth,
                            ) {
                                menuAbierto = false
                                cercaAbierto = true
                            }
                            OpcionMenu("Mensajes destacados", Icons.Filled.Star) {
                                menuAbierto = false
                                verDestacados = true
                            }
                            OpcionMenu("Listas de difusión", Icons.Filled.Campaign) {
                                menuAbierto = false
                                onDifusiones()
                            }
                            OpcionMenu("Carpetas", Icons.Filled.Folder) {
                                menuAbierto = false
                                hojaCarpetas = true
                            }
                            OpcionMenu("Actualizar", Icons.Filled.Refresh) {
                                menuAbierto = false
                                ambito.launch { app.repo.sincronizar(); app.repo.despachar() }
                            }
                        }
                    },
                )
                BarraEstado(
                    conexion = conexion,
                    enCola = enCola,
                    fallidos = fallidos,
                    // El nombre del chat, para que el aviso diga DONDE. Se
                    // busca en la lista que ya esta cargada: un chat que no
                    // este ahi no tiene nombre que mostrar y el aviso se queda
                    // generico, que es mejor que inventar uno.
                    dondeFallo = convsConFallidos.singleOrNull()?.let { id ->
                        chats.firstOrNull { it.id == id }?.let { c ->
                            // "a joaquin" y "en Equipo seguridad". Un mensaje
                            // se le manda A una persona y se manda EN un
                            // grupo; la preposicion equivocada se nota al
                            // leer aunque nadie sepa decir por que.
                            val preposicion = if (c.tipo == "directa") "a" else "en"
                            "$preposicion ${c.titulo}"
                        }
                    },
                    // Si el chat no esta en la lista cargada no hay a donde
                    // ir, y el aviso se queda sin toque en vez de llevar a
                    // una pantalla vacia.
                    onIrAlFallo = convsConFallidos.firstOrNull()
                        ?.let { id -> chats.firstOrNull { it.id == id } }
                        ?.let { c -> { irAlFallo(c) } },
                    onVerPendientes = { verPendientes = true },
                )
                BuscadorChats(busqueda) { busqueda = it }
                // Dentro de Archivados no hay filtros: es ya una lista aparte.
                if (!verArchivados) {
                    PestanasFiltro(
                        filtro = filtro,
                        onCambio = { filtro = it; carpetaElegida = null },
                        sinLeer = chats.count { it.sinLeer },
                        grupos = chats.count { it.tipo == "grupo" },
                        carpetas = carpetas,
                        carpetaSel = carpetaSel,
                        onCarpeta = { carpetaElegida = it },
                    )
                }
            }
            }
        },
        floatingActionButton = {
            // El boton dejo de ser un "+" suelto.
            //
            // Un "+" no dice que crea, y aqui se pueden crear tres cosas
            // distintas: una conversacion, un grupo y una historia. El "+"
            // hacia SOLO la primera, y las otras dos vivian escondidas —una en
            // el menu de tres puntos, la otra en un circulo de la fila de
            // historias— asi que la accion mas visible de la pantalla era la
            // que menos falta hacia descubrir.
            //
            // Ahora es un boton redondo (se lee "Nuevo") y despliega las tres. Ver [MenuDeCreacion].
            //
            // No aparece en modo seleccion: crear algo nuevo no tiene nada que
            // ver con operar sobre lo que ya hay, y el boton taparia la lista
            // justo cuando hay que verla entera.
            if (seleccion.isEmpty()) {
                MenuDeCreacion(
                    abierto = creando,
                    onAbrir = { creando = it },
                    onConversacion = { arrancarEnGrupo = false; mostrarNueva = true },
                    onGrupo = { arrancarEnGrupo = true; mostrarNueva = true },
                    onCanal = onNuevoCanal,
                    onContactos = onContactos,
                    onEscanear = { escaneandoEnlace = true },
                    onNota = {
                        ambito.launch {
                            runCatching { app.repo.abrirNotaParaMi() }
                                .onSuccess { onAbrir(it, "notas") }
                                .onFailure {
                                    Toast.makeText(
                                        app, "No se pudo abrir la nota: ${it.message}", Toast.LENGTH_SHORT,
                                    ).show()
                                }
                        }
                    },
                )
            }
        },
    ) { pad ->
      // El padding del Scaffold va UNA sola vez, aqui. Aplicarlo tambien
      // dentro deja la lista corrida: el hueco de la barra inferior se
      // reservaria dos veces y los chats se irian al fondo de la pantalla.
      Column(Modifier.fillMaxSize().padding(pad)) {
        when {
            // Sin cartel ni ruedita: la base local contesta en milisegundos
            // casi siempre, y un aviso que parpadea en cada arranque es peor
            // que un instante en blanco.
            estadoLista(chatsLeidos) == EstadoLista.CARGANDO -> Unit
            chats.isEmpty() -> Vacio(
                "Todavía no tienes conversaciones",
                "Toca el botón redondo de abajo y escribe el usuario de alguien.",
            )
            // Tambien hay que mirar los MENSAJES: buscar una palabra que solo
            // esta dentro de una conversacion no es "sin resultados".
            busqueda.isNotBlank() && visibles.isEmpty() && resultados.isEmpty() &&
                !buscandoMensajes -> Vacio(
                "Sin resultados",
                "Nada coincide con \"$busqueda\".",
            )
            // Un filtro vacio no es un error: decir "no hay sin leer" es una
            // respuesta, y es distinta de "no tienes conversaciones".
            visibles.isEmpty() && carpetaSel != null -> Vacio(
                "Carpeta vacía",
                "Agrega chats desde el menú de cada chat, o editando la carpeta en ⋮ → Carpetas.",
            )
            visibles.isEmpty() -> Vacio(
                when (filtro) {
                    Filtro.SIN_LEER -> "Todo leido"
                    Filtro.GRUPOS -> "Ningún grupo"
                    Filtro.TODOS -> "Nada por aquí"
                },
                when (filtro) {
                    Filtro.SIN_LEER -> "No te queda nada pendiente."
                    Filtro.GRUPOS -> "Crea uno con el botón redondo de abajo."
                    Filtro.TODOS -> "Toca el botón redondo de abajo para empezar."
                },
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                state = listaChats,
                // Hueco al final para el boton flotante.
                //
                // Sin esto la ultima conversacion queda DEBAJO del boton
                // flotante y no se puede abrir: la lista termina justo donde el
                // boton empieza. Con pocos chats no se nota porque la lista no
                // llega hasta abajo.
                contentPadding = PaddingValues(bottom = 88.dp),
            ) {
                if (barraEnLista) {
                    item(key = "barra-estados", contentType = "barra-estados") {
                        BarraEstados(
                            fila = filaBarra,
                            miNombre = perfil?.nombreMostrado?.ifBlank { null } ?: yo,
                            onMiEstado = { puertaEstados.ver(yo) },
                            onNuevo = { puertaEstados.crear() },
                            onAbrir = { puertaEstados.ver(it) },
                        )
                        HorizontalDivider(color = Slate.copy(alpha = 0.25f))
                    }
                }
                if (avisoCopia && busqueda.isBlank()) {
                    item {
                        Surface(
                            color = Ambar.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    "Activá la copia de seguridad",
                                    style = MaterialTheme.typography.titleSmall, color = TextoPrimario,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tus mensajes viven solo en este teléfono. Si lo cambiás, " +
                                        "reinstalás la app o recuperás la cuenta, sin una copia se pierden.",
                                    style = MaterialTheme.typography.bodySmall, color = TextoSecundario,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = onCopiaSeguridad) { Text("Activar", color = Cian) }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = {
                                        avisoCopia = false
                                        prefsUi.edit().putBoolean("copia_aviso_off", true).apply()
                                    }) { Text("Ahora no", color = TextoSecundario) }
                                }
                            }
                        }
                    }
                }
                if (!verArchivados && nArchivados > 0) {
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { verArchivados = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Archive, null, tint = TextoSecundario, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(14.dp))
                            Text("Archivados", style = MaterialTheme.typography.bodyLarge, color = TextoSecundario)
                            Spacer(Modifier.weight(1f))
                            Text("$nArchivados", style = MaterialTheme.typography.labelSmall, color = TextoTerciario)
                        }
                        HorizontalDivider(color = Slate.copy(alpha = 0.25f))
                    }
                }
                // Cabecera solo cuando hay busqueda Y ademas hay mensajes:
                // poner "Chats" siempre anadiria ruido a la pantalla normal.
                if (busqueda.isNotBlank() && resultados.isNotEmpty() && visibles.isNotEmpty()) {
                    item { Encabezado("Chats") }
                }
                items(visibles, key = { it.id }) { c ->
                    FilaChat(
                        c,
                        app.sesion.username.orEmpty(),
                        // En modo seleccion, tocar marca y desmarca. Abrir el
                        // chat con un toque mientras se selecciona es la forma
                        // mas rapida de perder una seleccion larga.
                        onClick = {
                            if (seleccion.isEmpty()) onAbrir(c.id, c.tipo)
                            else seleccion = if (c.id in seleccion) seleccion - c.id
                                             else seleccion + c.id
                        },
                        // Mantener pulsado ENTRA en seleccion en vez de abrir
                        // la hoja de acciones. La hoja no se pierde: con un
                        // solo chat marcado, la barra ofrece "Mas".
                        onMantener = { seleccion = seleccion + c.id },
                        marcado = c.id in seleccion,
                        enSeleccion = seleccion.isNotEmpty(),
                    )
                    HorizontalDivider(
                        color = Slate.copy(alpha = 0.25f),
                        modifier = Modifier.padding(start = 78.dp),
                    )
                }

                // --- mensajes encontrados en cualquier chat ---------------
                if (resultados.isNotEmpty()) {
                    item { Encabezado("Mensajes") }
                    items(resultados, key = { "m-" + it.id }) { r ->
                        FilaResultado(
                            r = r,
                            consulta = busqueda,
                            miUsuario = app.sesion.username.orEmpty(),
                            onClick = { onAbrirEnMensaje(r.conversacionId, r.id) },
                        )
                        HorizontalDivider(
                            color = Slate.copy(alpha = 0.25f),
                            modifier = Modifier.padding(start = 78.dp),
                        )
                    }
                    if (resultados.size >= 200) {
                        // El limite de la consulta. Decirlo es la diferencia
                        // entre "no hay mas" y "hay mas, afina la busqueda".
                        item {
                            Text(
                                "Se muestran los 200 mensajes más recientes. Escribe algo " +
                                    "más concreto para acotar.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextoTerciario,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
      }
    }

    // El visor, el editor con su borrador y "quien lo vio", los mismos de
    // Social. Sin barra no hay desde donde abrirlos, y no se componen.
    if (conBarra) CapaEstados(puertaEstados, historias, yo)

    if (hojaCarpetas) HojaCarpetas(onCerrar = { hojaCarpetas = false })
    if (verDestacados) {
        HojaDestacados(
            onIr = { conv, m -> verDestacados = false; onAbrirEnMensaje(conv, m.id) },
            onCerrar = { verDestacados = false },
        )
    }
    if (verPendientes) {
        HojaPendientes(
            onCerrar = { verPendientes = false },
            onAbrirChat = { id -> verPendientes = false; chats.firstOrNull { it.id == id }?.let { onAbrir(it.id, it.tipo) } },
        )
    }
    carpetasDe?.let { id -> ElegirCarpetas(id, onCerrar = { carpetasDe = null }) }

    accionesDe?.let { chat ->
        HojaAccionesChat(
            chat = chat,
            onCerrar = { accionesDe = null },
            onSilenciar = { min ->
                accionesDe = null
                ambito.launch {
                    runCatching { app.repo.preferencias(chat.id, PreferenciasChat(silenciarMinutos = min)) }
                        .onFailure { errorDialogo = it.message }
                }
            },
            onNoLeida = {
                accionesDe = null
                // Local y nada mas: el servidor no tiene por que saber que
                // dejaste un chat pendiente de leer, y con multi-dispositivo
                // la marca es de ESTE aparato -es donde la vas a ver-.
                ambito.launch { app.repo.marcarNoLeida(chat.id) }
            },
            onArchivar = { v ->
                accionesDe = null
                ambito.launch {
                    runCatching { app.repo.preferencias(chat.id, PreferenciasChat(archivado = v)) }
                        .onFailure { errorDialogo = it.message }
                }
            },
            onFijar = { v ->
                accionesDe = null
                ambito.launch {
                    runCatching { app.repo.preferencias(chat.id, PreferenciasChat(fijado = v)) }
                        .onFailure { errorDialogo = it.message }
                }
            },
            onCarpetas = {
                accionesDe = null
                carpetasDe = chat.id
            },
            onProteger = { v ->
                accionesDe = null
                val ctx = contextoLista
                when {
                    v && !sePuedeBloquear(ctx) -> Toast.makeText(
                        ctx, "Primero configura una huella o un PIN en el teléfono.", Toast.LENGTH_LONG,
                    ).show()
                    v -> ambito.launch { app.repo.proteger(chat.id, true) }
                    // Quitarla pide la huella: si no, cualquiera con el
                    // telefono desbloqueado la quitaria desde la lista.
                    else -> pedirAutenticacion(
                        ctx,
                        onOk = { ambito.launch { app.repo.proteger(chat.id, false) } },
                        onError = { if (it.isNotBlank()) Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() },
                        titulo = "Quitar la protección",
                    )
                }
            },
            onBloquear = {
                accionesDe = null
                ambito.launch {
                    runCatching { app.repo.bloquear(chat.nombre) }
                        .onFailure { errorDialogo = it.message }
                }
            },
            onEliminar = {
                accionesDe = null
                ambito.launch {
                    runCatching { app.repo.eliminarChat(chat.id) }
                        .onFailure { errorDialogo = it.message }
                }
            },
            onDenunciar = { accionesDe = null; denunciando = chat },
        )
    }

    denunciando?.let { chat ->
        val esGrupo = chat.tipo == "grupo"
        DenunciarHoja(
            queSeDenuncia = if (esGrupo) "\"${chat.titulo}\"" else "@${chat.nombre}",
            // Denunciar a una persona o un grupo NO entrega texto: no hay
            // mensaje concreto que entregar. Mostrar el aviso igual seria
            // alarmar de gratis.
            entregaTexto = false,
            enviando = enviandoDenuncia,
            onCerrar = { denunciando = null },
            onEnviar = { motivo, detalle, _ ->
                enviandoDenuncia = true
                ambito.launch {
                    val r = if (esGrupo) {
                        app.repo.denunciar("grupo", motivo, detalle, convId = chat.id)
                    } else {
                        app.repo.denunciar("usuario", motivo, detalle, username = chat.nombre)
                    }
                    enviandoDenuncia = false
                    denunciando = null
                    r.onSuccess { denunciaHecha = true }
                        .onFailure { errorDialogo = it.message }
                }
            },
        )
    }

    if (denunciaHecha) {
        AlertDialog(
            onDismissRequest = { denunciaHecha = false },
            containerColor = BgElev,
            title = { Text("Denuncia enviada", color = TextoPrimario) },
            text = {
                Text(
                    "Un moderador la va a revisar. No vas a recibir aviso del resultado: " +
                        "lo que se decida sobre otra cuenta no es información tuya.",
                    color = TextoSecundario,
                )
            },
            confirmButton = {
                TextButton(onClick = { denunciaHecha = false }) { Text("Entendido", color = Cian) }
            },
        )
    }

    if (mostrarNueva) {
        DialogoNueva(
            grupoInicial = arrancarEnGrupo,
            onCerrar = { mostrarNueva = false },
            onDirecta = { usuario, duracion ->
                // Si esa persona tiene clave de usuario y no hay chat, el
                // abridor la pide encima de este dialogo y reintenta.
                abridor.abrir(usuario, duracion, alFallar = { errorDialogo = it }) {
                    mostrarNueva = false; onAbrir(it, "directa")
                }
            },
            onGrupo = { nombre, usuarios, duracion ->
                ambito.launch {
                    runCatching { app.repo.nuevoGrupo(nombre, usuarios, duracion) }
                        .onSuccess { mostrarNueva = false; onAbrir(it, "grupo") }
                        .onFailure { errorDialogo = it.message }
                }
            },
        )
    }

    // Borrar en lote SI pregunta, y las otras cuatro acciones no.
    //
    // La diferencia no es el numero de chats: es que archivar, fijar,
    // silenciar y marcar como leido se deshacen con el mismo boton que los
    // hizo. Borrar no. Preguntar ante todo convierte la pregunta en un tramite
    // que se contesta sin leer, y entonces no protege de nada.
    if (confirmarBorrado) {
        val cuantos = marcados.size
        AlertDialog(
            onDismissRequest = { confirmarBorrado = false },
            containerColor = BgElev,
            title = {
                Text(
                    if (cuantos == 1) "Eliminar la conversación" else "Eliminar $cuantos conversaciones",
                    color = TextoPrimario,
                )
            },
            text = {
                Text(
                    // Se dice que el historial vive solo aqui porque en esta
                    // app es verdad y cambia la decision: no hay copia en un
                    // servidor de la que recuperarlo despues.
                    if (cuantos == 1) {
                        "Se borra de este aparato. El historial no esta en ningún servidor, " +
                            "así que no se puede recuperar."
                    } else {
                        "Se borran de este aparato las $cuantos. El historial no esta en " +
                            "ningún servidor, así que no se puede recuperar."
                    },
                    color = TextoSecundario,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrado = false
                    val lote = marcados
                    seleccion = emptySet()
                    ambito.launch {
                        lote.forEach { c ->
                            runCatching { app.repo.eliminarChat(c.id) }
                                .onFailure { errorDialogo = it.message }
                        }
                    }
                }) { Text("Eliminar", color = Coral) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBorrado = false }) {
                    Text("Cancelar", color = TextoSecundario)
                }
            },
        )
    }

    if (cercaAbierto) DialogoCerca { cercaAbierto = false }

    errorDialogo?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorDialogo = null },
            containerColor = BgElev,
            title = { Text("No se pudo crear", color = TextoPrimario) },
            text = { Text(msg, color = TextoSecundario) },
            confirmButton = {
                TextButton(onClick = { errorDialogo = null }) { Text("Entendido", color = Cian) }
            },
        )
    }
}

/**
 * Las pestañas de la lista, al estilo de las carpetas de Telegram.
 *
 * Son tres y no seis a proposito: una pestaña que nunca se toca ocupa el mismo
 * ancho que una que si. "No leidos" y "Grupos" son las dos preguntas que la
 * gente le hace de verdad a una lista de chats.
 *
 * El numero va en la pestaña, no en un globo aparte: asi se sabe si vale la
 * pena tocarla ANTES de tocarla.
 */
private enum class Filtro { TODOS, SIN_LEER, GRUPOS }

@Composable
private fun PestanasFiltro(
    filtro: Filtro,
    onCambio: (Filtro) -> Unit,
    sinLeer: Int,
    grupos: Int,
    carpetas: List<com.wtfuck.app.datos.CarpetaEnt> = emptyList(),
    carpetaSel: String? = null,
    onCarpeta: (String) -> Unit = {},
) {
    // Cada filtro lleva su numero aparte, en un globo: "No leídos" y al lado
    // cuantos. Asi se sabe si vale la pena tocarlo ANTES de tocarlo, y el
    // texto no baila de ancho cuando el numero cambia.
    val etiquetas = listOf(
        Triple(Filtro.TODOS, "Todos", 0),
        Triple(Filtro.SIN_LEER, "No leídos", sinLeer),
        Triple(Filtro.GRUPOS, "Grupos", grupos),
    )
    // Pildoras en una fila que se desplaza, en vez de pestañas con raya: con
    // carpetas ya no caben repartidas, y asi la barra es la misma con y sin
    // ellas. Sin linea divisoria debajo, por lo mismo que la cabecera: la
    // lista y lo de arriba son una sola superficie.
    Row(
        Modifier
            .fillMaxWidth()
            .background(BgBase)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        etiquetas.forEach { (f, texto, n) ->
            PildoraFiltro(texto, n, carpetaSel == null && filtro == f) { onCambio(f) }
        }
        carpetas.forEach { c ->
            PildoraFiltro(c.nombre, 0, carpetaSel == c.id) { onCarpeta(c.id) }
        }
    }
}

@Composable
private fun PildoraFiltro(texto: String, cuantos: Int, seleccionada: Boolean, onClick: () -> Unit) {
    val forma = CircleShape
    Row(
        Modifier
            .clip(forma)
            .background(if (seleccionada) Cian.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(
                1.dp,
                if (seleccionada) Cian.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                forma,
            )
            .clickable(onClick = onClick)
            .semantics { if (seleccionada) stateDescription = "Elegido" }
            .heightIn(min = 34.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            texto,
            fontSize = 13.sp,
            maxLines = 1,
            color = if (seleccionada) Cian else TextoSecundario,
            fontWeight = if (seleccionada) FontWeight.SemiBold else FontWeight.Medium,
        )
        if (cuantos > 0) {
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (seleccionada) Cian else Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (cuantos > 99) "99+" else cuantos.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (seleccionada) TextoSobreAcento else TextoPrimario,
                )
            }
        }
    }
}

/**
 * Boton redondo y translucido de la cabecera: un velo claro sobre el fondo y
 * un borde fino que lo recorta. No es un blur de verdad —Compose no difumina
 * lo que hay detras sin pagarlo en cada fotograma— pero sobre un fondo liso
 * se lee igual, y cuesta lo mismo que un circulo.
 */
@Composable
private fun BotonCristal(
    onClick: () -> Unit,
    descripcion: String,
    contenido: @Composable () -> Unit,
) {
    Box(
        Modifier
            .padding(horizontal = 8.dp)
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .clickable(onClick = onClick, onClickLabel = descripcion)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) { contenido() }
}

@Composable
private fun Vacio(titulo: String, detalle: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = TextoSecundario)
            Spacer(Modifier.height(6.dp))
            Text(detalle, style = MaterialTheme.typography.bodyMedium, color = TextoTerciario)
        }
    }
}

@Composable
private fun BuscadorChats(valor: String, onCambio: (String) -> Unit) {
    // Un `OutlinedTextField` con su alto por defecto, borde visible y 8 dp de
    // margen arriba y abajo se comia **96 dp** de la primera pantalla para un
    // campo que casi nunca se usa. Entre el titulo, el buscador y las
    // pestañas, el primer chat empezaba pasada la mitad del telefono.
    //
    // Ahora es un campo relleno, sin borde y con alto propio: la mitad de
    // alto, y se sigue viendo que es un buscador porque lo dice la lupa y la
    // forma de pastilla. Un borde alrededor de algo que ya tiene fondo propio
    // no aporta nada que el fondo no diga.
    Surface(color = BgBase, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(CircleShape)
                .background(BgElev)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Search, null,
                tint = TextoTerciario, modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(9.dp))
            BasicTextField(
                value = valor,
                onValueChange = onCambio,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextoPrimario),
                cursorBrush = SolidColor(Cian),
                modifier = Modifier
                    .weight(1f)
                    // 40 dp de alto: por debajo de eso el campo deja de ser
                    // comodo de tocar, y es el minimo que recomienda la guia
                    // de accesibilidad para algo que se toca con el dedo.
                    .heightIn(min = 40.dp)
                    .padding(vertical = 9.dp),
                decorationBox = { interior ->
                    if (valor.isEmpty()) {
                        Text(
                            "Buscar",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextoTerciario,
                        )
                    }
                    interior()
                },
            )
            // Borrar lo escrito sin tener que mantener el borrado pulsado.
            // Aparece solo cuando hay algo: un icono que no hace nada es peor
            // que ninguno.
            if (valor.isNotEmpty()) {
                IconButton(onClick = { onCambio("") }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Close, "Borrar la busqueda",
                        tint = TextoTerciario, modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

/**
 * La barra de estado es donde `msg off` se vuelve visible. Si hay mensajes en
 * cola, el usuario ve en ambar cuantos son y que no se perdieron.
 */
@Composable
private fun BarraEstado(
    conexion: EstadoConexion,
    enCola: Int,
    fallidos: Int,
    /**
     * Donde fallo, ya con preposicion: "a joaquin", "en Equipo seguridad".
     *
     * Llega armado y no como nombre suelto porque la preposicion depende del
     * tipo de conversacion, y eso lo sabe quien tiene la lista, no la barra.
     */
    dondeFallo: String? = null,
    /** Abre ese chat. Nulo cuando no hay ninguno al que ir. */
    onIrAlFallo: (() -> Unit)? = null,
    /** Abre la lista de lo que espera salir. Ver `HojaPendientes`. */
    onVerPendientes: (() -> Unit)? = null,
) {
    // Un mensaje FALLIDO no esta "enviandose": no va a salir solo. Mezclarlo
    // con los pendientes dejaba la barra diciendo "Enviando 1..." para siempre.
    // **"Conectado" no se dibuja.** Ocupaba una banda entera de la pantalla,
    // permanentemente, para anunciar el estado NORMAL. Una barra que esta
    // siempre deja de leerse, y entonces tampoco se lee el dia que dice algo
    // importante: lo unico que consigue es ensenar a ignorarla.
    //
    // Ahora aparece solo cuando hay algo que la persona podria querer hacer
    // -reintentar, esperar, buscar senal- y se va sola al arreglarse. Es el
    // mismo criterio que la banda de "sin conexion" de cualquier app: se nota
    // porque no esta siempre.
    if (conexion == EstadoConexion.CONECTADO && enCola == 0 && fallidos == 0) return

    val (color, texto) = when {
        fallidos > 0 && enCola == 0 -> {
            val cuantos = "$fallidos ${if (fallidos == 1) "mensaje no se envió" else "mensajes no se enviaron"}"
            // Con un solo chat se dice cual. Con varios no se enumeran: tres
            // nombres no entran y decir "en 2 chats" ya orienta.
            Coral to when {
                dondeFallo != null -> "$cuantos $dondeFallo · toca para ir"
                onIrAlFallo != null -> "$cuantos · toca para ir"
                else -> cuantos
            }
        }
        enCola > 0 && conexion != EstadoConexion.CONECTADO ->
            Ambar to "Sin conexión - $enCola ${if (enCola == 1) "mensaje" else "mensajes"} en cola"
        conexion == EstadoConexion.CONECTADO && enCola > 0 ->
            Ambar to "Enviando $enCola ${if (enCola == 1) "pendiente" else "pendientes"}..." +
                (if (onVerPendientes != null) " · toca para ver" else "")
        conexion == EstadoConexion.CONECTADO -> Cian to "Conectado"
        conexion == EstadoConexion.CONECTANDO -> Ambar to "Conectando..."
        else -> Coral to "Sin conexión"
    }
    Surface(color = BgElev, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                // Solo se puede tocar cuando hay algo que hacer. Una barra
                // "clicable" que no lleva a ningun lado es peor que una que no
                // lo parece.
                .then(
                    when {
                        fallidos > 0 && enCola == 0 && onIrAlFallo != null -> Modifier.clickable(onClick = onIrAlFallo)
                        enCola > 0 && onVerPendientes != null -> Modifier.clickable(onClick = onVerPendientes)
                        else -> Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(
                texto,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaChat(
    c: ChatFila,
    miUsuario: String,
    onClick: () -> Unit,
    onMantener: () -> Unit,
    marcado: Boolean = false,
    enSeleccion: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // El fondo es lo unico que dice "esta marcada", y por eso hay
            // ademas un check sobre el avatar: un tinte de fondo se pierde
            // entero con poco contraste o a pleno sol.
            .background(if (marcado) Cian.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onMantener)
            // §15 · A la vista esta fila es UNA cosa; para un lector de
            // pantalla eran seis paradas -avatar, nombre, quien hablo, el
            // ultimo mensaje, la hora, el globo- y habia que armar la frase
            // uno mismo. Se fusiona y se describe entera. Ver `Accesibilidad`.
            .semantics(mergeDescendants = true) {
                contentDescription = descripcionDeFila(c, miUsuario)
                // En modo seleccion la fila deja de ser "abrir el chat" y pasa
                // a ser una casilla. Sin esto, un lector de pantalla anuncia
                // que se va a abrir la conversacion y lo que pasa es otra cosa.
                if (enSeleccion) {
                    stateDescription = if (marcado) "seleccionada" else "sin seleccionar"
                }
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        // `Top` y no `CenterVertically`. Centrada, la hora flotaba a media
        // altura entre el nombre y la vista previa, sin alinearse con
        // ninguno de los dos: se leia como un numero suelto. Arriba queda a
        // la misma altura que el nombre, que es a lo que pertenece.
        verticalAlignment = Alignment.Top,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            // Un canal llevaba el icono de grupo, asi que en la lista un
            // canal y un grupo eran identicos salvo por una etiqueta que solo
            // tenia uno de los dos. Son cosas distintas -en un canal publican
            // unos pocos y el resto lee- y ahora se ven distintas.
            AvatarDeChat(
                nombre = c.titulo,
                url = urlAvatarChat(c.id, c.tipo, c.avatarUsername, c.avatarVersion),
                clase = claseDeTipo(c.tipo),
                tamano = 50.dp,
            )
            if (marcado) {
                Box(
                    Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Cian),
                    contentAlignment = Alignment.Center,
                ) {
                    // Sin descripcion: la fila ya se fusiona y dice
                    // "seleccionada" en su `stateDescription`.
                    Icon(
                        Icons.Filled.Check, null,
                        tint = TextoSobreAcento, modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    // Sin "@". Lo llevaba delante de toda conversacion
                    // directa, y eso convertia la lista en un listado de
                    // identificadores: "@tatiana" y no "Tatiana". Una agenda
                    // de telefono no muestra numeros.
                    //
                    // El titulo ya resuelve que decir -mi alias si la tengo
                    // agendada, el username si no- y en los dos casos el "@"
                    // sobra: delante de un nombre propio es ruido, y delante
                    // de un username no aporta nada que no diga el contexto.
                    c.titulo,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextoPrimario,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // Aqui habia una etiqueta gris que decia "grupo". Se fue:
                // ahora el avatar distingue persona, grupo y canal con tres
                // iconos, y la palabra al lado del nombre era decir dos veces
                // lo mismo, robandole ancho al titulo. Para quien no ve el
                // icono, la palabra sigue en `descripcionDeFila`.
            }

            Spacer(Modifier.height(2.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
              // Un borrador manda sobre el ultimo mensaje: es lo que la
              // persona dejo a medias, y verlo en la lista es lo que hace que
              // se acuerde de terminarlo.
              if (c.protegido) {
                // Ni el ultimo mensaje ni el borrador: es justo lo que se
                // protege.
                Icon(Icons.Filled.Lock, null, tint = TextoTerciario, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "Chat protegido",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoTerciario,
                    maxLines = 1,
                )
              } else if (c.borrador.isNotBlank()) {
                Text(
                    "Borrador: ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ambar,
                    maxLines = 1,
                )
                Text(
                    c.borrador.replace('\n', ' '),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
              } else {
                // El check del ultimo mensaje propio, visible SIN entrar al chat.
                if (c.ultimoEsMio == true) {
                    val (icono, tinte) = iconoEstado(estadoDe(c.ultimoEstado))
                    Icon(icono, null, tint = tinte, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                }
                // En grupos, quien hablo. Sin esto no se sabe de quien es el ultimo
                // mensaje hasta abrir la conversacion.
                if (c.tipo == "grupo" && c.ultimoTexto != null) {
                    Text(
                        // El alias tambien aqui: si en un grupo escribe
                        // alguien de mi libreta, la lista lo llama como yo lo
                        // llamo. El color se calcula con el USERNAME, que es
                        // lo estable: dos contactos pueden compartir alias.
                        if (c.ultimoEsMio == true) "Tu: "
                        else "${c.aliasAutor.ifBlank { c.ultimoAutor.orEmpty() }}: ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorDeNombre(if (c.ultimoEsMio == true) miUsuario else c.ultimoAutor.orEmpty()),
                        maxLines = 1,
                    )
                }
                Text(
                    previaDe(c),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (c.ultimoTexto == null) TextoTerciario else TextoSecundario,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
              }
            }
        }

        Spacer(Modifier.width(8.dp))

        // 3.dp de correccion optica: el texto de la hora es mas chico que el
        // del nombre, asi que con la misma coordenada sus lineas de base no
        // coinciden y se ve descolgada hacia arriba.
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(top = 3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.fijado) {
                    Icon(Icons.Filled.PushPin, "Fijado", tint = TextoTerciario, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                }
                if (c.silenciado) {
                    Icon(Icons.Filled.NotificationsOff, "Silenciado", tint = TextoTerciario, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                }
                // Temporal, y en CIAN y no en gris como los otros dos.
                //
                // Fijado y silenciado son preferencias: se cambian de idea y no
                // pasa nada. Que un chat se borre solo no se deshace, así que
                // no puede verse como un detalle más de la fila.
                if (c.expiraEn > 0) {
                    Icon(
                        Icons.Filled.Timer, "Chat temporal",
                        tint = Cian, modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    horaCorta(c.ultimaFecha ?: 0L),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (c.sinLeer && !c.silenciado) Cian else TextoTerciario,
                )
            }
            if (c.sinLeer) {
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (c.silenciado) Slate else Cian)
                        // Marcada a mano: un punto, sin numero. Poner "1"
                        // seria decir que hay un mensaje sin leer, y no lo hay.
                        .defaultMinSize(
                            minWidth = if (c.noLeidos > 0) 21.dp else 11.dp,
                            minHeight = if (c.noLeidos > 0) 21.dp else 11.dp,
                        )
                        .padding(horizontal = if (c.noLeidos > 0) 6.dp else 0.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (c.noLeidos > 0) {
                        Text(
                            if (c.noLeidos > 99) "99+" else c.noLeidos.toString(),
                            color = TextoSobreAcento,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogoNueva(
    grupoInicial: Boolean,
    onCerrar: () -> Unit,
    onDirecta: (String, Long) -> Unit,
    onGrupo: (String, List<String>, Long) -> Unit,
) {
    var esGrupo by remember { mutableStateOf(grupoInicial) }
    var usuario by remember { mutableStateOf("") }
    var nombreGrupo by remember { mutableStateOf("") }
    /** `0` = para siempre, que es lo normal. */
    var duracion by remember { mutableStateOf(0L) }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        title = { Text(if (esGrupo) "Nuevo grupo" else "Nueva conversación", color = TextoPrimario) },
        text = {
            Column {
                if (esGrupo) {
                    OutlinedTextField(
                        value = nombreGrupo,
                        onValueChange = { nombreGrupo = it },
                        label = { Text("Nombre del grupo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = usuario,
                    onValueChange = { usuario = it },
                    label = { Text(if (esGrupo) "Usuarios, separados por coma" else "Usuario") },
                    prefix = { Text("@", color = TextoTerciario) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                // Temporal, y apagado por defecto.
                //
                // Lo normal es un chat que se queda. Ofrecerlo encendido haría
                // que alguien creara sin querer un chat que se borra, y eso no
                // se deshace: cuando se nota, ya no está.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = duracion != 0L,
                        onCheckedChange = { duracion = if (it) DuracionChat.HORAS_24 else 0L },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TextoSobreAcento,
                            checkedTrackColor = Cian,
                            uncheckedThumbColor = TextoTerciario,
                            uncheckedTrackColor = BgElev,
                            uncheckedBorderColor = Slate,
                        ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Temporal", color = TextoPrimario)
                }

                if (duracion != 0L) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DuracionChat.OPCIONES.forEach { ms ->
                            FilterChip(
                                selected = duracion == ms,
                                onClick = { duracion = ms },
                                label = { Text(etiquetaDuracionChat(ms)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Cian,
                                    selectedLabelColor = TextoSobreAcento,
                                    labelColor = TextoSecundario,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // Lo que promete y lo que no, donde se decide.
                    //
                    // "Temporal" invita a entender "nadie lo va a poder ver", y
                    // no es eso: lo que hace es que el registro deje de
                    // existir. Una captura de pantalla, o alguien mirando por
                    // encima del hombro, no los para nada — y no decirlo aquí
                    // sería vender algo que la app no puede cumplir.
                    Text(
                        "Al cumplirse el plazo, la conversación y sus mensajes se " +
                            "borran en todos los teléfonos. No impide que alguien " +
                            "haga una captura antes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }

                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { esGrupo = !esGrupo }) {
                    Text(if (esGrupo) "Mejor una conversación directa" else "Crear un grupo", color = Cian)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val us = usuario.split(",").map { it.trim().removePrefix("@").lowercase() }
                        .filter { it.isNotEmpty() }
                    if (us.isEmpty()) return@TextButton
                    if (esGrupo) {
                        if (nombreGrupo.isBlank()) return@TextButton
                        onGrupo(nombreGrupo.trim(), us, duracion)
                    } else onDirecta(us.first(), duracion)
                }
            ) { Text("Crear", color = Cian) }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) } },
    )
}


/**
 * La linea de resumen de una conversacion en la lista.
 *
 * Un adjunto no se resume con su pie: una foto sin pie dejaba la linea **en
 * blanco**, y quien mira la lista no veia que habia llegado algo. La clase del
 * adjunto ya venia en la consulta y `Media.resumen` ya estaba escrita para
 * esto; solo faltaba unirlas.
 *
 * El nombre del documento se muestra porque para un documento **es** el
 * resumen: "Documento" a secas no distingue un contrato de un meme. Viene
 * saneado desde la ingesta -ver `nombreDeArchivoSeguro`-, que es lo que permite
 * ponerlo aqui sin pensarlo dos veces.
 */
private fun previaDe(c: ChatFila): String {
    val clase = c.ultimoAdjuntoClase.orEmpty()
    // Sin las marcas de formato y con el spoiler tapado: en la lista no hay
    // formato, y mostrar el spoiler aqui lo arruinaria. Ver `Formato.plano`.
    if (clase.isBlank()) return c.ultimoTexto?.let { com.wtfuck.app.datos.Formato.plano(it) } ?: "Sin mensajes todavía"
    return Media.resumen(clase, c.ultimoTexto.orEmpty(), c.ultimoAdjuntoNombre.orEmpty())
}

// ===========================================================================
//  El boton de crear, y la barra de seleccion
// ===========================================================================

/**
 * Que ofrece la barra contextual para un lote de chats.
 *
 * ## Por que es una funcion y no cuatro `all { }` dentro del Composable
 *
 * Porque es una **regla**, no un detalle de dibujo, y las reglas se prueban.
 * La regla es: *un boton hace lo que le falta al lote*. Con once chats
 * fijados y uno sin fijar, el boton **fija**; no desfija los once ni se queda
 * a medias. Asi una accion sobre un lote mixto deja el lote entero igual, que
 * es lo que alguien quiere decir cuando marca doce cosas y toca un boton.
 *
 * La alternativa —"la mayoria manda"— suena razonable y es peor: con siete de
 * doce fijados, desfijaria; con seis, fijaria. El resultado dependeria de una
 * cuenta que nadie hizo, y dos toques seguidos harian cosas distintas.
 *
 * `todosLeidos` mira `sinLeer`, que ya junta el globo de no leidos y la marca
 * manual de "no leida": son dos formas de estar pendiente y el boton las
 * apaga las dos.
 */
internal data class LoteDeChats(
    val cuantos: Int,
    /** Si todos estan fijados, el boton ofrece quitar. Si no, poner. */
    val todosFijados: Boolean,
    val todosSilenciados: Boolean,
    val todosLeidos: Boolean,
    /** El unico marcado, o null si hay cero o varios. Ver "Mas" en la barra. */
    val unoSolo: ChatFila?,
)

internal fun loteDe(marcados: List<ChatFila>) = LoteDeChats(
    cuantos = marcados.size,
    // Un lote VACIO no puede decir "todos": `all` sobre una lista vacia
    // devuelve true, y la barra ofreceria "quitar de fijados" sobre nada.
    // No llega a dibujarse -la pantalla sale del modo seleccion- pero una
    // funcion que miente en su caso limite acaba usandose en otro sitio.
    todosFijados = marcados.isNotEmpty() && marcados.all { it.fijado },
    // `silenciado` y no `silenciadoHasta != 0`: la columna guarda hasta
    // cuando, y un silencio VENCIDO deja un numero distinto de cero. Mirando
    // la columna en crudo, un chat silenciado hasta ayer ofreceria "quitar
    // silencio" hoy, sobre un silencio que ya no existe.
    todosSilenciados = marcados.isNotEmpty() && marcados.all { it.silenciado },
    todosLeidos = marcados.isNotEmpty() && marcados.none { it.sinLeer },
    unoSolo = marcados.singleOrNull(),
)

/**
 * El boton flotante, que dejo de ser un "+".
 *
 * ## Que estaba mal con el "+"
 *
 * Un "+" no dice que crea, y hacia una sola de las tres cosas que se pueden
 * crear. Un grupo estaba escondido en el menu de tres puntos; un canal ni
 * siquiera se podia empezar desde aqui, habia que ir a otra pestaña y
 * encontrar un icono. O sea que el elemento mas visible de la pantalla
 * resolvia la accion que menos falta hace descubrir.
 *
 * ## Por que NO esta "Estado"
 *
 * Porque tiene su sitio: la pestaña Social, con su boton "Nuevo estado" en
 * contexto. Ponerlo tambien aqui seria el mismo error que se corrigio en el
 * menu de tres puntos: dos caminos al mismo sitio solo obligan a decidir cual
 * es el bueno.
 *
 * ## Por que SI esta "Contactos"
 *
 * Salio de la barra de abajo cuando llego Social. La libreta es a quien ya
 * conoces, y se abre para empezar algo con alguien: es exactamente lo que
 * hace este menu.
 *
 * ## Por que ya no lleva texto
 *
 * Antes decia "Nuevo" al lado del icono. Se quito a pedido: el boton es un
 * circulo con el dedo, como el resto de la cabecera de cristal, y tocarlo
 * solo despliega este menu —no abre ninguna pantalla—, asi que averiguar que
 * hace no cuesta nada. Para lectores de pantalla sigue diciendo "Nuevo".
 *
 * ## Como se cierra
 *
 * Con Atras y al elegir una opcion. Que Atras funcione es lo importante: un
 * menu desplegado que solo se cierra tocando otra vez el boton deja sin salida
 * evidente a quien lo abrio.
 */
@Composable
private fun MenuDeCreacion(
    abierto: Boolean,
    onAbrir: (Boolean) -> Unit,
    onConversacion: () -> Unit,
    onGrupo: () -> Unit,
    onCanal: () -> Unit,
    onContactos: () -> Unit,
    onNota: () -> Unit,
    onEscanear: () -> Unit = {},
) {

    Column(horizontalAlignment = Alignment.End) {
        if (abierto) {
            // Contactos llego aqui desde la barra de abajo, donde ahora esta
            // Social: la libreta sirve para empezar algo con alguien, que es
            // lo que hace este menu.
            // Arriba de todo y aparte: no es empezar algo con alguien, es el
            // sitio propio donde apuntar y reenviarse cosas.
            OpcionDeCreacion("Nota para mí", Icons.Filled.Bookmark) { onAbrir(false); onNota() }
            // El enlace de alguien, en QR: "agregame" sin dictar el usuario.
            OpcionDeCreacion("Escanear código", Icons.Filled.QrCodeScanner) { onAbrir(false); onEscanear() }
            OpcionDeCreacion("Contactos", Icons.Filled.Contacts) { onAbrir(false); onContactos() }
            OpcionDeCreacion("Canal", Icons.Filled.Campaign) { onAbrir(false); onCanal() }
            OpcionDeCreacion("Grupo", Icons.Filled.Group) { onAbrir(false); onGrupo() }
            OpcionDeCreacion("Conversación", Icons.Filled.PersonAdd) { onAbrir(false); onConversacion() }
            Spacer(Modifier.height(6.dp))
        }
        FloatingActionButton(
            onClick = { onAbrir(!abierto) },
            containerColor = Cian,
            contentColor = TextoSobreAcento,
            shape = CircleShape,
            modifier = Modifier.semantics {
                contentDescription = if (abierto) "Cerrar" else "Nuevo"
                stateDescription = if (abierto) "desplegado" else "plegado"
            },
        ) {
            // Cerrado, el dedo del medio, como el nombre de la app (ver
            // `IconoDedo`); abierto, la X para cerrar. Antes era un "+" que
            // giraba hasta ser X, pero el dedo girado no dice nada: se cambia
            // de icono, con un fundido.
            Crossfade(abierto, label = "icono-nuevo") { a ->
                Icon(if (a) Icons.Filled.Close else IconoDedo, null)
            }
        }
    }
}

/**
 * Una opcion del menu de creacion: etiqueta a la izquierda, circulo a la
 * derecha.
 *
 * La etiqueta es parte del boton y no una pastilla suelta al lado, asi el area
 * tocable incluye el texto. Un circulo de 36 dp flotando es un blanco pequeño,
 * y el texto que lo explica se quedaba fuera de el.
 */
@Composable
private fun OpcionDeCreacion(texto: String, icono: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(BgElev)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Nuevo: $texto" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, color = TextoPrimario, fontSize = 14.sp)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Cian),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icono, null, tint = TextoSobreAcento, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * La barra que sustituye a la de arriba mientras hay chats marcados.
 *
 * ## Por que los botones cambian de significado
 *
 * No hay "fijar" y "desfijar" a la vez: hay un boton que hace lo que falta. Si
 * los doce marcados estan fijados, ofrece quitar; si alguno no lo esta, ofrece
 * poner. Dos botones obligarian a mirar cual de los dos esta activo, y con una
 * seleccion mixta ninguno de los dos seria el correcto.
 *
 * La regla para las mezclas es "lo que falta": con once fijados y uno no, el
 * boton fija. Asi una accion sobre un lote mixto deja el lote entero igual,
 * que es lo que alguien quiere decir al marcar doce cosas.
 *
 * ## Por que existe "Mas"
 *
 * Mantener pulsado ya no abre la hoja de acciones de un chat —ahora
 * selecciona— y esa hoja tiene cosas que no tienen sentido en lote: bloquear a
 * alguien, denunciar, silenciar ocho horas. Con UN solo chat marcado, "Mas" la
 * abre. Asi el gesto cambia de significado sin que se pierda nada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BarraSeleccion(
    cuantos: Int,
    todosFijados: Boolean,
    todosSilenciados: Boolean,
    todosLeidos: Boolean,
    enArchivados: Boolean,
    unoSolo: ChatFila?,
    onCerrar: () -> Unit,
    onFijar: (Boolean) -> Unit,
    onSilenciar: (Boolean) -> Unit,
    onArchivar: (Boolean) -> Unit,
    onLeidas: (Boolean) -> Unit,
    onEliminar: () -> Unit,
    onMas: (ChatFila) -> Unit,
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = BgElev),
        navigationIcon = {
            IconButton(onClick = onCerrar) {
                Icon(Icons.Filled.Close, "Salir de la seleccion", tint = TextoPrimario)
            }
        },
        title = {
            Text(
                "$cuantos",
                color = TextoPrimario,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                // El numero solo, leido en voz alta, es un acertijo.
                modifier = Modifier.semantics {
                    contentDescription = if (cuantos == 1) "1 chat seleccionado"
                                         else "$cuantos chats seleccionados"
                },
            )
        },
        actions = {
            IconButton(onClick = { onFijar(!todosFijados) }) {
                Icon(
                    if (todosFijados) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                    if (todosFijados) "Quitar de fijados" else "Fijar arriba",
                    tint = TextoSecundario,
                )
            }
            IconButton(onClick = { onSilenciar(!todosSilenciados) }) {
                Icon(
                    if (todosSilenciados) Icons.Filled.NotificationsActive
                    else Icons.Filled.NotificationsOff,
                    if (todosSilenciados) "Quitar silencio" else "Silenciar",
                    tint = TextoSecundario,
                )
            }
            IconButton(onClick = { onLeidas(!todosLeidos) }) {
                Icon(
                    if (todosLeidos) Icons.Filled.MarkChatUnread else Icons.Filled.DoneAll,
                    if (todosLeidos) "Marcar como no leidas" else "Marcar como leidas",
                    tint = TextoSecundario,
                )
            }
            IconButton(onClick = { onArchivar(!enArchivados) }) {
                Icon(
                    if (enArchivados) Icons.Filled.Unarchive else Icons.Filled.Archive,
                    if (enArchivados) "Sacar del archivo" else "Archivar",
                    tint = TextoSecundario,
                )
            }
            IconButton(onClick = onEliminar) {
                Icon(Icons.Filled.DeleteOutline, "Eliminar", tint = Coral)
            }
            // Solo con uno marcado: lo de dentro no tiene version en lote.
            unoSolo?.let { c ->
                IconButton(onClick = { onMas(c) }) {
                    Icon(Icons.Filled.MoreVert, "Más acciones de este chat", tint = TextoSecundario)
                }
            }
        },
    )
}

/**
 * "1 h", "24 h", "7 días".
 *
 * Aparte de `etiquetaDuracion` —la de la ubicación en vivo— porque las escalas
 * no se tocan: aquella va de 15 minutos a 24 horas y ésta de 1 hora a 7 días.
 * Una sola función para las dos tendría que cubrir un rango donde la mitad de
 * los casos no existen.
 */
internal fun etiquetaDuracionChat(ms: Long): String = when (ms) {
    DuracionChat.HORA_1 -> "1 h"
    DuracionChat.HORAS_8 -> "8 h"
    DuracionChat.HORAS_24 -> "24 h"
    DuracionChat.DIAS_7 -> "7 días"
    else -> "${ms / 3_600_000} h"
}

/** Separador de sección en la lista de resultados. */
@Composable
private fun Encabezado(texto: String) {
    Text(
        texto.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextoTerciario,
        letterSpacing = 1.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
    )
}

/**
 * Un mensaje encontrado, con de qué chat viene.
 *
 * ## Por qué se recorta el texto alrededor de lo buscado
 *
 * Porque un mensaje largo mostrado desde el principio puede no enseñar la
 * palabra que se buscó: la lista diría "coincide" y la persona no vería
 * dónde. Se centra el fragmento en la coincidencia, con puntos suspensivos
 * cuando se corta por delante.
 */
@Composable
private fun FilaResultado(
    r: ResultadoBusqueda,
    consulta: String,
    miUsuario: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarDeChat(
            nombre = r.titulo,
            url = urlAvatarChat(r.conversacionId, r.tipo, r.avatarUsername, r.avatarVersion),
            clase = claseDeTipo(r.tipo),
            tamano = 46.dp,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.titulo,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextoPrimario,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    horaCorta(r.creadoEn),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextoTerciario,
                )
            }
            Spacer(Modifier.height(2.dp))
            // En un grupo hace falta saber QUIÉN lo dijo; en una directa el
            // título ya lo dice y repetirlo es ruido.
            val quien = when {
                r.esMio -> "Tú: "
                r.tipo == "grupo" -> "${r.autor}: "
                else -> ""
            }
            Text(
                quien + fragmento(r.texto, consulta),
                style = MaterialTheme.typography.bodyMedium,
                color = TextoSecundario,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Un trozo del mensaje centrado en lo que se buscó.
 *
 * Deja unos caracteres de contexto por delante para que la frase se entienda.
 * Si la coincidencia está al principio —el caso normal— no recorta nada, que
 * es mejor que anteponer unos puntos suspensivos inútiles.
 */
internal fun fragmento(texto: String, consulta: String, contexto: Int = 24): String {
    val q = consulta.trim()
    if (q.isEmpty()) return texto
    val i = texto.indexOf(q, ignoreCase = true)
    if (i <= contexto) return texto
    return "…" + texto.substring(i - contexto)
}

/** Lo que la lista de chats puede estar mostrando. */
internal enum class EstadoLista { CARGANDO, VACIA, CON_CHATS }

/**
 * `null` es que la base local todavia no respondio, y se distingue de la lista
 * vacia a proposito. La lista sale de Room y no de la red -los chats estan aqui
 * aunque el servidor no conteste-, asi que decir "Todavía no tienes
 * conversaciones" antes de haber leido la base es afirmar algo falso sobre el
 * historial de la persona, que en esta app solo vive en este telefono.
 */
internal fun estadoLista(filas: List<*>?): EstadoLista = when {
    filas == null -> EstadoLista.CARGANDO
    filas.isEmpty() -> EstadoLista.VACIA
    else -> EstadoLista.CON_CHATS
}
