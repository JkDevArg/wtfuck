package com.wtfuck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.datos.ContextoDesconocido
import com.wtfuck.app.datos.TarjetaContexto
import com.wtfuck.app.ui.theme.*

/**
 * La tarjeta de contexto, arriba de todo en un chat con un desconocido. Ver
 * `TarjetaContexto` para cuando sale y de donde salen los datos.
 *
 * Va como primer elemento de la conversacion y no fija sobre ella: se lee al
 * entrar, y al bajar a los mensajes se va con el scroll. Una franja fija
 * ocuparia pantalla en cada mensaje de un chat que quiza es legitimo.
 *
 * "Responder" no es un boton: es escribir. Las tres acciones que hay son las
 * que alguien busca cuando la tarjeta le hizo dudar.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TarjetaContextoUi(
    c: ContextoDesconocido,
    onAgregar: () -> Unit,
    onBloquear: () -> Unit,
    onDenunciar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val forma = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .clip(forma)
            .background(BgElev)
            .border(1.dp, Slate.copy(alpha = 0.35f), forma)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Shield, null, tint = Cian, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "@${c.username} no está en tus contactos",
                color = TextoPrimario, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }

        Linea(Icons.Filled.Groups, TextoSecundario, textoGrupos(c.gruposEnComun))

        TarjetaContexto.textoOrigen(c.origen)?.let { Linea(Icons.Filled.Link, TextoSecundario, it) }

        TarjetaContexto.textoAntiguedad(c.antiguedad)?.let { (texto, nivel) ->
            Linea(
                Icons.Filled.Schedule,
                when (nivel) {
                    TarjetaContexto.Nivel.ALERTA -> Coral
                    TarjetaContexto.Nivel.CUIDADO -> Ambar
                    TarjetaContexto.Nivel.NORMAL -> TextoSecundario
                },
                texto,
            )
        }

        c.pareceA?.let { p ->
            val quien = if (p.alias.isNotBlank()) "\"${p.alias}\" (@${p.username})" else "@${p.username}"
            Linea(
                Icons.Filled.Warning, Coral,
                "Su nombre se parece al de tu contacto $quien, pero es otra cuenta. " +
                    "Si dice ser esa persona, compruébalo por otro medio antes de contestar.",
            )
        }

        Text(
            "Desconfía si te pide códigos, dinero, datos del banco o que instales algo.",
            color = TextoTerciario, fontSize = 12.sp,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Accion("Agregar a contactos", Icons.Filled.PersonAdd, Cian, onAgregar)
            Accion("Bloquear", Icons.Filled.Block, Coral, onBloquear)
            Accion("Denunciar", Icons.Filled.Flag, Coral, onDenunciar)
        }
    }
}

/** "No tienen grupos en comun" / "En comun: A, B y 3 mas". */
internal fun textoGrupos(grupos: List<String>): String = when {
    grupos.isEmpty() -> "No tienen grupos en común."
    grupos.size == 1 -> "Grupo en común: ${grupos[0]}."
    grupos.size <= 3 -> "Grupos en común: ${grupos.dropLast(1).joinToString(", ")} y ${grupos.last()}."
    else -> "Grupos en común: ${grupos.take(3).joinToString(", ")} y ${grupos.size - 3} más."
}

@Composable
private fun Linea(icono: ImageVector, color: Color, texto: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icono, null, tint = color, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Spacer(Modifier.width(8.dp))
        // El icono gris lleva texto gris; con color, el texto va del mismo color.
        Text(texto, color = color, fontSize = 13.sp)
    }
}

@Composable
private fun Accion(texto: String, icono: ImageVector, color: Color, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.5f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(icono, null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(texto, fontSize = 13.sp)
    }
}

/**
 * La franja de alerta de un chat con señales de estafa. Ver `AlertaEstafa`.
 *
 * Dice POR QUE, con palabras: "te pide un codigo" ayuda a reconocer la
 * proxima vez; un "mensaje sospechoso" a secas solo asusta. "Es de confianza"
 * la quita para siempre en este chat: el falso positivo se paga una vez.
 */
@Composable
fun AvisoEstafa(
    motivos: List<com.wtfuck.app.datos.AlertaEstafa.Motivo>,
    onBloquear: () -> Unit,
    onDenunciar: () -> Unit,
    onDeConfianza: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Coral.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = Coral, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "Cuidado: puede ser una estafa",
                color = Coral, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        motivos.forEach { m ->
            Text("• ${m.texto}", color = TextoPrimario, fontSize = 13.sp)
        }
        Row {
            androidx.compose.material3.TextButton(onClick = onBloquear) {
                Text("Bloquear", color = Coral, fontSize = 13.sp)
            }
            androidx.compose.material3.TextButton(onClick = onDenunciar) {
                Text("Denunciar", color = Coral, fontSize = 13.sp)
            }
            androidx.compose.material3.TextButton(onClick = onDeConfianza) {
                Text("Es de confianza", color = TextoSecundario, fontSize = 13.sp)
            }
        }
    }
}
