package com.wtfuck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.datos.Media
import com.wtfuck.app.datos.MensajeEnt
import com.wtfuck.app.datos.MomentoProgramado
import com.wtfuck.app.ui.theme.*

/**
 * "3 respuestas", debajo de un mensaje que tiene hilo. Ver `Hilos`.
 *
 * Va del lado de quien escribio el mensaje, pegado a su burbuja: es de ese
 * mensaje, y en medio de la pantalla no se sabria de cual.
 */
@Composable
fun ContadorHilo(cuantas: Int, esMio: Boolean, onAbrir: () -> Unit) {
    val texto = if (cuantas == 1) "1 respuesta" else "$cuantas respuestas"
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
        horizontalArrangement = if (esMio) Arrangement.End else Arrangement.Start,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Ver el hilo", onClick = onAbrir)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Forum, null, tint = Cian, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(texto, color = Cian, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * El hilo: el mensaje y todo lo que le respondieron, en orden.
 *
 * Es una hoja y no una pantalla aparte a proposito: se mira y se vuelve al
 * chat, que es donde se sigue hablando. Tocar una respuesta lleva a ella en el
 * chat, con su contexto alrededor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaHilo(
    raiz: MensajeEnt,
    respuestas: List<MensajeEnt>,
    nombreDe: (String) -> String,
    onIr: (MensajeEnt) -> Unit,
    onResponder: () -> Unit,
    onCerrar: () -> Unit,
) {
    val ahora = MomentoProgramado.ahora()
    fun quien(m: MensajeEnt) = if (m.esMio) "Tú" else nombreDe(m.autor)
    fun resumen(m: MensajeEnt) = when {
        m.retirado -> "Mensaje eliminado"
        m.adjuntoClase.isNotBlank() -> Media.resumen(m.adjuntoClase, m.texto, m.adjuntoNombre)
        else -> m.texto
    }

    ModalBottomSheet(onDismissRequest = onCerrar, containerColor = BgSurface) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Forum, null, tint = Cian, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Hilo", color = TextoPrimario, fontWeight = FontWeight.Medium, fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (respuestas.size == 1) "1 respuesta" else "${respuestas.size} respuestas",
                    color = TextoTerciario, fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                // En la cabecera y no al pie: la hoja abre a media altura y un
                // boton al final de la lista quedaba fuera de la pantalla.
                if (!raiz.retirado) {
                    TextButton(onClick = onResponder) {
                        Icon(Icons.AutoMirrored.Filled.Reply, null, tint = Cian, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Responder", color = Cian)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            val porId = remember(raiz, respuestas) { (respuestas + raiz).associateBy { it.id } }
            /** A quien contesta `m`, dicho como en el resto del hilo ("ti" si es mio). */
            fun aQuien(m: MensajeEnt): String? {
                val padre = porId[m.respondeA]
                return when {
                    padre?.esMio == true -> "ti"
                    padre != null -> nombreDe(padre.autor)
                    !m.respondeAutor.isNullOrBlank() -> nombreDe(m.respondeAutor!!)
                    else -> null
                }
            }

            LazyColumn(Modifier.weight(1f)) {
                item(key = "raiz") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgElev)
                            .clickable { onIr(raiz) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        FilaCabeza(quien(raiz), MomentoProgramado.etiqueta(raiz.creadoEn, ahora))
                        Text(resumen(raiz), color = TextoPrimario, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                items(respuestas, key = { it.id }) { m ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onIr(m) }
                            .padding(start = 32.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                    ) {
                        FilaCabeza(quien(m), MomentoProgramado.etiqueta(m.creadoEn, ahora))
                        // Una respuesta a otra respuesta dice a quien: si no, en
                        // un hilo ramificado no se entiende que contesta que.
                        val destino = if (m.respondeA != raiz.id) aQuien(m) else null
                        if (destino != null) {
                            Text("respondiendo a $destino", color = TextoTerciario, fontSize = 12.sp)
                        }
                        Text(resumen(m), color = TextoPrimario, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider(Modifier.padding(start = 32.dp), color = Slate.copy(alpha = 0.3f))
                }
            }
        }
    }
}

@Composable
private fun FilaCabeza(quien: String, cuando: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            quien, color = Cian, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(cuando, color = TextoTerciario, fontSize = 12.sp)
    }
}
