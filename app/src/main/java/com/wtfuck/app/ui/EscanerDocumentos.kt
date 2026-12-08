package com.wtfuck.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wtfuck.app.WtfuckApp
import com.wtfuck.app.datos.Escaneo
import com.wtfuck.app.datos.ProcesadorEscaneo
import com.wtfuck.app.datos.ProcesadorEscaneo.Filtro
import com.wtfuck.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

/** Una pagina: la foto como salio de la camara y donde esta la hoja en ella. */
private data class PaginaEscaneo(val foto: File, val esquinas: List<Escaneo.P>)

/**
 * Escanear un papel y mandarlo como PDF, como el escaner de WhatsApp.
 *
 * Cada pagina es una foto de la camara del sistema -la misma que "Camara"-,
 * con cuatro esquinas que la persona ajusta sobre la hoja. Al enviar, cada
 * hoja se endereza y se filtra y todas van a un PDF A4. Las fotos son
 * temporales: se borran al cerrar o al enviar. Ver `ProcesadorEscaneo`.
 */
@Composable
fun EscanerDocumentos(onEnviar: (File) -> Unit, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as WtfuckApp
    val ambito = rememberCoroutineScope()

    val paginas = remember { mutableStateListOf<PaginaEscaneo>() }
    /** La foto cuyas esquinas se estan ajustando, y que pagina reemplaza (null = una nueva). */
    var ajustando by remember { mutableStateOf<Pair<Int?, PaginaEscaneo>?>(null) }
    var filtro by remember { mutableStateOf(Filtro.COLOR) }
    var generando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var fotoPendiente by remember { mutableStateOf<File?>(null) }
    /** Que pagina reemplaza la proxima foto ("Repetir"); null = una nueva. */
    var reemplaza by remember { mutableStateOf<Int?>(null) }

    fun cerrar() {
        paginas.forEach { it.foto.delete() }
        ajustando?.second?.foto?.delete()
        onCerrar()
    }

    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = fotoPendiente
        fotoPendiente = null
        when {
            ok && f != null && f.length() > 0 -> {
                val previas = reemplaza?.let { paginas.getOrNull(it)?.esquinas } ?: Escaneo.inicial()
                ajustando = reemplaza to PaginaEscaneo(f, previas)
            }
            // Cancelar la primera foto es cancelar el escaneo.
            paginas.isEmpty() && ajustando == null -> { f?.delete(); onCerrar() }
            else -> f?.delete()
        }
    }

    fun sacarFoto(reemplazando: Int?) {
        runCatching {
            val f = app.archivos.temporalNombrado("escaneo-${UUID.randomUUID()}.jpg")
            fotoPendiente = f
            reemplaza = reemplazando
            camara.launch(app.archivos.uriCompartible(f))
        }.onFailure { aviso = "No se pudo abrir la cámara." }
    }

    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si ->
        if (si) sacarFoto(null) else { aviso = "Sin permiso de cámara no se puede escanear."; if (paginas.isEmpty()) onCerrar() }
    }

    fun pedirFoto(reemplazando: Int?) {
        val ya = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.CAMERA) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (ya) sacarFoto(reemplazando) else permiso.launch(android.Manifest.permission.CAMERA)
    }

    LaunchedEffect(Unit) { pedirFoto(null) }

    fun enviar() {
        if (paginas.isEmpty() || generando) return
        generando = true
        ambito.launch {
            val destino = app.archivos.temporalNombrado(Escaneo.nombrePdf(LocalDateTime.now()))
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ProcesadorEscaneo.pdf(paginas.size, destino) { i ->
                        val p = paginas[i]
                        val foto = ProcesadorEscaneo.cargar(ctx, p.foto, ProcesadorEscaneo.LADO_FUENTE)
                            ?: error("No se pudo leer la página ${i + 1}.")
                        ProcesadorEscaneo.enderezar(foto, p.esquinas, filtro, ProcesadorEscaneo.LADO_PAGINA)
                            .also { foto.recycle() }
                    }
                    true
                }.getOrElse { destino.delete(); false }
            }
            generando = false
            if (ok) {
                paginas.forEach { it.foto.delete() }
                onEnviar(destino)
            } else aviso = "No se pudo armar el PDF."
        }
    }

    Dialog(
        onDismissRequest = ::cerrar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(color = Color.Black, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                val enAjuste = ajustando
                if (enAjuste != null) {
                    AjustarEsquinas(
                        pagina = enAjuste.second,
                        onListo = { q ->
                            val nueva = enAjuste.second.copy(esquinas = q)
                            val i = enAjuste.first
                            if (i != null && i in paginas.indices) {
                                if (paginas[i].foto != nueva.foto) paginas[i].foto.delete()
                                paginas[i] = nueva
                            } else paginas.add(nueva)
                            ajustando = null
                        },
                        onRepetir = {
                            val i = enAjuste.first
                            if (i == null || paginas.getOrNull(i)?.foto != enAjuste.second.foto) enAjuste.second.foto.delete()
                            ajustando = null
                            pedirFoto(i)
                        },
                        onCancelar = {
                            val i = enAjuste.first
                            if (i == null || paginas.getOrNull(i)?.foto != enAjuste.second.foto) enAjuste.second.foto.delete()
                            ajustando = null
                            if (paginas.isEmpty()) cerrar()
                        },
                    )
                } else if (paginas.isNotEmpty()) {
                    ListaPaginas(
                        paginas = paginas,
                        filtro = filtro,
                        generando = generando,
                        onFiltro = { filtro = it },
                        onTocar = { i -> ajustando = i to paginas[i] },
                        onQuitar = { i -> paginas.removeAt(i).foto.delete() },
                        onAgregar = { pedirFoto(null) },
                        onEnviar = ::enviar,
                        onCerrar = ::cerrar,
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Cian)
                    }
                }
            }
            aviso?.let { a ->
                AlertDialog(
                    onDismissRequest = { aviso = null },
                    confirmButton = { TextButton(onClick = { aviso = null }) { Text("Entendido") } },
                    text = { Text(a) },
                )
            }
        }
    }
}

/** La foto con el contorno de la hoja, que se ajusta arrastrando las esquinas. */
@Composable
private fun ColumnScope.AjustarEsquinas(
    pagina: PaginaEscaneo,
    onListo: (List<Escaneo.P>) -> Unit,
    onRepetir: () -> Unit,
    onCancelar: () -> Unit,
) {
    val ctx = LocalContext.current
    val foto by produceState<Bitmap?>(null, pagina.foto) {
        value = withContext(Dispatchers.IO) { ProcesadorEscaneo.cargar(ctx, pagina.foto, ProcesadorEscaneo.LADO_PANTALLA) }
    }
    var q by remember(pagina) { mutableStateOf(pagina.esquinas) }
    var caja by remember { mutableStateOf(IntSize.Zero) }
    val radio = with(LocalDensity.current) { 36.dp.toPx() }

    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancelar) { Icon(Icons.Filled.Close, "Cancelar", tint = Color.White) }
        Text("Ajusta las esquinas a la hoja", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }

    Box(
        Modifier.fillMaxWidth().weight(1f).padding(16.dp).onSizeChanged { caja = it },
        contentAlignment = Alignment.Center,
    ) {
        val b = foto
        if (b == null) {
            CircularProgressIndicator(color = Cian)
        } else {
            // Donde cae la foto dentro de la caja (ContentScale.Fit, centrada).
            val f = minOf(caja.width / b.width.toFloat(), caja.height / b.height.toFloat())
            val w = b.width * f
            val h = b.height * f
            val x0 = (caja.width - w) / 2
            val y0 = (caja.height - h) / 2
            fun aPantalla(p: Escaneo.P) = Escaneo.P(x0 + p.x * w, y0 + p.y * h)

            Image(
                b.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            )
            var tocada by remember { mutableIntStateOf(-1) }
            Canvas(
                Modifier.fillMaxSize().pointerInput(b, caja) {
                    detectDragGestures(
                        onDragStart = { o -> tocada = Escaneo.cercana(q.map(::aPantalla), Escaneo.P(o.x, o.y), radio) },
                        onDragEnd = { tocada = -1 },
                        onDragCancel = { tocada = -1 },
                        onDrag = { cambio, d ->
                            val i = tocada
                            if (i >= 0 && w > 0 && h > 0) {
                                cambio.consume()
                                val p = q[i]
                                val nuevo = Escaneo.P(
                                    (p.x + d.x / w).coerceIn(0f, 1f),
                                    (p.y + d.y / h).coerceIn(0f, 1f),
                                )
                                val candidato = q.toMutableList().also { it[i] = nuevo }
                                // Un contorno cruzado no es una hoja: ese
                                // movimiento no se acepta.
                                if (Escaneo.esConvexo(candidato)) q = candidato
                            }
                        },
                    )
                },
            ) {
                val pts = q.map(::aPantalla)
                val camino = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                    close()
                }
                drawPath(camino, Cian.copy(alpha = 0.15f))
                drawPath(camino, Cian, style = Stroke(width = 2.dp.toPx()))
                pts.forEachIndexed { i, p ->
                    drawCircle(if (i == tocada) Cian else Color.White, 12.dp.toPx(), Offset(p.x, p.y))
                    drawCircle(Cian, 12.dp.toPx(), Offset(p.x, p.y), style = Stroke(width = 3.dp.toPx()))
                }
            }
        }
    }

    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(onClick = onRepetir, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Replay, null, tint = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("Repetir", color = Color.White)
        }
        Button(
            onClick = { onListo(q) },
            enabled = foto != null,
            colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
            modifier = Modifier.weight(1f),
        ) { Text("Usar") }
    }
}

/** Las paginas ya ajustadas, el filtro y el envio. */
@Composable
private fun ColumnScope.ListaPaginas(
    paginas: List<PaginaEscaneo>,
    filtro: Filtro,
    generando: Boolean,
    onFiltro: (Filtro) -> Unit,
    onTocar: (Int) -> Unit,
    onQuitar: (Int) -> Unit,
    onAgregar: () -> Unit,
    onEnviar: () -> Unit,
    onCerrar: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCerrar) { Icon(Icons.Filled.Close, "Cerrar", tint = Color.White) }
        Text("Escanear documento", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }

    // La primera pagina, grande, como vista previa del filtro elegido.
    Box(Modifier.fillMaxWidth().weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
        MiniaturaPagina(paginas.first(), filtro, ProcesadorEscaneo.LADO_PANTALLA, Modifier.fillMaxSize())
    }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Filtro.entries.forEach { f ->
            FilterChip(
                selected = f == filtro,
                onClick = { onFiltro(f) },
                label = { Text(f.etiqueta) },
                colors = FilterChipDefaults.filterChipColors(
                    labelColor = Color.White,
                    selectedContainerColor = Cian,
                    selectedLabelColor = TextoSobreAcento,
                ),
            )
        }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(paginas, key = { _, p -> p.foto.name }) { i, p ->
            Box(Modifier.size(72.dp, 96.dp)) {
                MiniaturaPagina(
                    p, filtro, 300,
                    Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .clickable { onTocar(i) },
                )
                Text(
                    "${i + 1}", color = Color.White, fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp),
                )
                Box(
                    Modifier.align(Alignment.TopEnd).padding(2.dp).size(22.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.7f)).clickable { onQuitar(i) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, "Quitar la página ${i + 1}", tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
        }
        item {
            Box(
                Modifier.size(72.dp, 96.dp).clip(RoundedCornerShape(6.dp))
                    .border(1.dp, Cian, RoundedCornerShape(6.dp)).clickable(onClick = onAgregar),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.AddAPhoto, "Agregar página", tint = Cian) }
        }
    }

    Button(
        onClick = onEnviar,
        enabled = !generando,
        colors = ButtonDefaults.buttonColors(containerColor = Cian, contentColor = TextoSobreAcento),
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
        if (generando) {
            CircularProgressIndicator(color = TextoSobreAcento, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Armando el PDF…")
        } else {
            Text(if (paginas.size == 1) "Enviar PDF" else "Enviar PDF · ${paginas.size} páginas")
        }
    }
}

/** Una pagina enderezada y filtrada, calculada aparte del hilo principal. */
@Composable
private fun MiniaturaPagina(p: PaginaEscaneo, filtro: Filtro, lado: Int, modifier: Modifier) {
    val ctx = LocalContext.current
    val img by produceState<Bitmap?>(null, p, filtro, lado) {
        value = withContext(Dispatchers.IO) {
            ProcesadorEscaneo.cargar(ctx, p.foto, lado * 2)?.let { foto ->
                ProcesadorEscaneo.enderezar(foto, p.esquinas, filtro, lado).also { foto.recycle() }
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val b = img
        if (b == null) CircularProgressIndicator(color = Cian, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Image(b.asImageBitmap(), "Página escaneada", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}
