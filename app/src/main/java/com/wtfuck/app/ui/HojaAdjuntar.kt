package com.wtfuck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wtfuck.app.ui.theme.*

/** Una opcion de la hoja de adjuntar. */
private data class OpcionAdjunto(
    val etiqueta: String,
    val icono: ImageVector,
    val color: Color,
    val accion: () -> Unit,
)

/**
 * Hoja de adjuntar, al estilo de WhatsApp.
 *
 * Cada clase de archivo tiene su color y su icono porque la persona apunta por
 * forma y no por texto: despues de dos usos ya toca "el circulo cian de la
 * izquierda" sin leer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaAdjuntar(
    /** Sacar una foto con la camara y adjuntarla (pasa por el editor). */
    onCamara: () -> Unit,
    onGaleria: () -> Unit,
    /** Foto o video para ver una vez. Ver `CargaAdjunto.unaVez`. */
    onUnaVez: () -> Unit,
    /** Grabar una videonota, en circulo. */
    onVideonota: () -> Unit,
    onDocumento: () -> Unit,
    onNotaVoz: () -> Unit,
    /** Escanear un papel con la camara y mandarlo como PDF. Ver `EscanerDocumentos`. */
    onEscanear: () -> Unit = {},
    onSticker: () -> Unit,
    onUbicacion: () -> Unit,
    onContacto: () -> Unit,
    onEncuesta: () -> Unit,
    onEvento: () -> Unit,
    /** Programar una llamada. Ver `LlamadasProgramadas`. */
    onLlamadaProgramada: () -> Unit = {},
    /** Si se ofrece: cualquiera que pueda escribir, menos en canales y notas. */
    puedeLlamada: Boolean = false,
    /**
     * Las encuestas y los eventos piden permiso propio, y NO el mismo: el rol
     * `miembro` trae `encuesta.crear` pero no `evento.crear`, porque un evento
     * le pide asistencia a todo el grupo. Por eso son dos banderas y no una.
     */
    puedeEncuesta: Boolean,
    puedeEvento: Boolean,
    onCerrar: () -> Unit,
) {
    val opciones = listOfNotNull(
        OpcionAdjunto("Camara", Icons.Filled.PhotoCamera, Cian, onCamara),
        OpcionAdjunto("Galeria", Icons.Filled.Image, Cian, onGaleria),
        OpcionAdjunto("Ver una vez", Icons.Filled.LooksOne, Coral, onUnaVez),
        OpcionAdjunto("Videonota", Icons.Filled.RadioButtonChecked, Ambar, onVideonota),
        OpcionAdjunto("Documento", Icons.AutoMirrored.Filled.InsertDriveFile, Ambar, onDocumento),
        OpcionAdjunto("Escanear", Icons.Filled.DocumentScanner, Ambar, onEscanear),
        OpcionAdjunto("Nota de voz", Icons.Filled.Mic, Coral, onNotaVoz),
        // Ya no dice "Sticker o GIF": son dos cosas separadas y este boton
        // abre el panel por la pestaña de stickers. Los GIFs tienen la suya.
        OpcionAdjunto("Stickers", Icons.Filled.EmojiEmotions, Cian, onSticker),
        OpcionAdjunto("Ubicacion", Icons.Filled.Place, Cian, onUbicacion),
        OpcionAdjunto("Contacto", Icons.Filled.Person, Ambar, onContacto),
        // Se esconden si no tengo el permiso, pero eso es solo cortesia: quien
        // fuerce la peticion recibe un 403 del servidor igual. Ver
        // `Mensajes.registrar`.
        OpcionAdjunto("Encuesta", Icons.Filled.Poll, Coral, onEncuesta)
            .takeIf { puedeEncuesta },
        OpcionAdjunto("Evento", Icons.Filled.Event, Cian, onEvento)
            .takeIf { puedeEvento },
        OpcionAdjunto("Llamada", Icons.Filled.EventAvailable, Coral, onLlamadaProgramada)
            .takeIf { puedeLlamada },
    )

    ModalBottomSheet(
        onDismissRequest = onCerrar,
        containerColor = BgElev,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Slate) },
    ) {
        Text(
            "Adjuntar",
            style = MaterialTheme.typography.titleMedium,
            color = TextoPrimario,
            modifier = Modifier.padding(start = 22.dp, bottom = 6.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            items(opciones) { o ->
                Column(
                    Modifier
                        .clickable { onCerrar(); o.accion() }
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(o.color.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(o.icono, null, tint = o.color, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(o.etiqueta, fontSize = 11.sp, color = TextoSecundario)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

// ------------------------------------------------------------------
//  Emojis
// ------------------------------------------------------------------

