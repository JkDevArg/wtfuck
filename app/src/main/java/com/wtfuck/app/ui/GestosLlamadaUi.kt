package com.wtfuck.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.datos.GestosLlamada
import com.wtfuck.app.datos.ReaccionEnLlamada
import com.wtfuck.app.ui.theme.*
import kotlinx.coroutines.flow.SharedFlow

/** Cuanto tarda una reaccion en subir y desaparecer. */
private const val DURACION_REACCION_MS = 2800

/** Mas de esto a la vez y la pantalla deja de ser una llamada. */
private const val MAX_EN_PANTALLA = 12

/**
 * Las reacciones que suben desde abajo, como burbujas, y se van. No toman
 * toques: van por encima del video sin estorbar los controles.
 */
@Composable
fun ReaccionesFlotantes(flujo: SharedFlow<ReaccionEnLlamada>, modifier: Modifier = Modifier) {
    val activas = remember { mutableStateListOf<ReaccionEnLlamada>() }
    LaunchedEffect(flujo) {
        flujo.collect { r ->
            if (activas.size >= MAX_EN_PANTALLA) activas.removeAt(0)
            activas += r
        }
    }
    Box(modifier.fillMaxSize()) {
        activas.forEach { r ->
            key(r) {
                ReaccionQueSube(r, onFin = { activas.remove(r) })
            }
        }
    }
}

@Composable
private fun BoxScope.ReaccionQueSube(r: ReaccionEnLlamada, onFin: () -> Unit) {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        avance.animateTo(1f, tween(DURACION_REACCION_MS, easing = LinearEasing))
        onFin()
    }
    val alto = LocalConfiguration.current.screenHeightDp
    val ancho = LocalConfiguration.current.screenWidthDp
    // Una columna fija por reaccion, sacada de su hora: varias a la vez no se
    // apilan en el mismo sitio, y la misma no salta de lado al recomponer.
    val columna = remember(r) { ((r.en / 7 + r.quien.hashCode()) % 5 + 5) % 5 }
    val x = (ancho * (0.12f + columna * 0.17f)).dp
    val subida = (alto * 0.55f * avance.value).dp
    val opacidad = if (avance.value < 0.7f) 1f else (1f - avance.value) / 0.3f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(bottom = 200.dp)
            .offset(x = x, y = -subida)
            .alpha(opacidad),
    ) {
        Text(r.emoji, fontSize = 36.sp)
        Text(
            if (r.quien.isBlank()) "tú" else "@${r.quien}",
            fontSize = 11.sp,
            color = TextoPrimario,
            modifier = Modifier
                .background(BgBase.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

/** La fila de emojis para elegir. Una por toque; la fila se queda abierta. */
@Composable
fun SelectorReaccion(onElegir: (String) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(28.dp))
            .background(BgElev)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GestosLlamada.REACCIONES.forEach { emoji ->
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .clickable { onElegir(emoji) }
                    .semantics { contentDescription = "Reaccionar con $emoji" },
                contentAlignment = Alignment.Center,
            ) { Text(emoji, fontSize = 26.sp) }
        }
    }
}

/** "✋ @ana levantó la mano", o nada. */
@Composable
fun LineaManos(manos: Map<String, Long>, miMano: Boolean) {
    val linea = GestosLlamada.linea(manos, miMano)
    if (linea.isBlank()) return
    Spacer(Modifier.height(8.dp))
    Text(
        "✋ $linea",
        color = TextoPrimario,
        fontSize = 12.sp,
        maxLines = 2,
        modifier = Modifier
            .background(Ambar.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
