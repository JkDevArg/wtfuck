package com.wtfuck.app.datos

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.wtfuck.protocol.ClaseAdjunto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Un estado a medio hacer, tal como lo entrega y lo recibe el editor.
 *
 * Sin nada de Android a proposito -`medio` es la URI como texto y no un
 * `Uri`- para que las reglas de abajo se puedan probar sin emulador.
 */
data class BorradorEstado(
    val id: String,
    /** El modo del editor: TEXTO, FOTO, VIDEO o AUDIO. */
    val modo: String,
    /** El texto del estado de texto, o el pie de los demas. */
    val texto: String = "",
    val fondo: String = "",
    /** La URI del archivo, lista para el editor. Vacia = sin archivo. */
    val medio: String = "",
    /** La ruta del archivo propio del borrador, si ya se copio. */
    val rutaMedio: String = "",
    /** Como quedo la foto: encuadre, filtro, textos y stickers. */
    val edicion: EdicionFoto? = null,
    val menciones: List<String> = emptyList(),
    val creadoEn: Long = 0,
    val actualizadoEn: Long = 0,
)

/**
 * Borradores de estados: lo que se empezo a crear y no se publico.
 *
 * ## Donde viven, y donde no
 *
 * En la base cifrada de este telefono y en `files/borradores_estado/`, y en
 * ningun otro sitio. Un borrador es justamente lo que la persona todavia no
 * decidio mostrar: no se sube, no entra en la copia de seguridad y se borra al
 * cerrar sesion o cambiar de cuenta, como el historial.
 *
 * El archivo (foto, video o audio) va en claro dentro del almacenamiento
 * privado de la app, igual que el archivo de un estado propio ya publicado
 * (`Repositorio.prepararMedioDeHistoria`): ninguna otra app lo puede leer, y
 * cifrarlo aparte no protegeria de nada que la base no proteja ya.
 *
 * ## Por que un tope y una caducidad
 *
 * Porque un borrador olvidado es basura que ocupa: un video son decenas de
 * megas que nadie ve en ninguna pantalla. **Uno solo** ([TOPE]): el editor
 * pregunta "¿retomarlo o descartarlo?" al abrirse, y con uno esa pregunta se
 * contesta de un toque; con varios haria falta una lista, y una lista de
 * borradores de algo que dura 24 horas es demasiada ceremonia. Y **siete
 * dias** ([VIDA_MS]): suficiente para retomarlo el fin de semana, poco para
 * que se acumule. Lo que pasa de ahi se borra solo, fila y archivo.
 */
object BorradoresEstado {

    /** Cuantos borradores se guardan como mucho. Ver el KDoc del objeto. */
    const val TOPE = 1

    /** Cuanto dura un borrador sin tocar. Ver el KDoc del objeto. */
    const val VIDA_MS = 7L * 24 * 60 * 60 * 1000

    /** La carpeta, dentro de `filesDir`. La sirve el FileProvider (`rutas_archivos.xml`). */
    const val CARPETA = "borradores_estado"

    val MODOS = setOf("TEXTO", "FOTO", "VIDEO", "AUDIO")

    /** Lo maximo de capas que se acepta al leer: el JSON es nuestro, pero la base puede estar rota. */
    private const val MAX_CAPAS = 64

    /**
     * Si un borrador ya caduco.
     *
     * Tambien caduca si dice ser **del futuro** por mas de su vida entera: un
     * reloj que se adelanto al guardarlo y despues volvio a la hora real lo
     * dejaria sin vencer nunca.
     */
    fun vencido(actualizadoEn: Long, ahora: Long): Boolean =
        ahora - actualizadoEn > VIDA_MS || actualizadoEn - ahora > VIDA_MS

    /**
     * Que borradores sobran: los vencidos, los de un modo que esta version no
     * conoce, y los que pasan del [tope] contando desde el mas reciente.
     */
    fun aDescartar(
        lista: List<BorradorEstadoEnt>,
        ahora: Long,
        tope: Int = TOPE,
    ): List<BorradorEstadoEnt> {
        val (malos, vivos) = lista.partition { vencido(it.actualizadoEn, ahora) || it.modo !in MODOS }
        val sobran = vivos.sortedByDescending { it.actualizadoEn }.drop(tope.coerceAtLeast(0))
        return malos + sobran
    }

    /**
     * Los archivos de la carpeta que ningun borrador nombra.
     *
     * Quedan si la app muere entre copiar el archivo y guardar la fila, o si
     * la base se rehizo (ver `ClaveBase`). Sin esto, una carpeta que nadie
     * mira se llenaria de videos huerfanos para siempre.
     */
    fun huerfanos(archivos: List<String>, referenciados: Set<String>): List<String> =
        archivos.filter { it !in referenciados }

    /** Si hay algo que valga la pena guardar. Un editor abierto y vacio no es un borrador. */
    fun valeLaPena(b: BorradorEstado): Boolean =
        b.texto.isNotBlank() || b.medio.isNotBlank() || b.menciones.isNotEmpty() ||
            b.edicion?.capas?.isNotEmpty() == true

    /** Como se le dice al borrador en la pregunta de retomarlo. */
    fun etiqueta(b: BorradorEstado): String {
        val que = when (b.modo) {
            "TEXTO" -> "Estado de texto"
            "FOTO" -> if (b.medio.isBlank()) "Estado con foto (la foto no se guardó)" else "Estado con foto"
            "VIDEO" -> if (b.medio.isBlank()) "Estado con video (el video no se guardó)" else "Estado con video"
            "AUDIO" -> if (b.medio.isBlank()) "Estado de audio (el audio no se guardó)" else "Estado de audio"
            else -> "Estado"
        }
        val con = if (b.menciones.isEmpty()) "" else
            " · con " + b.menciones.take(3).joinToString(", ") { "@$it" } +
                (if (b.menciones.size > 3) " y ${b.menciones.size - 3} más" else "")
        return que + con
    }

    /**
     * "hace 5 min", "hace 3 h", "hace 2 días". `haceCuanto` del chat se queda
     * en horas, y un borrador puede tener una semana: "hace 150 h" no se lee.
     */
    fun antiguedad(ms: Long): String {
        val min = (ms.coerceAtLeast(0) / 60_000).toInt()
        val horas = min / 60
        val dias = horas / 24
        return when {
            min < 1 -> "hace un momento"
            min < 60 -> "hace $min min"
            horas < 24 -> "hace $horas h"
            dias == 1 -> "hace 1 día"
            else -> "hace $dias días"
        }
    }

    /** La extension del archivo copiado, por su tipo. De ella sale el MIME que dara el FileProvider. */
    fun extensionPara(mime: String?, modo: String): String = when (mime?.lowercase()) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/heic", "image/heif" -> "heic"
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "video/3gpp" -> "3gp"
        "video/quicktime" -> "mov"
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
        "audio/mpeg" -> "mp3"
        "audio/ogg" -> "ogg"
        else -> when (modo) {
            "VIDEO" -> "mp4"
            "AUDIO" -> "m4a"
            else -> "jpg"
        }
    }

    /** Lo mas grande que se copia, por modo: lo mismo que se dejaria publicar. */
    fun limiteBytes(modo: String): Long = ClaseAdjunto.limite(
        when (modo) {
            "VIDEO" -> ClaseAdjunto.VIDEO
            "AUDIO" -> ClaseAdjunto.AUDIO
            else -> ClaseAdjunto.IMAGEN
        }
    )

    // ------------------------------------------------------------------
    //  Fila <-> borrador
    // ------------------------------------------------------------------

    fun aEntidad(b: BorradorEstado, rutaMedio: String, creadoEn: Long, ahora: Long): BorradorEstadoEnt =
        BorradorEstadoEnt(
            id = b.id,
            modo = b.modo.takeIf { it in MODOS } ?: "TEXTO",
            texto = b.texto,
            fondo = b.fondo,
            medio = rutaMedio,
            edicion = codificarEdicion(b.edicion),
            menciones = EnEstados.codificar(b.menciones),
            creadoEn = creadoEn,
            actualizadoEn = ahora,
        )

    /** [uriDe] convierte la ruta guardada en la URI que abrira el editor. */
    fun deEntidad(e: BorradorEstadoEnt, existe: (String) -> Boolean, uriDe: (String) -> String): BorradorEstado {
        // Un archivo que ya no esta -alguien vacio el almacenamiento- no tira
        // el borrador entero: queda el texto, el pie y las menciones.
        val ruta = e.medio.takeIf { it.isNotBlank() && existe(it) }.orEmpty()
        return BorradorEstado(
            id = e.id,
            modo = e.modo,
            texto = e.texto,
            fondo = e.fondo,
            medio = if (ruta.isBlank()) "" else uriDe(ruta),
            rutaMedio = ruta,
            edicion = leerEdicion(e.edicion),
            menciones = EnEstados.leer(e.menciones),
            creadoEn = e.creadoEn,
            actualizadoEn = e.actualizadoEn,
        )
    }

    // ------------------------------------------------------------------
    //  La edicion de la foto, en JSON
    // ------------------------------------------------------------------
    //
    // Con clases propias y no anotando `EdicionFoto`: lo que se guarda en la
    // base es un formato, y no deberia cambiar solo porque cambie el modelo
    // del editor.

    @Serializable
    private data class EdicionGuardada(
        val giro: Int = 0,
        val zoom: Float = 1f,
        val desplX: Float = 0f,
        val desplY: Float = 0f,
        val filtro: String = "",
        val capas: List<CapaGuardada> = emptyList(),
    )

    @Serializable
    private data class CapaGuardada(
        val tipo: String,
        val id: Long,
        val x: Float = 0.5f,
        val y: Float = 0.5f,
        val escala: Float = 1f,
        val giro: Float = 0f,
        val texto: String = "",
        val color: Long = 0xFFFFFFFF,
        val conFondo: Boolean = true,
        val emoji: String = "",
        val ruta: String = "",
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun codificarEdicion(e: EdicionFoto?): String {
        if (e == null) return ""
        val g = EdicionGuardada(
            giro = e.giro, zoom = e.zoom, desplX = e.desplX, desplY = e.desplY,
            filtro = e.filtro.name,
            capas = e.capas.map { c ->
                when (c) {
                    is Capa.Texto -> CapaGuardada(
                        tipo = "texto", id = c.id, x = c.x, y = c.y, escala = c.escala, giro = c.giro,
                        texto = c.texto, color = c.color, conFondo = c.conFondo,
                    )
                    is Capa.Sticker -> CapaGuardada(
                        tipo = "sticker", id = c.id, x = c.x, y = c.y, escala = c.escala, giro = c.giro,
                        emoji = c.emoji, ruta = c.ruta,
                    )
                }
            },
        )
        return json.encodeToString(EdicionGuardada.serializer(), g)
    }

    /**
     * La edicion guardada, o null si no hay o no se entiende.
     *
     * Se acota todo al leer, con los mismos limites que el editor: un numero
     * imposible -un `NaN`, un zoom de mil- dejaria la foto fuera del marco sin
     * forma de traerla de vuelta.
     */
    fun leerEdicion(s: String): EdicionFoto? {
        if (s.isBlank()) return null
        val g = runCatching { json.decodeFromString(EdicionGuardada.serializer(), s) }.getOrNull() ?: return null
        fun f(v: Float, def: Float, min: Float, max: Float) = if (v.isFinite()) v.coerceIn(min, max) else def
        return EdicionFoto(
            giro = Encuadre.giroNormal(g.giro),
            zoom = f(g.zoom, 1f, 1f, Lienzo.ZOOM_MAX),
            // El desplazamiento se acota de verdad al abrir la foto
            // (`Encuadre.acotar`), que es quien conoce sus medidas. Aqui solo
            // se para lo absurdo.
            desplX = f(g.desplX, 0f, -2 * Lienzo.ZOOM_MAX, 2 * Lienzo.ZOOM_MAX),
            desplY = f(g.desplY, 0f, -2 * Lienzo.ZOOM_MAX, 2 * Lienzo.ZOOM_MAX),
            filtro = FiltroFoto.entries.firstOrNull { it.name == g.filtro } ?: FiltroFoto.ORIGINAL,
            capas = g.capas.take(MAX_CAPAS).mapNotNull { c ->
                val x = f(c.x, 0.5f, 0f, 1f)
                val y = f(c.y, 0.5f, 0f, 1f)
                val escala = f(c.escala, 1f, 0.3f, 6f)
                val giro = if (c.giro.isFinite()) c.giro else 0f
                when (c.tipo) {
                    "texto" -> c.texto.takeIf { it.isNotBlank() }?.let {
                        Capa.Texto(c.id, it, c.color, c.conFondo, x, y, escala, giro)
                    }
                    "sticker" -> if (c.emoji.isBlank() && c.ruta.isBlank()) null
                    else Capa.Sticker(c.id, c.emoji, c.ruta, x, y, escala, giro)
                    else -> null
                }
            },
        )
    }
}

/**
 * Los borradores en el telefono: la fila en la base y el archivo en la carpeta.
 *
 * Todo pasa por un candado. Guardar puede correr en segundo plano -al salir
 * del editor, o cuando la app pasa al fondo con el editor abierto- y publicar
 * descarta el borrador al terminar: sin el candado, un guardado que llega
 * tarde resucitaria el borrador de un estado que ya se publico.
 */
class AlmacenBorradores(private val ctx: Context, private val dao: ChatDao) {

    private val carpeta: File by lazy { File(ctx.filesDir, BorradoresEstado.CARPETA).apply { mkdirs() } }
    private val candado = Mutex()

    /**
     * Los que ya se publicaron o descartaron en este arranque. Un guardado que
     * llegue despues con ese id se ignora. Ver el KDoc de la clase.
     */
    private val cerrados = mutableSetOf<String>()

    @Volatile private var ultimaPoda = 0L

    /** El borrador para ofrecer al abrir el editor, ya sin lo vencido. */
    suspend fun cargar(): BorradorEstado? = withContext(Dispatchers.IO) {
        candado.withLock {
            podarSinCandado()
            dao.borradoresEstado().firstOrNull()?.let { e ->
                BorradoresEstado.deEntidad(e, existe = { esDeLaCarpeta(it) && File(it).exists() }, uriDe = { uriDe(File(it)) })
            }
        }
    }

    /**
     * Guarda o pisa el borrador [b]. Si su archivo todavia no es nuestro -una
     * URI de la galeria, una foto de la camara en el cache- se copia ahora.
     */
    suspend fun guardar(b: BorradorEstado) = withContext(Dispatchers.IO) {
        candado.withLock {
            if (b.id in cerrados) return@withLock
            if (!BorradoresEstado.valeLaPena(b)) {
                borrarSinCandado(b.id)
                return@withLock
            }
            val ahora = System.currentTimeMillis()
            val previo = dao.borradorEstado(b.id)
            val ruta = rutaPara(b, previo)
            // El archivo anterior se va si el nuevo es otro: cambiar de foto o
            // de modo no deja el primero ocupando sitio.
            previo?.medio?.takeIf { it.isNotBlank() && it != ruta && esDeLaCarpeta(it) }?.let { File(it).delete() }
            dao.guardarBorradorEstado(BorradoresEstado.aEntidad(b, ruta, previo?.creadoEn ?: ahora, ahora))
            // El tope se aplica al guardar: el nuevo es el mas reciente, asi
            // que lo que sobra es lo viejo.
            BorradoresEstado.aDescartar(dao.borradoresEstado(), ahora).forEach { borrarFila(it) }
        }
    }

    /** Publicado o descartado: la fila y el archivo se van, y no vuelven. */
    suspend fun descartar(id: String) = withContext(Dispatchers.IO) {
        candado.withLock {
            cerrados += id
            borrarSinCandado(id)
        }
    }

    /**
     * Lo vencido, lo que sobra del tope y los archivos huerfanos. Barato -una
     * tabla de una fila y una carpeta casi vacia-, pero igual se hace como
     * mucho una vez por hora: lo llama la lista de chats cada vez que se abre.
     */
    suspend fun podar() = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() - ultimaPoda < 60 * 60 * 1000L) return@withContext
        candado.withLock { podarSinCandado() }
    }

    /** Al cerrar sesion o cambiar de cuenta: los borradores eran de la otra persona. */
    suspend fun borrarTodo() = withContext(Dispatchers.IO) {
        candado.withLock {
            dao.borrarBorradoresEstado()
            carpeta.listFiles()?.forEach { it.delete() }
        }
    }

    private suspend fun podarSinCandado() {
        val ahora = System.currentTimeMillis()
        ultimaPoda = ahora
        BorradoresEstado.aDescartar(dao.borradoresEstado(), ahora).forEach { borrarFila(it) }
        val usados = dao.borradoresEstado().map { it.medio }.filter { it.isNotBlank() }.toSet()
        val enCarpeta = carpeta.listFiles()?.map { it.absolutePath }.orEmpty()
        BorradoresEstado.huerfanos(enCarpeta, usados).forEach { File(it).delete() }
    }

    private suspend fun borrarSinCandado(id: String) {
        dao.borradorEstado(id)?.let { borrarFila(it) }
    }

    private suspend fun borrarFila(e: BorradorEstadoEnt) {
        if (e.medio.isNotBlank() && esDeLaCarpeta(e.medio)) File(e.medio).delete()
        dao.borrarBorradorEstado(e.id)
    }

    /**
     * La ruta del archivo del borrador, copiandolo si hace falta. Vacia si no
     * hay archivo, si no se pudo leer o si pasa el limite de lo que se dejaria
     * publicar: guardar 300 MB de un video que igual seria rechazado no ayuda
     * a nadie. El borrador se guarda igual, sin el archivo, y la pregunta de
     * retomarlo lo dice.
     */
    private fun rutaPara(b: BorradorEstado, previo: BorradorEstadoEnt?): String {
        if (b.medio.isBlank()) return ""
        if (b.rutaMedio.isNotBlank() && esDeLaCarpeta(b.rutaMedio) && File(b.rutaMedio).exists()) return b.rutaMedio
        val anterior = previo?.medio?.takeIf { it.isNotBlank() && File(it).exists() }
        if (anterior != null && b.medio == uriDe(File(anterior))) return anterior

        val uri = Uri.parse(b.medio)
        val mime = if (uri.scheme == "file") null else runCatching { ctx.contentResolver.getType(uri) }.getOrNull()
        val ext = if (uri.scheme == "file") {
            uri.path.orEmpty().substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)
                .ifBlank { BorradoresEstado.extensionPara(null, b.modo) }
        } else BorradoresEstado.extensionPara(mime, b.modo)
        val destino = File(carpeta, "${b.id}-${System.currentTimeMillis()}.$ext")
        val limite = BorradoresEstado.limiteBytes(b.modo)
        val ok = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { ent ->
                destino.outputStream().buffered().use { sal ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = ent.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > limite) return@runCatching false
                        sal.write(buf, 0, n)
                    }
                }
                true
            } ?: false
        }.getOrDefault(false)
        if (!ok) {
            destino.delete()
            return ""
        }
        return destino.absolutePath
    }

    private fun esDeLaCarpeta(ruta: String): Boolean =
        runCatching { File(ruta).canonicalFile.parentFile == carpeta.canonicalFile }.getOrDefault(false)

    private fun uriDe(f: File): String =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".archivos", f).toString()
}
