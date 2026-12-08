package com.wtfuck.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.EnEstados
import com.wtfuck.app.ui.theme.*

/**
 * A quién mencionar en un estado.
 *
 * Solo se ofrece a quien lo va a recibir (la audiencia la resuelve el
 * servidor con mis ajustes de privacidad): mencionar a alguien que no lo ve
 * no le avisa nada. Lo que se dice en ámbar: los que vean el estado ven a
 * quién mencionaste.
 */
@Composable
fun DialogoMencionarEnEstado(
    elegidos: List<String>,
    onListo: (List<String>) -> Unit,
    onCerrar: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as WtfuckApp
    var gente by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var marcados by remember { mutableStateOf(elegidos.toSet()) }
    var filtro by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        app.repo.audienciaDeHistoria()
            .onSuccess { gente = it }
            .onFailure { error = it.message ?: "No se pudo cargar quién lo vería." }
    }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        title = { Text("Mencionar", color = TextoPrimario) },
        text = {
            Column {
                Text(
                    "Les llega un aviso. Quienes vean el estado ven a quién mencionaste.",
                    color = Ambar,
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = filtro,
                    onValueChange = { filtro = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("Buscar", color = TextoTerciario) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                val lista = gente
                when {
                    error != null -> Text(error!!, color = Coral, fontSize = 13.sp)
                    lista == null -> Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                        CircularProgressIndicator(color = Cian)
                    }
                    lista.isEmpty() -> Text(
                        "Nadie recibiría tu estado ahora: revisa a quién se lo muestras en Privacidad.",
                        color = TextoSecundario, fontSize = 13.sp,
                    )
                    else -> Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                        val f = filtro.trim().removePrefix("@").lowercase()
                        lista.filter { (u, n) -> f.isEmpty() || f in u.lowercase() || f in n.lowercase() }
                            .forEach { (u, nombre) ->
                                val marcado = u in marcados
                                val lleno = !marcado && marcados.size >= EnEstados.MAX_MENCIONES
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !lleno, role = Role.Checkbox) {
                                            marcados = if (marcado) marcados - u else marcados + u
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = marcado, onCheckedChange = null, enabled = !lleno)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(nombre, color = TextoPrimario, fontSize = 14.sp)
                                        if (nombre != u) Text("@$u", color = TextoTerciario, fontSize = 12.sp)
                                    }
                                }
                            }
                    }
                }
                if (marcados.size >= EnEstados.MAX_MENCIONES) {
                    Text(
                        "Hasta ${EnEstados.MAX_MENCIONES} personas por estado.",
                        color = TextoTerciario, fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onListo(marcados.toList().sorted()) }) { Text("Listo", color = Cian) }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) }
        },
    )
}
