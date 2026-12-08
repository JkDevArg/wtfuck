package com.wtfuck.app.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.ApiCliente
import com.wtfuck.app.datos.BorradorEstado
import com.wtfuck.app.datos.BorradoresEstado
import com.wtfuck.app.datos.ChatFila
import com.wtfuck.app.datos.HistoriaEnt
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.VistasDeHistoria
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * La puerta a los estados: lo que se abre al tocar un anillo o el "+".
 *
 * ## Por que existe
 *
 * Los estados se abren desde dos sitios -la barra de la lista de chats y la
 * pestaña Social- y lo que pasa despues es lo mismo en los dos: el visor, el
 * editor con su borrador, "quien lo vio", el aviso si algo falla. Escrito dos
 * veces, la primera diferencia entre las copias seria un bug que solo se ve
 * desde una de las dos pantallas. Asi que cada pantalla dibuja SUS filas y le
 * pide a esto que abra; el resto vive una vez, en [CapaEstados].
 */
@Stable
class PuertaEstados internal constructor() {
    internal var abiertoDe by mutableStateOf<String?>(null)
    internal var pidiendoCrear by mutableStateOf(false)

    /** Abre el visor con los estados de [autor]. */
    fun ver(autor: String) {
        abiertoDe = autor
    }

    /** Abre el editor, ofreciendo antes el borrador si hay uno. */
    fun crear() {
        pidiendoCrear = true
    }
}

@Composable
fun rememberPuertaEstados(): PuertaEstados = remember { PuertaEstados() }

/**
 * Cuando pregunto por ultima vez la barra de la lista de chats. Fuera del
 * composable para que sobreviva a cambiar de pestaña, que es justo lo que
 * hace que la lista se vuelva a componer. Ver `tocaSincronizarBarra`.
 */
internal var ultimaSincronizacionBarra = 0L

/**
 * Lo ultimo que vio la barra, con de quien era. Ver su uso en `ChatsPantalla`.
 * Con el usuario al lado para que otra cuenta en el mismo proceso no vea, ni
 * un instante, los estados de la anterior.
 */
internal var historiasDeLaBarra: Pair<String, List<HistoriaEnt>> = "" to emptyList()

/**
 * La foto de cada autor, sacada de los chats directos, que ya la conocen con
 * su version, y la mia de mi perfil. Sin chat directo no hay foto: se dibujan
 * las iniciales, que es mejor que pedirle al servidor el perfil de cada uno.
 */
fun fotosDeAutores(chats: List<ChatFila>, yo: String, miVersionAvatar: Long?): Map<String, String?> =
    buildMap {
        chats.forEach { c ->
            if (c.tipo == "directa" && c.avatarVersion > 0) {
                put(c.nombre, ApiCliente.urlImagen(c.avatarUsername.ifBlank { c.nombre }, "avatar", c.avatarVersion))
            }
        }
        if (miVersionAvatar != null) put(yo, ApiCliente.urlImagen(yo, "avatar", miVersionAvatar))
    }

/**
 * Como llamo yo a cada autor: el titulo de su chat directo, que es mi alias si
 * la tengo agendada o su usuario si no. Nunca el nombre que se puso a si misma
 * (ver `ChatFila.titulo`).
 */
fun nombresDeAutores(chats: List<ChatFila>): Map<String, String> =
    buildMap { chats.forEach { c -> if (c.tipo == "directa") put(c.nombre, c.titulo) } }

/** Una vuelta del editor: con que id guarda su borrador y desde que borrador arranca. */
private data class SesionEditor(val id: String, val desde: BorradorEstado?)

/**
 * El visor, el editor y lo que cuelga de ellos. Ver [PuertaEstados].
 *
 * [historias] es lo que la pantalla ya tiene cargado: el visor se arma con
 * eso y no con otra consulta, para que lo que se abre sea lo mismo que se ve.
 */
@Composable
fun CapaEstados(puerta: PuertaEstados, historias: List<HistoriaEnt>, yo: String) {
    val app = LocalContext.current.applicationContext as WtfuckApp
    val ambito = rememberCoroutineScope()

    var editor by remember { mutableStateOf<SesionEditor?>(null) }
    var oferta by remember { mutableStateOf<BorradorEstado?>(null) }
    var publicando by remember { mutableStateOf(false) }
    var errorPublicar by remember { mutableStateOf<String?>(null) }
    var vistasDe by remember { mutableStateOf<VistasDeHistoria?>(null) }
    var vistasDeId by remember { mutableStateOf("") }
    var aviso by remember { mutableStateOf<String?>(null) }

    // Abrir el editor pasa primero por el borrador: si hay uno, se ofrece. Se
    // pregunta ANTES de abrir y no dentro del editor, para que retomarlo no
    // sea abrir un editor vacio y despues llenarlo bajo el dedo.
    LaunchedEffect(puerta.pidiendoCrear) {
        if (!puerta.pidiendoCrear) return@LaunchedEffect
        val guardado = runCatching { app.repo.borradores.cargar() }.getOrNull()
        puerta.pidiendoCrear = false
        if (guardado == null) editor = SesionEditor(UUID.randomUUID().toString(), null)
        else oferta = guardado
    }

    oferta?.let { b ->
        AlertDialog(
            onDismissRequest = { oferta = null },
            containerColor = BgElev,
            title = { Text("Tienes un estado sin publicar", color = TextoPrimario) },
            text = {
                Text(
                    BorradoresEstado.etiqueta(b) + ", guardado " +
                        BorradoresEstado.antiguedad(System.currentTimeMillis() - b.actualizadoEn) + ".\n\n" +
                        "Está solo en este teléfono y se borra solo a los 7 días.",
                    color = TextoSecundario,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    oferta = null
                    editor = SesionEditor(b.id, b)
                }) { Text("Retomar", color = Cian) }
            },
            dismissButton = {
                // Descartar y empezar de cero: quien toco "+" queria crear
                // algo, y cerrarle el editor ahora seria hacerle tocar dos veces.
                TextButton(onClick = {
                    oferta = null
                    app.ambito.launch { app.repo.borradores.descartar(b.id) }
                    editor = SesionEditor(UUID.randomUUID().toString(), null)
                }) { Text("Descartar", color = Coral) }
            },
        )
    }

    puerta.abiertoDe?.let { autor ->
        val suyas = historias.filter { it.autor == autor && it.conContenido }
        VisorHistorias(
            delAutor = autor,
            historias = suyas,
            miUsuario = yo,
            onVista = { id -> ambito.launch { app.repo.verHistoria(id) } },
            onRetirar = { id ->
                ambito.launch {
                    app.repo.retirarHistoria(id)
                    if (suyas.size <= 1) puerta.abiertoDe = null
                }
            },
            onVerQuienes = { id -> ambito.launch { vistasDeId = id; vistasDe = app.repo.vistasDeHistoria(id) } },
            onDescargar = { id -> ambito.launch { app.repo.descargarArchivoDeHistoria(id) } },
            onResponder = { id, texto ->
                puerta.abiertoDe = null
                ambito.launch {
                    app.repo.responderHistoria(id, texto)
                        .onFailure { aviso = it.message ?: "No se pudo responder." }
                }
            },
            onCerrar = { puerta.abiertoDe = null },
            onReaccionar = { id, emoji ->
                ambito.launch {
                    app.repo.responderHistoria(id, emoji)
                        .onFailure { aviso = it.message ?: "No se pudo reaccionar." }
                }
            },
            reaccionesDe = { id -> app.repo.reaccionesA(id) },
            miReaccionDe = { id -> app.repo.miReaccionA(id) },
        )
    }

    editor?.let { sesion ->
        EditorDeEstado(
            publicando = publicando,
            error = errorPublicar,
            borradorId = sesion.id,
            borrador = sesion.desde,
            onPublicar = { nuevo ->
                // El editor se cierra solo si salio bien: un fallo de red no
                // puede costar la foto elegida ni lo que se escribio.
                publicando = true
                errorPublicar = null
                ambito.launch {
                    app.repo.publicarHistoria(nuevo.texto, nuevo.fondo, nuevo.medio, nuevo.renderizado, nuevo.menciones)
                        .onSuccess {
                            editor = null
                            // Publicado: el borrador sobra, con su archivo.
                            app.ambito.launch { app.repo.borradores.descartar(sesion.id) }
                        }
                        .onFailure { errorPublicar = it.message ?: "No se pudo publicar." }
                    publicando = false
                }
            },
            // En el ambito de la app y no en el de la pantalla: guardar se pide
            // justo al cerrar el editor, y copiar un video no puede cortarse
            // porque el editor ya no esta.
            onGuardarBorrador = { b -> app.ambito.launch { app.repo.borradores.guardar(b) } },
            onDescartarBorrador = { app.ambito.launch { app.repo.borradores.descartar(sesion.id) } },
            onCerrar = { editor = null; errorPublicar = null },
        )
    }

    vistasDe?.let { v ->
        val reacciones by remember(vistasDeId) { app.repo.reaccionesA(vistasDeId) }.collectAsState(emptyMap())
        HojaVistasHistoria(vistas = v, onCerrar = { vistasDe = null }, reacciones = reacciones)
    }

    aviso?.let { msg ->
        AlertDialog(
            onDismissRequest = { aviso = null },
            containerColor = BgElev,
            title = { Text("No se pudo", color = TextoPrimario) },
            text = { Text(msg, color = TextoSecundario) },
            confirmButton = { TextButton(onClick = { aviso = null }) { Text("Entendido", color = Cian) } },
        )
    }
}
