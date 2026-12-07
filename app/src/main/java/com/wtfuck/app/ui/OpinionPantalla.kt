package com.wtfuck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.ApiError
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.EstadoOpinion
import com.wtfuck.protocol.MiOpinion
import com.wtfuck.protocol.OpinionReq
import com.wtfuck.protocol.TipoOpinion
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Tu opinión": el buzón de sugerencias de la app.
 *
 * ## Lo que esta pantalla dice ARRIBA, y por qué
 *
 * Una opinión NO va cifrada de extremo a extremo: la lee el equipo desde la
 * consola. Es la tercera excepción declarada al buzón tonto (ver
 * `protocol/Opiniones.kt`), y vale la misma regla que con las denuncias: la
 * persona tiene que saberlo antes de enviar, no descubrirlo después. Por eso el
 * aviso va antes del campo de texto y en ámbar, no en letra chica al pie.
 *
 * ## Por qué "Mis opiniones" está en la misma pantalla
 *
 * Porque cerrar el círculo es lo que hace que alguien mande la segunda. Una
 * sugerencia que desaparece sin respuesta enseña que no vale la pena; ver
 * "Planificada" o "Hecha", y lo que contestó el equipo, enseña lo contrario.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpinionPantalla(onAtras: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as WtfuckApp
    val ambito = rememberCoroutineScope()

    var tipo by rememberSaveable { mutableStateOf(TipoOpinion.SUGERENCIA) }
    var texto by rememberSaveable { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var enviada by remember { mutableStateOf(false) }
    var mias by remember { mutableStateOf<List<MiOpinion>>(emptyList()) }

    suspend fun recargar() {
        mias = runCatching { app.repo.misOpiniones() }.getOrDefault(mias)
    }
    LaunchedEffect(Unit) { recargar() }

    val largo = texto.trim().length
    val valido = largo >= OpinionReq.MIN_TEXTO && largo <= OpinionReq.MAX_TEXTO

    Scaffold(
        containerColor = BgBase,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgSurface),
                navigationIcon = {
                    IconButton(onClick = onAtras) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = TextoPrimario)
                    }
                },
                title = { Text("Tu opinión", color = TextoPrimario, maxLines = 1) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 32.dp),
        ) {
            item {
                Text(
                    "¿Qué mejorarías? ¿Algo no funciona? Escríbelo y le llega al equipo que hace la app.",
                    color = TextoSecundario, fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                AvisoNoCifrado()
                Spacer(Modifier.height(16.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TipoOpinion.TODOS.forEach { t ->
                        FilterChip(
                            selected = tipo == t,
                            onClick = { tipo = t },
                            label = { Text(etiquetaTipo(t)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Cian.copy(alpha = 0.18f),
                                selectedLabelColor = Cian,
                                labelColor = TextoSecundario,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = texto,
                    onValueChange = {
                        if (it.length <= OpinionReq.MAX_TEXTO) texto = it
                        enviada = false; aviso = null
                    },
                    placeholder = {
                        Text(
                            when (tipo) {
                                TipoOpinion.ERROR -> "Qué pasó, qué esperabas y en qué pantalla"
                                TipoOpinion.SUGERENCIA -> "Me gustaría que la app…"
                                else -> "Escribe tu comentario"
                            },
                            color = TextoTerciario,
                        )
                    },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cian, unfocusedBorderColor = Slate,
                        focusedTextColor = TextoPrimario, unfocusedTextColor = TextoPrimario,
                        cursorColor = Cian,
                    ),
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            aviso != null -> aviso!!
                            enviada -> "¡Gracias! La recibimos."
                            largo in 1 until OpinionReq.MIN_TEXTO -> "Cuéntanos un poco más"
                            else -> ""
                        },
                        color = if (aviso != null) Coral else if (enviada) Cian else TextoTerciario,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text("$largo/${OpinionReq.MAX_TEXTO}", color = TextoTerciario, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        enviando = true; aviso = null
                        ambito.launch {
                            runCatching { app.repo.enviarOpinion(tipo, texto.trim()) }
                                .onSuccess {
                                    texto = ""; enviada = true
                                    mias = listOf(it) + mias
                                }
                                .onFailure {
                                    aviso = (it as? ApiError)?.message ?: "No se pudo enviar. Revisa tu conexión."
                                }
                            enviando = false
                        }
                    },
                    enabled = valido && !enviando,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
                ) { Text(if (enviando) "Enviando…" else "Enviar") }

                if (mias.isNotEmpty()) {
                    Spacer(Modifier.height(26.dp))
                    Text(
                        "MIS OPINIONES", color = TextoTerciario, fontSize = 11.sp,
                        letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
                    )
                }
            }
            items(mias, key = { it.id }) { o ->
                TarjetaMiOpinion(o)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun AvisoNoCifrado() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Ambar.copy(alpha = 0.10f))
            .border(1.dp, Ambar.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Info, null, tint = Ambar, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "Esto no va cifrado de extremo a extremo: lo lee el equipo, junto con tu usuario, " +
                "la plataforma y la versión de la app. No incluyas contraseñas ni datos privados.",
            color = TextoPrimario, fontSize = 13.sp,
        )
    }
}

@Composable
private fun TarjetaMiOpinion(o: MiOpinion) {
    val (etq, color) = estadoVisible(o.estado)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(BgElev)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(etiquetaTipo(o.tipo), color = TextoSecundario, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(" · " + fechaCorta(o.creadoEn), color = TextoTerciario, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(
                etq, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(o.texto, color = TextoPrimario, fontSize = 14.sp, maxLines = 6)
        o.respuesta?.let {
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Cian.copy(alpha = 0.08f))
                    .padding(10.dp),
            ) {
                Text("Respuesta del equipo", color = Cian, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(it, color = TextoPrimario, fontSize = 13.sp)
            }
        }
    }
}

private fun etiquetaTipo(t: String) = when (t) {
    TipoOpinion.SUGERENCIA -> "Sugerencia"
    TipoOpinion.ERROR -> "Error"
    else -> "Otro"
}

@Composable
private fun estadoVisible(e: String): Pair<String, Color> = when (e) {
    EstadoOpinion.LEIDA -> "Leída" to TextoSecundario
    EstadoOpinion.PLANIFICADA -> "Planificada" to Ambar
    EstadoOpinion.HECHA -> "Hecha" to Cian
    EstadoOpinion.DESCARTADA -> "Descartada" to Coral
    else -> "Enviada" to TextoTerciario
}

private fun fechaCorta(ms: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale("es", "PE")).format(Date(ms))
