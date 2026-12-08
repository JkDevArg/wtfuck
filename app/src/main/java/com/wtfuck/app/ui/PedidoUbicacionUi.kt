package com.wtfuck.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.WhereToVote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.ui.theme.*
import com.wtfuck.protocol.PedidoUbicacion

/**
 * La tarjeta de un pedido de ubicacion, dentro de su burbuja. Ver
 * `datos.PedidosUbicacion`.
 *
 * Quien lo recibe ve "Compartir mi ubicación", que abre la hoja de siempre:
 * una vez o en vivo, con o sin mapa. Quien lo hizo ve solo que lo pidio — no
 * hay "visto" ni "rechazado": no contestar tambien es una respuesta, y no se
 * le avisa a nadie.
 */
@Composable
fun TarjetaPedidoUbicacion(
    esMio: Boolean,
    pedido: PedidoUbicacion,
    /** Como llamo yo a quien lo pidio. */
    nombre: String,
    onContestar: () -> Unit,
) {
    val contestado = pedido.contestadoEn > 0L
    Column(Modifier.widthIn(min = 220.dp, max = 290.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WhereToVote, null, tint = Cian, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Pedido de ubicación", color = TextoTerciario, fontSize = 11.sp)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            if (esMio) "Le pediste su ubicación" else "$nombre te pidió tu ubicación",
            color = TextoPrimario,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        if (esMio) return@Column

        Spacer(Modifier.height(10.dp))
        if (contestado) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, null, tint = TextoTerciario, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ya la compartiste", color = TextoTerciario, fontSize = 13.sp)
            }
            // Se puede volver a mandar: quien pidio quizas necesita la de
            // ahora y no la de hace una hora.
            TextButton(onClick = onContestar, contentPadding = PaddingValues(0.dp)) {
                Text("Compartir otra vez", color = Cian, fontSize = 13.sp)
            }
        } else {
            Button(
                onClick = onContestar,
                colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Place, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compartir mi ubicación")
            }
        }
    }
}
