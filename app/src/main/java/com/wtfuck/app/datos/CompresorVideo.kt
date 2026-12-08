package com.wtfuck.app.datos

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Recomprime un video con Media3 Transformer, segun un [PlanVideo.Plan.Comprimir].
 *
 * Usa los codificadores del propio aparato (H.264 + AAC, que reproduce
 * cualquiera): no trae codecs ni habla con la red. Transformer exige un hilo
 * con Looper, por eso todo lo suyo corre en el principal; el trabajo pesado lo
 * hace el codificador por hardware, no ese hilo.
 */
@OptIn(UnstableApi::class)
object CompresorVideo {

    /** Lo que hace falta de un video para decidir. Ver [PlanVideo.decidir]. */
    data class Medidas(val ancho: Int, val alto: Int, val bitrateBps: Long?, val duracionMs: Long)

    fun medir(ctx: Context, uri: Uri): Medidas? {
        // release() a mano: el retriever es AutoCloseable recien desde la API 29.
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            fun n(k: Int) = r.extractMetadata(k)?.toLongOrNull()
            Medidas(
                ancho = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: 0,
                alto = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: 0,
                bitrateBps = n(MediaMetadataRetriever.METADATA_KEY_BITRATE),
                duracionMs = n(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: 0,
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    /**
     * Comprime [origen] en [destino]. Devuelve true si termino bien.
     *
     * [avance] recibe de 0 a 100. Cancelar la corrutina cancela la exportacion
     * y borra lo que hubiera escrito.
     */
    suspend fun comprimir(
        ctx: Context,
        origen: Uri,
        destino: File,
        plan: PlanVideo.Plan.Comprimir,
        avance: (Int) -> Unit = {},
    ): Boolean = withContext(Dispatchers.Main) {
        destino.delete()
        suspendCancellableCoroutine { cont ->
            val principal = Handler(Looper.getMainLooper())
            var transformer: Transformer? = null
            val sondeo = object : Runnable {
                val holder = ProgressHolder()
                override fun run() {
                    val t = transformer ?: return
                    if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) avance(holder.progress)
                    principal.postDelayed(this, 300)
                }
            }
            fun terminar(ok: Boolean) {
                principal.removeCallbacks(sondeo)
                if (!ok) destino.delete()
                if (cont.isActive) cont.resume(ok)
            }

            val codificador = DefaultEncoderFactory.Builder(ctx)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(plan.videoBps).build(),
                )
                .build()
            transformer = Transformer.Builder(ctx)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(codificador)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = terminar(true)
                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) = terminar(false)
                })
                .build()

            val item = EditedMediaItem.Builder(MediaItem.fromUri(origen))
                .setEffects(Effects(emptyList(), listOf(Presentation.createForShortSide(plan.ladoCorto))))
                .build()
            runCatching { transformer!!.start(item, destino.absolutePath) }
                .onFailure { terminar(false); return@suspendCancellableCoroutine }
            principal.post(sondeo)

            cont.invokeOnCancellation {
                principal.post {
                    principal.removeCallbacks(sondeo)
                    transformer?.cancel()
                    destino.delete()
                }
            }
        }
    }
}
