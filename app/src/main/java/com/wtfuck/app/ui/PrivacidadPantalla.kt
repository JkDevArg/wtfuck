package com.wtfuck.app.ui

import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.DeleteForever
import com.wtfuck.protocol.DIAS_GRACIA_ELIMINACION
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.Privacidad
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneDisabled
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Badge
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Map

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacidadPantalla(
    onAtras: () -> Unit,
    onExcepciones: () -> Unit,
    onBloqueados: () -> Unit = {},
    /** Se pidio borrar la cuenta: las sesiones ya estan cerradas en el servidor. */
    onCuentaBorrada: () -> Unit = {},
) {
    // El de la app: `mapaDeTerceros` es estado de Compose y dos instancias
    // leen el mismo disco con estados distintos.
    val ajustes = (androidx.compose.ui.platform.LocalContext.current
        .applicationContext as com.wtfuck.app.WtfuckApp).ajustes
    val app = LocalContext.current.applicationContext as WtfuckApp
    val ambito = rememberCoroutineScope()
    // `null` = todavia no se pudieron leer. Ver la nota de `Repositorio`.
    val priv by app.repo.privacidad.collectAsStateWithLifecycle()

    var abierto by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var borrando by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(true) }
    // Clave de usuario. null = todavia no se sabe, y entonces la fila no dice
    // "desactivada": afirmar lo que no se leyo es el error que ya se corrigio
    // arriba con los ajustes.
    var claveActiva by remember { mutableStateOf<Boolean?>(null) }
    var editandoClave by remember { mutableStateOf(false) }
    var errorClave by remember { mutableStateOf<String?>(null) }
    var guardandoClave by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        app.repo.cargarMiPerfil()
        app.repo.cargarPrivacidad()
        cargando = false
        claveActiva = runCatching { app.repo.claveUsuarioActiva() }.getOrNull()
    }

    fun cambiarClave(accion: suspend () -> Boolean) {
        guardandoClave = true
        errorClave = null
        ambito.launch {
            runCatching { accion() }
                .onSuccess { claveActiva = it; editandoClave = false }
                .onFailure { errorClave = it.message }
            guardandoClave = false
        }
    }

    fun guardar(nueva: Privacidad) {
        ambito.launch {
            runCatching { app.repo.guardarPrivacidad(nueva) }
                .onFailure { error = it.message }
            abierto = null
        }
    }

    Scaffold(
        containerColor = BgBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgSurface),
                navigationIcon = {
                    IconButton(onClick = onAtras) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atras", tint = TextoPrimario)
                    }
                },
                title = { Text("Privacidad", color = TextoPrimario) },
            )
        },
    ) { pad ->
        // **Sin datos no se dibuja ningun ajuste.**
        //
        // Antes se dibujaban los valores por DEFECTO, que son los mas
        // permisivos, y quedaban en pantalla como si fueran la configuracion
        // de la persona: con `nadie` guardado en cinco ajustes, la pantalla
        // decia "Todos" en los cinco. En la unica pantalla cuyo trabajo es
        // decir quien te ve, mostrar lo contrario de la verdad es peor que no
        // mostrar nada.
        //
        // Y ademas cierra la otra mitad: guardar manda los quince campos, asi
        // que tocar un ajuste partiendo de los defectos escribiria los otros
        // catorce. Sin controles no hay nada que tocar.
        val actual = priv
        if (actual == null) {
            Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) {
                if (cargando) {
                    CircularProgressIndicator(color = Cian)
                } else {
                    EstadoDeError(
                        titulo = "No se pudieron cargar tus ajustes",
                        detalle = "Revisa tu conexión y vuelve a intentarlo. Tus ajustes " +
                            "no cambiaron: siguen guardados en el servidor.",
                        onReintentar = {
                            ambito.launch {
                                cargando = true
                                app.repo.cargarPrivacidad()
                                cargando = false
                            }
                        },
                    )
                }
            }
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState()),
        ) {
            Ajuste(
                icono = Icons.Filled.Photo,
                titulo = "Quien ve mi foto",
                valor = actual.foto,
            ) { abierto = "foto" }

            Ajuste(
                icono = Icons.Filled.Info,
                titulo = "Quien ve mi estado",
                valor = actual.estado,
            ) { abierto = "estado" }

            // Va pegada al estado y no al final: son los dos textos del
            // perfil y se deciden mirandolos juntos.
            Ajuste(
                icono = Icons.AutoMirrored.Filled.Notes,
                titulo = "Quien ve mi biografia",
                valor = actual.biografia,
            ) { abierto = "biografia" }

            Ajuste(
                icono = Icons.AutoMirrored.Filled.Chat,
                titulo = "Quien me puede escribir",
                valor = actual.escribe,
            ) { abierto = "escribe" }

            Ajuste(
                icono = Icons.Filled.Group,
                titulo = "Quien me puede agregar a grupos",
                valor = actual.grupos,
            ) { abierto = "grupos" }

            // Justo debajo de la de grupos porque es su continuacion: el
            // ajuste de grupos cubre que me agreguen a un grupo; este cubre lo
            // que ese no puede, que es que agreguen a una comunidad el grupo
            // en el que YA estaba. Separarlos en la pantalla haria pensar que
            // uno implica al otro.
            Ajuste(
                icono = Icons.Filled.Campaign,
                titulo = "Quien me puede sumar a una comunidad",
                valor = actual.comunidades,
            ) { abierto = "comunidades" }

            Ajuste(
                icono = Icons.Filled.Phone,
                titulo = "Quien me puede llamar",
                valor = actual.llamadas,
            ) { abierto = "llamadas" }

            // Debajo de las llamadas, porque se aplica ADEMAS de ese ajuste:
            // si el audio esta cerrado, el video tambien. Ponerla lejos haria
            // creer que son dos puertas independientes.
            Ajuste(
                icono = Icons.Filled.Videocam,
                titulo = "Quien me puede hacer videollamadas",
                valor = actual.videollamadas,
            ) { abierto = "videollamadas" }

            Ajuste(
                icono = Icons.Filled.Badge,
                titulo = "Quien ve mi nombre",
                valor = actual.nombre,
            ) { abierto = "nombre" }

            Ajuste(
                icono = Icons.Filled.Schedule,
                titulo = "Quien ve mi última conexión",
                valor = actual.ultimaVez,
            ) { abierto = "ultimaVez" }

            Ajuste(
                icono = Icons.Filled.Search,
                titulo = "Quien me encuentra por mi usuario",
                valor = actual.busqueda,
            ) { abierto = "busqueda" }

            // Pegada a "quien me encuentra por mi usuario" porque es su
            // complemento: aquel decide si te encuentran, esta si al
            // encontrarte te pueden escribir sin mas.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = claveActiva != null) { errorClave = null; editandoClave = true }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Key,
                    null,
                    tint = if (claveActiva == true) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Clave de usuario", color = TextoPrimario)
                    Text(
                        when (claveActiva) {
                            true -> "Activada. Quien no tiene un chat contigo la necesita para escribirte."
                            false -> "Desactivada. Actívala para que un desconocido que sabe tu usuario " +
                                "necesite también tu clave para escribirte."
                            null -> "No se pudo saber si está activada."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Icon(
                    Icons.Filled.ChevronRight,
                    null,
                    tint = TextoTerciario,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Este es booleano y no de tres niveles, asi que va con
            // interruptor: meterlo en el mismo dialogo de "todos / conocidos /
            // nadie" obligaria a inventar niveles que no significan nada.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = actual.lectura,
                        role = Role.Switch,
                        onValueChange = { guardar(actual.copy(lectura = it)) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.DoneAll,
                    null,
                    tint = if (actual.lectura) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Confirmaciones de lectura", color = TextoPrimario)
                    Text(
                        // La reciprocidad se dice ANTES de tocarlo. Si se
                        // descubre despues, la persona siente que la app le
                        // quito algo a cambio de nada.
                        "Si lo apagas, no las mandas y tampoco las ves. En los grupos " +
                            "siempre se muestran.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = actual.lectura,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = actual.escribiendo,
                        role = Role.Switch,
                        onValueChange = { guardar(actual.copy(escribiendo = it)) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Edit,
                    null,
                    tint = if (actual.escribiendo) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Avisar cuando escribo", color = TextoPrimario)
                    Text(
                        // La senal no se guarda EN NINGUN SITIO, y decirlo aqui
                        // importa: es la diferencia entre un ajuste de cortesia
                        // y un dato que alguien podria pedir despues.
                        "También reciproco. Esta senal no se guarda en ningún sitio: vale " +
                            "tres segundos y se olvida.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = actual.escribiendo,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            Spacer(Modifier.height(10.dp))
            // Aparte del de escribir, y no dentro: son dos avisos distintos y
            // hay gente a la que no le importa uno y si el otro.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = actual.grabando,
                        role = Role.Switch,
                        onValueChange = { guardar(actual.copy(grabando = it)) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Mic,
                    null,
                    tint = if (actual.grabando) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Avisar cuando grabo un audio", color = TextoPrimario)
                    Text(
                        "Va aparte de \"cuando escribo\": teclear dice que hay algo en camino, grabar dice además que el microfono esta abierto ahora.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = actual.grabando,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            // Solo hace algo con «quien me escribe» en «conocidos». Se deja
            // visible igual: esconderlo obligaria a descubrir que existe
            // justo cuando ya cerraste la puerta.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = actual.solicitudes,
                        role = Role.Switch,
                        onValueChange = { guardar(actual.copy(solicitudes = it)) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.MarkEmailUnread,
                    null,
                    tint = if (actual.solicitudes) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Aceptar solicitudes de mensaje", color = TextoPrimario)
                    Text(
                        "Quien no puede escribirte directamente puede mandar una solicitud. Vive aparte y tú la aceptas o la rechazas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = actual.solicitudes,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            // El directorio de Usuarios. Nace apagado y solo esto lo enciende:
            // estar en una lista que cualquiera puede recorrer es exponerse, y
            // eso no se presume. Ver V44.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = actual.directorio,
                        role = Role.Switch,
                        onValueChange = { guardar(actual.copy(directorio = it)) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Groups,
                    null,
                    tint = if (actual.directorio) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Aparecer en Usuarios", color = TextoPrimario)
                    Text(
                        "Te muestra en la lista de la pestaña Social, para que te encuentre " +
                            "gente que no sabe tu usuario. Tu foto y tu nombre se ven según los " +
                            "ajustes de arriba. Viene apagado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                    // Si la busqueda esta cerrada, la lista lo respeta: solo te
                    // ve quien te puede encontrar. Se dice, o parece que no anda.
                    if (actual.directorio && actual.busqueda != Privacidad.TODOS) {
                        Text(
                            "Solo te verán quienes también pueden encontrarte por tu usuario.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ambar,
                        )
                    }
                }
                Switch(
                    checked = actual.directorio,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }



            // La entrada a las listas va DESPUES de los ajustes: primero se
            // elige el nivel y solo entonces las listas significan algo.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExcepciones)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistAddCheck,
                    null,
                    tint = Cian,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Listas personalizadas", color = TextoPrimario)
                    Text(
                        "\"Todos menos...\" y \"Solo...\", para los ajustes que pongas en " +
                            "Personalizado",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Icon(
                    Icons.Filled.ChevronRight,
                    null,
                    tint = TextoTerciario,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Bloqueados va con los ajustes de la cuenta: lo aplica el
            // servidor y vale en todos los aparatos.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBloqueados)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Block, null, tint = Coral, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Bloqueados", color = TextoPrimario)
                    Text(
                        "A quiénes bloqueaste, y desbloquearlos",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Icon(
                    Icons.Filled.ChevronRight,
                    null,
                    tint = TextoTerciario,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            // ---------------------------------------------------------------
            // AN - lo unico de esta pantalla que NO lo aplica el servidor
            // ---------------------------------------------------------------
            //
            // Va al final y con su propio titulo porque todo lo de arriba es
            // de la CUENTA —viaja, lo hace cumplir el servidor, vale en todos
            // los aparatos— y esto es de ESTE telefono. Mezclarlo arriba haria
            // creer que tambien se sincroniza.
            Text(
                "Este aparato",
                style = MaterialTheme.typography.labelLarge,
                color = TextoSecundario,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(6.dp))

            // Es de este aparato y no de la cuenta: el servidor no sabe si una
            // llamada sono, solo que se hizo. Ver `LlamadasDesconocidas`.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = ajustes.silenciarDesconocidos,
                        role = Role.Switch,
                        onValueChange = { ajustes.fijarSilenciarDesconocidos(it) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.PhoneDisabled,
                    null,
                    tint = if (ajustes.silenciarDesconocidos) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Silenciar llamadas de desconocidos", color = TextoPrimario)
                    Text(
                        "Si te llama alguien que no está en tus contactos y a quien nunca " +
                            "le escribiste, no suena: te llega un aviso sin sonido y queda " +
                            "como perdida. Las llamadas de tus grupos suenan siempre.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = ajustes.silenciarDesconocidos,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            // Tambien de ESTE telefono: las reglas corren aqui, sobre lo que
            // el telefono ya descifro. Ver `AlertaEstafa`.
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = ajustes.alertaEstafas,
                        role = Role.Switch,
                        onValueChange = { ajustes.fijarAlertaEstafas(it) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Shield,
                    null,
                    tint = if (ajustes.alertaEstafas) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Avisar de posibles estafas", color = TextoPrimario)
                    Text(
                        "En chats con quien no está en tus contactos, el teléfono busca " +
                            "señales típicas de estafa: que te pidan un código, dinero o " +
                            "instalar algo, inversiones, enlaces con prisa. Se revisa aquí " +
                            "mismo: ningún mensaje sale del teléfono.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = ajustes.alertaEstafas,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = ajustes.mapaDeTerceros,
                        onValueChange = { ajustes.fijarMapaDeTerceros(it) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Map,
                    null,
                    tint = if (ajustes.mapaDeTerceros) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Cargar mapas de OpenStreetMap", color = TextoPrimario)
                    Text(
                        "Para dibujar un mapa hay que pedirle las imagenes de esa zona " +
                            "a OpenStreetMap, y eso le muestra tu direccion IP y que " +
                            "lugar estas mirando. Apagado se sigue viendo el rastro: " +
                            "por donde va y cuanto, sin mapa y sin pedirle nada a nadie.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = ajustes.mapaDeTerceros,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = ajustes.tecladoIncognito,
                        role = Role.Switch,
                        onValueChange = { ajustes.fijarTecladoIncognito(it) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Keyboard,
                    null,
                    tint = if (ajustes.tecladoIncognito) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Teclado incógnito", color = TextoPrimario)
                    Text(
                        "Le pide al teclado que no aprenda de lo que escribes aquí: que no " +
                            "guarde tus palabras ni te las sugiera en otras apps. Gboard y " +
                            "SwiftKey lo respetan; un teclado de terceros puede no hacerlo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = ajustes.tecladoIncognito,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = ajustes.vistasPrevias,
                        role = Role.Switch,
                        onValueChange = { ajustes.fijarVistasPrevias(it) },
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Link,
                    null,
                    tint = if (ajustes.vistasPrevias) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Vista previa de enlaces", color = TextoPrimario)
                    Text(
                        "Al escribir un enlace, tu teléfono visita la página para armar la " +
                            "tarjeta: ese sitio ve tu IP, como si lo abrieras. Quien recibe no " +
                            "visita nada, y el servidor no sabe qué enlace mandaste.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
                Switch(
                    checked = ajustes.vistasPrevias,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = TextoSobreAcento,
                        checkedTrackColor = Cian,
                        uncheckedThumbColor = TextoTerciario,
                        uncheckedTrackColor = BgElev,
                        uncheckedBorderColor = Slate,
                    ),
                )
            }

            val contextoProxy = androidx.compose.ui.platform.LocalContext.current
            // El proxy. Ver `Red`.
            var editandoProxy by remember { mutableStateOf(false) }
            var proxyAhora by remember { mutableStateOf(com.wtfuck.app.datos.Red.actual) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { editandoProxy = true }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.VpnLock,
                    null,
                    tint = if (proxyAhora != null) Cian else Slate,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Proxy", color = TextoPrimario)
                    Text(
                        proxyAhora?.let { "Activado · $it" } ?: "Desactivado. Para redes que bloquean la app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
            }
            if (editandoProxy) {
                DialogoProxy(
                    actual = proxyAhora,
                    onListo = { nuevo ->
                        com.wtfuck.app.datos.Red.fijar(contextoProxy, nuevo)
                        proxyAhora = nuevo
                        editandoProxy = false
                    },
                    onCerrar = { editandoProxy = false },
                )
            }

            Spacer(Modifier.height(10.dp))

            // Explicar el modelo evita que "conocidos" se interprete como la
            // agenda del telefono, que es lo que la gente espera de WhatsApp.
            Surface(
                color = BgSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Que significa \"solo con quien ya hablo\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextoPrimario,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "wtfuck no lee tu agenda del teléfono. Cuenta como conocida " +
                            "cualquier persona con la que ya tengas una conversación directa abierta.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextoSecundario,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Estos ajustes los aplica el servidor, no solo la app: si alguien " +
                            "no puede ver tu foto, tampoco la obtiene pidiendo la direccion directamente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextoSecundario,
                    )
                }
            }


            Spacer(Modifier.height(28.dp))
            HorizontalDivider(color = Slate.copy(alpha = 0.25f))

            // Abajo de todo, donde se pidio y donde no se toca sin querer. El
            // flujo pide confirmar varias veces: ver `DialogoEliminarCuenta`.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { borrando = true }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.DeleteForever, null, tint = Coral, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Borrar cuenta", color = Coral)
                    Text(
                        "Tienes $DIAS_GRACIA_ELIMINACION días para arrepentirte: entrar de nuevo lo cancela.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextoTerciario,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (borrando) {
        FlujoBorrarCuenta(
            onCerrar = { borrando = false },
            onBorrada = {
                borrando = false
                onCuentaBorrada()
            },
        )
    }

    // El dialogo tambien depende de que haya datos: sin ellos no se abre.
    // Es inalcanzable —no hay filas que tocar— pero el compilador lo exige y
    // esta bien que lo exija: es el mismo agujero por otra puerta.
    val cargados = priv
    if (abierto != null && cargados != null) {
        val campo = abierto!!
        val opciones = if (campo == "escribe") Privacidad.NIVELES_ESCRIBE else Privacidad.NIVELES
        val elegido = when (campo) {
            "foto" -> cargados.foto
            "estado" -> cargados.estado
            "escribe" -> cargados.escribe
            "llamadas" -> cargados.llamadas
            "biografia" -> cargados.biografia
            "videollamadas" -> cargados.videollamadas
            "nombre" -> cargados.nombre
            "ultimaVez" -> cargados.ultimaVez
            "busqueda" -> cargados.busqueda
            "comunidades" -> cargados.comunidades
            else -> cargados.grupos
        }
        AlertDialog(
            onDismissRequest = { abierto = null },
            containerColor = BgElev,
            title = {
                Text(
                    when (campo) {
                        "foto" -> "Quien ve mi foto"
                        "estado" -> "Quien ve mi estado"
                        "escribe" -> "Quien me puede escribir"
                        "llamadas" -> "Quien me puede llamar"
                        "biografia" -> "Quien ve mi biografia"
                        "videollamadas" -> "Quien me puede hacer videollamadas"
                        "nombre" -> "Quien ve mi nombre"
                        "ultimaVez" -> "Quien ve mi última conexión"
                        "busqueda" -> "Quien me encuentra por mi usuario"
                        "comunidades" -> "Quien me puede sumar a una comunidad"
                        else -> "Quien me puede agregar a grupos"
                    },
                    color = TextoPrimario,
                )
            },
            text = {
                Column {
                    opciones.forEach { nivel ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    guardar(
                                        when (campo) {
                                            "comunidades" -> cargados.copy(comunidades = nivel)
                                            "foto" -> cargados.copy(foto = nivel)
                                            "estado" -> cargados.copy(estado = nivel)
                                            "escribe" -> cargados.copy(escribe = nivel)
                                            "llamadas" -> cargados.copy(llamadas = nivel)
                                            "biografia" -> cargados.copy(biografia = nivel)
                                            "videollamadas" -> cargados.copy(videollamadas = nivel)
                                            "nombre" -> cargados.copy(nombre = nivel)
                                            "ultimaVez" -> cargados.copy(ultimaVez = nivel)
                                            "busqueda" -> cargados.copy(busqueda = nivel)
                                            else -> cargados.copy(grupos = nivel)
                                        }
                                    )
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                Privacidad.etiqueta(nivel),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (nivel == elegido) Cian else TextoPrimario,
                                modifier = Modifier.weight(1f),
                            )
                            if (nivel == elegido) {
                                Icon(Icons.Filled.Check, null, tint = Cian, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    // Cada ajuste tiene una consecuencia que no es obvia, y
                    // se dice en el momento de elegir y no en un manual.
                    val nota = when (campo) {
                        "escribe" ->
                            "No existe \"nadie\": una cuenta a la que nadie puede escribir no " +
                                "es una cuenta de mensajeria."
                        "ultimaVez" ->
                            "Es reciproco: con \"nadie\" tampoco ves la última conexión de " +
                                "los demas."
                        "nombre" ->
                            "Tu usuario NO se puede ocultar: es la dirección con la que " +
                                "existes aquí. Quien no vea tu nombre verá @tu_usuario."
                        "busqueda" ->
                            "Con \"nadie\" no dejas de ser alcanzable: quien ya habla contigo " +
                                "sigue escribiéndote y los enlaces de invitación siguen " +
                                "funcionando. Solo deja de encontrarte quien teclea tu nombre."
                        "llamadas" ->
                            "Una llamada suena, interrumpe y despierta. Por eso este empieza " +
                                "en \"solo con quien ya hablo\" y no en \"todos\"."
                        else -> null
                    }
                    nota?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextoTerciario,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { abierto = null }) { Text("Cerrar", color = TextoSecundario) }
            },
        )
    }

    if (editandoClave) {
        val activa = claveActiva == true
        DialogoClaveUsuario(
            activa = activa,
            error = errorClave,
            ocupado = guardandoClave,
            onGuardar = { clave -> cambiarClave { app.repo.fijarClaveUsuario(clave) } },
            onQuitar = { cambiarClave { app.repo.quitarClaveUsuario() } },
            onCerrar = { editandoClave = false },
        )
    }

    error?.let { msg ->
        AlertDialog(
            onDismissRequest = { error = null },
            containerColor = BgElev,
            title = { Text("No se pudo guardar", color = TextoPrimario) },
            text = { Text(msg, color = TextoSecundario) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("Entendido", color = Cian) } },
        )
    }
}

@Composable
private fun Ajuste(icono: ImageVector, titulo: String, valor: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = Cian, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge, color = TextoPrimario)
            Spacer(Modifier.height(2.dp))
            Text(
                Privacidad.etiqueta(valor),
                style = MaterialTheme.typography.bodyMedium,
                color = TextoSecundario,
            )
        }
    }
}


/**
 * Elegir el proxy: tipo, direccion y puerto, con "Probar" antes de guardar.
 * Ver `Red` para lo que cubre y lo que no.
 */
@Composable
private fun DialogoProxy(
    actual: com.wtfuck.app.datos.Red.ConfigProxy?,
    onListo: (com.wtfuck.app.datos.Red.ConfigProxy?) -> Unit,
    onCerrar: () -> Unit,
) {
    val ambito = rememberCoroutineScope()
    var tipo by remember { mutableStateOf(actual?.tipo ?: com.wtfuck.app.datos.Red.Tipo.SOCKS5) }
    var host by remember { mutableStateOf(actual?.host.orEmpty()) }
    var puerto by remember { mutableStateOf(actual?.puerto?.toString() ?: "9050") }
    var resultado by remember { mutableStateOf<String?>(null) }
    var probando by remember { mutableStateOf(false) }
    val problema = com.wtfuck.app.datos.Red.problemaCon(host, puerto)
    fun config() = com.wtfuck.app.datos.Red.ConfigProxy(tipo, host.trim(), puerto.trim().toInt())

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        title = { Text("Proxy", color = TextoPrimario) },
        text = {
            Column {
                Row {
                    com.wtfuck.app.datos.Red.Tipo.entries.forEach { t ->
                        FilterChip(
                            selected = tipo == t,
                            onClick = { tipo = t; resultado = null },
                            label = { Text(t.etiqueta) },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = host, onValueChange = { host = it; resultado = null },
                    label = { Text("Dirección") }, singleLine = true,
                    placeholder = { Text("127.0.0.1") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = puerto, onValueChange = { puerto = it.filter(Char::isDigit).take(5); resultado = null },
                    label = { Text("Puerto") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (host.isNotBlank() && problema != null) {
                    Text(problema, color = Coral, style = MaterialTheme.typography.bodySmall)
                }
                resultado?.let {
                    Text(it, color = if (it.startsWith("Conect")) Cian else Coral, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Cubre los mensajes, los archivos y todo lo demás de la app, menos las " +
                        "llamadas y las notificaciones push. El proxy ve que hablas con el " +
                        "servidor, pero no qué: la conexión va cifrada dentro del túnel. " +
                        "Sirve, por ejemplo, el de Orbot (SOCKS5, 127.0.0.1:9050).",
                    color = TextoTerciario,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(
                    enabled = problema == null && !probando,
                    onClick = {
                        probando = true
                        resultado = "Probando…"
                        val c = config()
                        ambito.launch {
                            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.wtfuck.app.datos.Red.probar(c, com.wtfuck.app.BuildConfig.SERVIDOR)
                            }
                            probando = false
                            resultado = r.fold(
                                { "Conectó con el servidor en $it ms." },
                                { "No conectó: ${it.message ?: it.javaClass.simpleName}" },
                            )
                        }
                    },
                ) { Text("Probar", color = Cian) }
                TextButton(enabled = problema == null, onClick = { onListo(config()) }) { Text("Guardar", color = Cian) }
            }
        },
        dismissButton = {
            Row {
                if (actual != null) {
                    TextButton(onClick = { onListo(null) }) { Text("Quitar", color = Coral) }
                }
                TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) }
            }
        },
    )
}
