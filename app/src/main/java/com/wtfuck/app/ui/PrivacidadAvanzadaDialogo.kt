package com.wtfuck.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.ui.theme.*

/**
 * Activar o quitar la privacidad avanzada de un chat. Ver
 * `datos.PrivacidadAvanzada`.
 *
 * Dice lo que hace y, en ámbar, lo que NO puede hacer: la web no la respeta,
 * y nada impide una foto a la pantalla con otro teléfono. Prometer más de lo
 * que cumple sería peor que no ofrecerla.
 */
@Composable
fun DialogoPrivacidadAvanzada(
    activa: Boolean,
    esGrupo: Boolean,
    onCambiar: (Boolean) -> Unit,
    onCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        icon = { Icon(Icons.Filled.Shield, null, tint = if (activa) Cian else TextoSecundario) },
        title = { Text("Privacidad avanzada", color = TextoPrimario) },
        text = {
            Column {
                Text(
                    if (activa) "Está activada en este chat. Para todos, en la app:"
                    else "Si la activas, para todos en este chat, en la app:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario,
                )
                Spacer(Modifier.height(8.dp))
                listOf(
                    "• Nadie puede exportar la conversación.",
                    "• No se puede capturar ni grabar la pantalla con el chat abierto.",
                ).forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = TextoPrimario)
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = Ambar.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        listOf(
                            "• La web y las versiones viejas de la app no la respetan: ven un mensaje que lo cuenta.",
                            "• No impide una foto a la pantalla con otro teléfono.",
                            if (esGrupo) "• Cualquiera del grupo puede cambiarla; queda escrito quién."
                            else "• La otra persona también puede cambiarla; queda escrito quién.",
                        ).forEach {
                            Text(
                                it,
                                style = MaterialTheme.typography.labelSmall,
                                color = Ambar,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCambiar(!activa) }) {
                Text(if (activa) "Desactivar" else "Activar", color = if (activa) Coral else Cian)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text("Cancelar", color = TextoSecundario) }
        },
    )
}

/**
 * `FLAG_SECURE` mientras [activa] y la pantalla siga en composición.
 *
 * Al salir no se quita sin más: si la persona tiene puesto el bloqueo de
 * capturas para toda la app (`Ajustes.bloquearCapturas`), la bandera tiene que
 * quedarse. Quitarla aquí desharía ese ajuste hasta la próxima vuelta al
 * primer plano.
 */
@Composable
fun SinCapturasMientras(activa: Boolean) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as WtfuckApp
    DisposableEffect(activa) {
        val ventana = actividadDe(ctx)?.window
        if (activa) ventana?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (activa && !app.ajustes.bloquearCapturas) {
                ventana?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
}

/** La Activity detrás de un contexto de Compose, que puede venir envuelto. */
private fun actividadDe(ctx: Context): Activity? {
    var actual: Context = ctx
    while (actual is ContextWrapper) {
        if (actual is Activity) return actual
        actual = actual.baseContext
    }
    return null
}
