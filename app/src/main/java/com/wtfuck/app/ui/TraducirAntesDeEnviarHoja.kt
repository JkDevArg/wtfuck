package com.wtfuck.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.IdiomaDestino
import com.wtfuck.app.datos.TraducirAntesDeEnviar
import com.wtfuck.app.datos.TraducirAntesDeEnviar.Motivo
import com.wtfuck.app.datos.TraducirAntesDeEnviar.Version
import com.wtfuck.app.ui.theme.*
import kotlinx.coroutines.launch

/**
 * "Traducir antes de enviar": se elige el idioma, se mira la traduccion -que
 * se puede corregir- y se decide que sale. Ver `TraducirAntesDeEnviar`.
 *
 * ## Por que es una hoja y no un boton que traduce el campo
 *
 * Porque nada se manda sin que la persona lo vea: el original y la traduccion
 * quedan uno encima del otro hasta que elige. Reemplazar el texto del campo
 * en silencio haria facil mandar algo que no se reviso.
 *
 * @param original lo escrito en el compositor al abrir la hoja.
 * @param sugerirIdiomaVisto si se puede sugerir el idioma en que escribe la
 *   otra persona. Solo en directas: en un grupo no hay "su" idioma.
 * @param onEnviar manda ESTE texto por el camino normal del compositor (con la
 *   respuesta citada y la vista previa del enlace que correspondan).
 * @param onAlCampo deja este texto en el compositor, para seguir editandolo o
 *   usar "enviar sin sonido" o "programar" desde el boton de enviar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaTraducirAntesDeEnviar(
    conversacionId: String,
    original: String,
    sugerirIdiomaVisto: Boolean,
    onEnviar: (String) -> Unit,
    onAlCampo: (String) -> Unit,
    onCerrar: () -> Unit,
) {
    // En el ambito de la app y no en el de la hoja: lo que se recuerda tiene
    // que guardarse aunque la hoja se cierre en el mismo toque.
    val app = LocalContext.current.applicationContext as WtfuckApp

    var origen by remember { mutableStateOf<String?>(null) }
    var destinos by remember { mutableStateOf<List<IdiomaDestino>>(emptyList()) }
    var motivo by remember { mutableStateOf(Motivo.NINGUNO) }
    var elegido by remember { mutableStateOf<String?>(null) }
    var traduccion by remember { mutableStateOf<String?>(null) }
    var traduciendo by remember { mutableStateOf(false) }
    /** Lo que el telefono no pudo hacer, en palabras: ver `NoEnEsteTelefono`. */
    var problema by remember { mutableStateOf<String?>(null) }
    var cargado by remember { mutableStateOf(false) }

    // Al abrir: de que idioma parte lo escrito, a cuales sabe traducir el
    // telefono y que se propone para este chat. Todo en el aparato.
    LaunchedEffect(original) {
        val o = app.repo.idiomaDeLoEscrito(original)
        origen = o
        val lista = runCatching { app.repo.idiomasParaTraducir(o) }
            .onFailure { problema = it.message }
            .getOrDefault(emptyList())
        val e = TraducirAntesDeEnviar.elegir(
            recordado = app.repo.idiomaAlEnviar(conversacionId),
            visto = if (sugerirIdiomaVisto) app.repo.idiomaVistoEn(conversacionId) else null,
            origen = o,
            destinos = lista,
        )
        destinos = TraducirAntesDeEnviar.ordenarDestinos(lista, o, e.idioma)
        motivo = e.motivo
        elegido = e.idioma.takeIf { e.motivo != Motivo.YA_ESTA }
        if (lista.isEmpty() && problema == null) {
            problema = "Este teléfono no sabe traducir del ${TraducirAntesDeEnviar.nombreIdioma(o)} sin internet."
        }
        cargado = true
    }

    // Cada vez que cambia el idioma elegido, se traduce de nuevo. Si la
    // persona ya habia corregido la traduccion anterior, se pierde: era de
    // otro idioma.
    LaunchedEffect(elegido, origen) {
        val de = origen ?: return@LaunchedEffect
        val a = elegido ?: return@LaunchedEffect
        traduciendo = true
        traduccion = null
        problema = null
        runCatching { app.repo.traducirParaEnviar(original, de, a) }
            .onSuccess { traduccion = it }
            .onFailure { problema = it.message ?: "No se pudo traducir." }
        traduciendo = false
    }

    fun salir(version: Version, alCampo: Boolean) {
        val envio = TraducirAntesDeEnviar.queSeEnvia(original, traduccion, version, elegido) ?: return
        envio.recordar?.let { idioma -> app.ambito.launch { app.repo.recordarIdiomaAlEnviar(conversacionId, idioma) } }
        if (alCampo) onAlCampo(envio.texto) else onEnviar(envio.texto)
    }

    ModalBottomSheet(onDismissRequest = onCerrar, containerColor = BgSurface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Translate, null, tint = Cian, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Traducir antes de enviar",
                    color = TextoPrimario,
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp,
                )
            }
            Text(
                "Se traduce en este teléfono. Tu mensaje no pasa por ningún traductor en internet.",
                color = TextoTerciario,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            // Lo escrito, para comparar sin tener que cerrar la hoja.
            Text(
                "Lo que escribiste" + (origen?.let { " · " + TraducirAntesDeEnviar.nombreIdioma(it) } ?: ""),
                color = TextoSecundario,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
            )
            Text(
                original,
                color = TextoPrimario,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            if (!cargado) {
                LinearProgressIndicator(
                    color = Cian,
                    trackColor = BgElev,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }

            if (destinos.isNotEmpty()) {
                Text(
                    "Traducir al",
                    color = TextoSecundario,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(destinos, key = { it.tag }) { d ->
                        val esEste = elegido != null && d.tag.equals(elegido, ignoreCase = true)
                        FilterChip(
                            selected = esEste,
                            onClick = {
                                if (!esEste) {
                                    elegido = d.tag
                                    motivo = Motivo.NINGUNO
                                }
                            },
                            label = { Text(TraducirAntesDeEnviar.nombreIdioma(d.tag)) },
                            // La flecha dice "habria que bajarlo": tocarlo explica
                            // donde, igual que al traducir lo recibido.
                            trailingIcon = if (d.listo) null else ({
                                Icon(Icons.Filled.Download, "Falta descargarlo", modifier = Modifier.size(16.dp))
                            }),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = BgElev,
                                labelColor = TextoSecundario,
                                iconColor = TextoTerciario,
                                selectedContainerColor = Cian,
                                selectedLabelColor = TextoSobreAcento,
                                selectedTrailingIconColor = TextoSobreAcento,
                            ),
                        )
                    }
                }
            }

            // Por que se propone este idioma: decirlo evita que parezca magia,
            // y deja ver si la sugerencia esta equivocada.
            val nombreElegido = elegido?.let { TraducirAntesDeEnviar.nombreIdioma(it) }
            val porQue = when (motivo) {
                Motivo.RECORDADO -> "En este chat traduces al $nombreElegido."
                Motivo.SUGERIDO -> "Sugerido: esta persona te escribe en $nombreElegido."
                Motivo.YA_ESTA -> "Ya está escrito en el idioma de este chat. Elige otro si quieres traducirlo."
                Motivo.NINGUNO -> null
            }
            porQue?.let {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(it, color = TextoTerciario, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (motivo == Motivo.RECORDADO || motivo == Motivo.YA_ESTA) {
                        TextButton(onClick = {
                            motivo = Motivo.NINGUNO
                            app.ambito.launch { app.repo.recordarIdiomaAlEnviar(conversacionId, "") }
                        }) { Text("Olvidar", color = Cian, fontSize = 12.sp) }
                    }
                }
            }

            if (traduciendo) {
                LinearProgressIndicator(
                    color = Cian,
                    trackColor = BgElev,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }

            problema?.let {
                Text(
                    it,
                    color = EstadoPendiente,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }

            traduccion?.let { t ->
                OutlinedTextField(
                    value = t,
                    onValueChange = { traduccion = it },
                    label = { Text("Traducción · puedes corregirla") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    maxLines = 8,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Cian,
                        unfocusedBorderColor = Slate,
                        focusedContainerColor = BgElev,
                        unfocusedContainerColor = BgElev,
                        focusedLabelColor = Cian,
                        unfocusedLabelColor = TextoTerciario,
                    ),
                )
                if (TraducirAntesDeEnviar.formatoCambio(original, t)) {
                    Text(
                        "El formato (negrita, cursiva…) cambió al traducir. Revísalo antes de enviar.",
                        color = EstadoPendiente,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }

            val hayTraduccion = !traduciendo && !traduccion.isNullOrBlank() && elegido != null
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { salir(Version.ORIGINAL, alCampo = false) }) {
                    Text("Enviar original", color = TextoSecundario)
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    enabled = hayTraduccion,
                    onClick = { salir(Version.TRADUCCION, alCampo = true) },
                ) { Text("Al campo", color = if (hayTraduccion) Cian else TextoTerciario) }
                Button(
                    enabled = hayTraduccion,
                    onClick = { salir(Version.TRADUCCION, alCampo = false) },
                    colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
                ) { Text("Enviar traducción") }
            }
        }
    }
}
