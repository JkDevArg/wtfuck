package com.wtfuck.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.ApiError
import com.wtfuck.app.datos.Repositorio
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.ClaveUsuario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// ============================================================================
//  Clave de usuario: pedirla al abrir un chat, y activarla en Privacidad.
//  Ver `protocol/ClaveUsuario.kt`.
// ============================================================================

/**
 * Que hacer con el fallo de abrir una directa. Logica pura: es lo que decide
 * si aparece el dialogo, y por eso tiene prueba propia.
 */
enum class FalloAlAbrir {
    /** El servidor pide la clave: se ofrece el dialogo. */
    PEDIR_CLAVE,

    /** Se mando una clave y no era: el dialogo sigue abierto, con el aviso. */
    CLAVE_INCORRECTA,

    /** Cualquier otra cosa: el motivo del servidor, tal cual, como siempre. */
    OTRO;

    companion object {
        fun de(e: Throwable): FalloAlAbrir = when ((e as? ApiError)?.tipo) {
            ClaveUsuario.ERROR_REQUERIDA -> PEDIR_CLAVE
            ClaveUsuario.ERROR_INCORRECTA -> CLAVE_INCORRECTA
            else -> OTRO
        }
    }
}

/**
 * Abre directas por @usuario sabiendo pedir la clave.
 *
 * Existe para que las cinco puertas a un chat directo (Nuevo chat, Contactos
 * dos veces, el perfil de alguien, tocar un contacto compartido) se porten
 * igual sin repetir el dialogo en cada una. Sin esto, la que se olvidara
 * mostraria "hace falta su clave" como un error sin salida.
 */
class AbridorDeDirectas internal constructor(
    private val repo: Repositorio,
    private val ambito: CoroutineScope,
) {
    internal class Pedido(
        val usuario: String,
        val duracionMs: Long,
        val alFallar: (String?) -> Unit,
        val alAbrir: (String) -> Unit,
    )

    internal var pedido by mutableStateOf<Pedido?>(null)
    internal var aviso by mutableStateOf<String?>(null)
    internal var enviando by mutableStateOf(false)

    /**
     * Abre (o crea) el chat con [usuario]. Si hace falta su clave, la pide y
     * reintenta; [alAbrir] recibe el id del chat. [alFallar] recibe el motivo
     * de cualquier otro rechazo, como antes.
     */
    fun abrir(
        usuario: String,
        duracionMs: Long = 0,
        alFallar: (String?) -> Unit,
        alAbrir: (String) -> Unit,
    ) {
        ambito.launch {
            runCatching { repo.nuevaDirecta(usuario, duracionMs) }
                .onSuccess(alAbrir)
                .onFailure { e ->
                    if (FalloAlAbrir.de(e) == FalloAlAbrir.OTRO) {
                        alFallar(e.message)
                    } else {
                        aviso = null
                        pedido = Pedido(usuario, duracionMs, alFallar, alAbrir)
                    }
                }
        }
    }

    /**
     * Para quien ya sabe que hace falta la clave -porque abrio por otro
     * camino y el servidor la pidio-: muestra el dialogo sin volver a probar
     * sin ella.
     */
    fun pedirClave(
        usuario: String,
        duracionMs: Long = 0,
        alFallar: (String?) -> Unit,
        alAbrir: (String) -> Unit,
    ) {
        aviso = null
        pedido = Pedido(usuario, duracionMs, alFallar, alAbrir)
    }

    internal fun reintentar(clave: String) {
        val p = pedido ?: return
        enviando = true
        ambito.launch {
            runCatching { repo.nuevaDirecta(p.usuario, p.duracionMs, clave) }
                .onSuccess { id ->
                    pedido = null
                    p.alAbrir(id)
                }
                .onFailure { e ->
                    when (FalloAlAbrir.de(e)) {
                        // Se queda abierto para corregirla: cerrarlo obligaria
                        // a volver a buscar a la persona para un error de tecla.
                        FalloAlAbrir.CLAVE_INCORRECTA, FalloAlAbrir.PEDIR_CLAVE ->
                            aviso = e.message
                        // El 429 de demasiados intentos tambien se muestra aqui:
                        // es una respuesta a la clave, no un error de la pantalla.
                        FalloAlAbrir.OTRO -> if ((e as? ApiError)?.codigo == 429) {
                            aviso = e.message
                        } else {
                            pedido = null
                            p.alFallar(e.message)
                        }
                    }
                }
            enviando = false
        }
    }

    internal fun cancelar() {
        pedido = null
        aviso = null
    }
}

/**
 * El [AbridorDeDirectas] de esta pantalla. Dibuja el dialogo de la clave
 * cuando hace falta, asi que basta con llamarlo una vez arriba de todo.
 */
@Composable
fun rememberAbridorDeDirectas(): AbridorDeDirectas {
    val app = LocalContext.current.applicationContext as WtfuckApp
    val ambito = rememberCoroutineScope()
    val abridor = remember { AbridorDeDirectas(app.repo, ambito) }
    abridor.pedido?.let { p ->
        DialogoPedirClave(
            usuario = p.usuario,
            aviso = abridor.aviso,
            enviando = abridor.enviando,
            onEnviar = abridor::reintentar,
            onCerrar = abridor::cancelar,
        )
    }
    return abridor
}

@Composable
private fun DialogoPedirClave(
    usuario: String,
    aviso: String?,
    enviando: Boolean,
    onEnviar: (String) -> Unit,
    onCerrar: () -> Unit,
) {
    var clave by remember { mutableStateOf("") }
    // Se valida con la forma de COMPARAR, que corrige O e I: al copiar la de
    // otro no se le hace elegir entre "0" y "O".
    val lista = ClaveUsuario.paraComparar(clave) != null

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        title = { Text("Clave de usuario", color = TextoPrimario) },
        text = {
            Column {
                Text(
                    "@$usuario pide su clave de usuario para que le escriban por primera vez. " +
                        "Si no la tienes, pídesela por otro medio.",
                    color = TextoSecundario,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = clave,
                    onValueChange = { clave = it.uppercase().take(ClaveUsuario.MAX + 2) },
                    label = { Text("Su clave") },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                aviso?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Coral, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = lista && !enviando, onClick = { onEnviar(clave) }) {
                Text(if (enviando) "Comprobando…" else "Abrir chat", color = Cian)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) }
        },
    )
}

/**
 * Activar, cambiar o quitar la clave propia. Va en Privacidad.
 *
 * El servidor guarda solo el hash, asi que aqui no se puede MOSTRAR la clave
 * actual: se dice si esta activa y nada mas. Se le avisa a la persona antes de
 * guardarla, porque descubrirlo despues -cuando quiere dictarla- es peor.
 */
@Composable
internal fun DialogoClaveUsuario(
    activa: Boolean,
    onGuardar: (String) -> Unit,
    onQuitar: () -> Unit,
    onCerrar: () -> Unit,
    error: String?,
    ocupado: Boolean,
) {
    var clave by remember { mutableStateOf("") }
    val problema = ClaveUsuario.problema(clave)

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        title = { Text(if (activa) "Cambiar tu clave de usuario" else "Activar clave de usuario", color = TextoPrimario) },
        text = {
            Column {
                Text(
                    "Quien todavía no tiene un chat contigo va a necesitar esta clave para " +
                        "escribirte buscándote por tu usuario. Tus chats de ahora no cambian, " +
                        "y tu enlace de contacto sigue funcionando sin clave.",
                    color = TextoSecundario,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = clave,
                    onValueChange = { clave = it.uppercase().take(ClaveUsuario.MAX + 2) },
                    label = { Text(if (activa) "Clave nueva" else "Clave") },
                    supportingText = {
                        Text(
                            if (clave.isEmpty()) "De ${ClaveUsuario.MIN} a ${ClaveUsuario.MAX} letras o números, sin I, O ni U."
                            else problema ?: "Anótala: después no se puede volver a ver.",
                        )
                    },
                    isError = clave.isNotEmpty() && problema != null,
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = Coral, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = problema == null && !ocupado, onClick = { onGuardar(clave) }) {
                Text(if (activa) "Cambiar" else "Activar", color = Cian)
            }
        },
        dismissButton = {
            Row {
                if (activa) {
                    TextButton(enabled = !ocupado, onClick = onQuitar) { Text("Quitar", color = Coral) }
                }
                TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) }
            }
        },
    )
}
