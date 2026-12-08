package com.wtfuck.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.LlamadasProgramadas
import com.wtfuck.app.datos.MensajeEnt
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.LlamadaProgramada
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * La tarjeta de una llamada programada, dentro de su burbuja. Ver
 * `datos.LlamadasProgramadas`.
 *
 * A la hora, "Llamar ahora"; antes, "Avisarme antes", que es un
 * recordatorio de mensaje como cualquier otro: solo en este telefono.
 */
@Composable
fun TarjetaLlamadaProgramada(
    m: MensajeEnt,
    lp: LlamadaProgramada,
    onLlamar: (Boolean) -> Unit,
) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as WtfuckApp
    val ambito = rememberCoroutineScope()
    val recordatorios by remember(m.conversacionId) { app.repo.recordatoriosDe(m.conversacionId) }
        .collectAsState(initial = emptyList())
    val recordando = recordatorios.any { it.mensajeId == m.id }

    // La hora avanza con la tarjeta a la vista: el boton de llamar aparece
    // solo cuando toca, sin salir y volver a entrar al chat.
    val ahora by produceState(System.currentTimeMillis(), lp.cuandoMs) {
        while (true) {
            delay(30_000L)
            value = System.currentTimeMillis()
        }
    }
    val pasada = LlamadasProgramadas.pasada(lp.cuandoMs, ahora)

    Column(Modifier.widthIn(min = 230.dp, max = 290.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (lp.conVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                null,
                tint = if (pasada) TextoTerciario else Cian,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(LlamadasProgramadas.rotulo(lp.conVideo, pasada), color = TextoTerciario, fontSize = 11.sp)
        }
        Spacer(Modifier.height(5.dp))
        Text(lp.titulo, color = TextoPrimario, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Schedule, null, tint = TextoTerciario, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(LlamadasProgramadas.fecha(lp.cuandoMs), color = TextoSecundario, fontSize = 12.sp)
        }

        if (!pasada) {
            Spacer(Modifier.height(10.dp))
            if (LlamadasProgramadas.abierta(lp.cuandoMs, ahora)) {
                Button(
                    onClick = { onLlamar(lp.conVideo) },
                    colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(if (lp.conVideo) Icons.Filled.Videocam else Icons.Filled.Call, null,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Llamar ahora")
                }
            } else {
                val aviso = LlamadasProgramadas.horaDeAviso(lp.cuandoMs, ahora)
                OutlinedButton(
                    onClick = {
                        ambito.launch {
                            runCatching {
                                if (recordando) app.repo.quitarRecordatorio(m.id)
                                else if (aviso != null) app.repo.recordar(m, aviso)
                            }
                        }
                    },
                    enabled = recordando || aviso != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        if (recordando) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsNone,
                        null, tint = Cian, modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (recordando) "Te aviso antes de que empiece" else "Avisarme antes",
                        color = if (recordando) Cian else TextoPrimario,
                    )
                }
            }
        }
    }
}

private val fmtDia = SimpleDateFormat("EEE dd/MM", Locale.forLanguageTag("es-PE"))
private val fmtHora = SimpleDateFormat("HH:mm", Locale.forLanguageTag("es-PE"))

/** Crear una llamada programada: titulo, dia, hora, y si es con video. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaProgramarLlamada(
    onProgramar: (titulo: String, cuando: Long, conVideo: Boolean) -> Unit,
    onCerrar: () -> Unit,
) {
    var titulo by remember { mutableStateOf("Llamada") }
    var conVideo by remember { mutableStateOf(false) }
    // La proxima hora en punto: una llamada suele ser pronto.
    var cuando by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }
    var eligiendoDia by remember { mutableStateOf(false) }
    var eligiendoHora by remember { mutableStateOf(false) }
    val enElFuturo = cuando > System.currentTimeMillis()

    ModalBottomSheet(
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate) },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text("Programar llamada", style = MaterialTheme.typography.titleMedium, color = TextoPrimario)
            Spacer(Modifier.height(4.dp))
            Text(
                "Llega como un mensaje con la fecha. A la hora, cualquiera del chat puede llamar " +
                    "desde ahí; nadie entra solo.",
                style = MaterialTheme.typography.bodySmall,
                color = TextoSecundario,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = titulo,
                onValueChange = { if (it.length <= LlamadasProgramadas.MAX_TITULO) titulo = it.replace('\n', ' ') },
                label = { Text("Titulo", color = TextoTerciario) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Cian, unfocusedBorderColor = Slate,
                    focusedTextColor = TextoPrimario, unfocusedTextColor = TextoPrimario,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { eligiendoDia = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.CalendarMonth, null, tint = Cian, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(fmtDia.format(Date(cuando)), color = TextoPrimario, fontSize = 13.sp)
                }
                OutlinedButton(onClick = { eligiendoHora = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Schedule, null, tint = Cian, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(fmtHora.format(Date(cuando)), color = TextoPrimario, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "De voz", true to "Videollamada").forEach { (video, texto) ->
                    FilterChip(
                        selected = conVideo == video,
                        onClick = { conVideo = video },
                        label = { Text(texto) },
                        leadingIcon = {
                            Icon(if (video) Icons.Filled.Videocam else Icons.Filled.Call, null,
                                modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = BgBase,
                            labelColor = TextoSecundario,
                            iconColor = TextoSecundario,
                            selectedContainerColor = Cian.copy(alpha = 0.2f),
                            selectedLabelColor = Cian,
                            selectedLeadingIconColor = Cian,
                        ),
                    )
                }
            }
            if (!enElFuturo) {
                Spacer(Modifier.height(6.dp))
                Text("Elige una hora que todavía no haya pasado.", color = Coral, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onProgramar(titulo.trim().ifBlank { "Llamada" }, cuando, conVideo) },
                enabled = enElFuturo,
                colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Programar") }
            Spacer(Modifier.height(22.dp))
        }
    }

    if (eligiendoDia) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = cuando)
        DatePickerDialog(
            onDismissRequest = { eligiendoDia = false },
            colors = DatePickerDefaults.colors(containerColor = BgElev),
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { dia ->
                        // El selector devuelve medianoche UTC: se toma el dia
                        // de ahi y se conserva la hora ya elegida.
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = dia }
                        cuando = Calendar.getInstance().apply {
                            timeInMillis = cuando
                            set(Calendar.YEAR, utc.get(Calendar.YEAR))
                            set(Calendar.MONTH, utc.get(Calendar.MONTH))
                            set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
                        }.timeInMillis
                    }
                    eligiendoDia = false
                }) { Text("Listo", color = Cian) }
            },
        ) { DatePicker(state = estado, colors = DatePickerDefaults.colors(containerColor = BgElev)) }
    }

    if (eligiendoHora) {
        val cal = Calendar.getInstance().apply { timeInMillis = cuando }
        val estado = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { eligiendoHora = false },
            containerColor = BgElev,
            text = { TimePicker(state = estado) },
            confirmButton = {
                TextButton(onClick = {
                    cuando = Calendar.getInstance().apply {
                        timeInMillis = cuando
                        set(Calendar.HOUR_OF_DAY, estado.hour)
                        set(Calendar.MINUTE, estado.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    eligiendoHora = false
                }) { Text("Listo", color = Cian) }
            },
            dismissButton = {
                TextButton(onClick = { eligiendoHora = false }) { Text("Cancelar", color = TextoSecundario) }
            },
        )
    }
}
