package com.wtfuck.app

import com.wtfuck.app.datos.BaseLocal
import com.wtfuck.app.datos.BorradorEstado
import com.wtfuck.app.datos.BorradorEstadoEnt
import com.wtfuck.app.datos.BorradoresEstado
import com.wtfuck.app.datos.Capa
import com.wtfuck.app.datos.EdicionFoto
import com.wtfuck.app.datos.FiltroFoto
import com.wtfuck.app.datos.Lienzo
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Las reglas de los borradores de estados: el tope, la caducidad, los
 * huerfanos y el formato en que se guarda la foto editada.
 *
 * Existen porque un borrador que no se borra es basura que nadie ve -un video
 * son decenas de megas- y uno que se borra de mas es trabajo perdido.
 */
class BorradoresEstadoTest {

    private val dia = 24L * 60 * 60 * 1000
    private val ahora = 1_800_000_000_000L

    private fun ent(id: String, actualizadoEn: Long, modo: String = "TEXTO", medio: String = "") = BorradorEstadoEnt(
        id = id, modo = modo, texto = "hola", fondo = "", medio = medio, edicion = "",
        menciones = "", creadoEn = actualizadoEn, actualizadoEn = actualizadoEn,
    )

    // ---------------------------------------------------------------- caducidad

    @Test
    fun `un borrador vive siete dias y ni uno mas`() {
        assertFalse(BorradoresEstado.vencido(ahora - 7 * dia + 1_000, ahora))
        assertTrue(BorradoresEstado.vencido(ahora - 7 * dia - 1_000, ahora))
    }

    @Test
    fun `uno que dice ser del futuro lejano tambien vence`() {
        // Un reloj adelantado al guardarlo lo dejaria sin vencer nunca.
        assertTrue(BorradoresEstado.vencido(ahora + 8 * dia, ahora))
        assertFalse("unos minutos de desfase no lo tiran", BorradoresEstado.vencido(ahora + 60_000, ahora))
    }

    // ---------------------------------------------------------------- tope

    @Test
    fun `con tope uno se queda el mas reciente y el resto sobra`() {
        val viejo = ent("viejo", ahora - 2 * dia)
        val nuevo = ent("nuevo", ahora - 60_000)
        val sobran = BorradoresEstado.aDescartar(listOf(viejo, nuevo), ahora)
        assertEquals(listOf("viejo"), sobran.map { it.id })
    }

    @Test
    fun `el tope por defecto es uno`() {
        assertEquals(1, BorradoresEstado.TOPE)
    }

    @Test
    fun `lo vencido sobra aunque este dentro del tope`() {
        val unico = ent("unico", ahora - 8 * dia)
        assertEquals(listOf("unico"), BorradoresEstado.aDescartar(listOf(unico), ahora).map { it.id })
    }

    @Test
    fun `con un tope mayor se quedan los N mas recientes`() {
        val l = (1..5).map { ent("b$it", ahora - it * 60_000L) }
        val sobran = BorradoresEstado.aDescartar(l, ahora, tope = 3).map { it.id }.toSet()
        assertEquals(setOf("b4", "b5"), sobran)
    }

    @Test
    fun `un modo que esta version no conoce sobra`() {
        val raro = ent("raro", ahora, modo = "HOLOGRAMA")
        assertEquals(listOf("raro"), BorradoresEstado.aDescartar(listOf(raro), ahora).map { it.id })
    }

    @Test
    fun `sin borradores no sobra nada y no revienta`() {
        assertTrue(BorradoresEstado.aDescartar(emptyList(), ahora).isEmpty())
    }

    // ---------------------------------------------------------------- archivos

    @Test
    fun `los archivos que ningun borrador nombra son huerfanos`() {
        val h = BorradoresEstado.huerfanos(
            archivos = listOf("/d/a.jpg", "/d/b.mp4", "/d/c.m4a"),
            referenciados = setOf("/d/b.mp4"),
        )
        assertEquals(listOf("/d/a.jpg", "/d/c.m4a"), h)
    }

    @Test
    fun `la extension sale del tipo, y si no se sabe, del modo`() {
        assertEquals("png", BorradoresEstado.extensionPara("image/png", "FOTO"))
        assertEquals("mp4", BorradoresEstado.extensionPara("VIDEO/MP4", "VIDEO"))
        assertEquals("mp4", BorradoresEstado.extensionPara(null, "VIDEO"))
        assertEquals("m4a", BorradoresEstado.extensionPara("application/octet-stream", "AUDIO"))
        assertEquals("jpg", BorradoresEstado.extensionPara(null, "FOTO"))
    }

    // ---------------------------------------------------------------- que se guarda

    @Test
    fun `un editor abierto y vacio no es un borrador`() {
        assertFalse(BorradoresEstado.valeLaPena(BorradorEstado(id = "x", modo = "TEXTO", fondo = "#0F1717")))
        assertFalse(BorradoresEstado.valeLaPena(BorradorEstado(id = "x", modo = "TEXTO", texto = "   ")))
    }

    @Test
    fun `basta un texto, un archivo, una mencion o una capa`() {
        assertTrue(BorradoresEstado.valeLaPena(BorradorEstado(id = "x", modo = "TEXTO", texto = "hola")))
        assertTrue(BorradoresEstado.valeLaPena(BorradorEstado(id = "x", modo = "VIDEO", medio = "content://v")))
        assertTrue(BorradoresEstado.valeLaPena(BorradorEstado(id = "x", modo = "FOTO", menciones = listOf("ana"))))
        val conCapa = EdicionFoto(capas = listOf(Capa.Sticker(id = 1, emoji = "🔥")))
        assertTrue(BorradoresEstado.valeLaPena(BorradorEstado(id = "x", modo = "FOTO", edicion = conCapa)))
    }

    @Test
    fun `la fila y el borrador van y vuelven sin perder nada`() {
        val edicion = EdicionFoto(capas = listOf(Capa.Texto(id = 7, texto = "hola", color = 0xFFFFD54F)))
        val b = BorradorEstado(
            id = "b1", modo = "FOTO", texto = "un pie", fondo = "",
            medio = "content://x/1", edicion = edicion, menciones = listOf("ana", "beto"),
        )
        val e = BorradoresEstado.aEntidad(b, rutaMedio = "/files/borradores_estado/b1.jpg", creadoEn = 10, ahora = 20)
        assertEquals("ana,beto", e.menciones)
        assertEquals(20, e.actualizadoEn)
        val vuelta = BorradoresEstado.deEntidad(e, existe = { true }, uriDe = { "content://prov/$it" })
        assertEquals("content://prov//files/borradores_estado/b1.jpg", vuelta.medio)
        assertEquals("/files/borradores_estado/b1.jpg", vuelta.rutaMedio)
        assertEquals(edicion, vuelta.edicion)
        assertEquals(listOf("ana", "beto"), vuelta.menciones)
        assertEquals("un pie", vuelta.texto)
    }

    @Test
    fun `si el archivo se perdio queda el resto del borrador`() {
        val e = ent("b1", ahora, modo = "VIDEO", medio = "/files/borradores_estado/b1.mp4")
        val b = BorradoresEstado.deEntidad(e, existe = { false }, uriDe = { error("no deberia pedirse") })
        assertEquals("", b.medio)
        assertEquals("", b.rutaMedio)
        assertEquals("hola", b.texto)
        assertTrue("y la pregunta lo dice", BorradoresEstado.etiqueta(b).contains("no se guardó"))
    }

    @Test
    fun `la etiqueta dice que es y a quien menciona`() {
        val b = BorradorEstado(id = "x", modo = "FOTO", medio = "content://f", menciones = listOf("a", "b", "c", "d", "e"))
        assertEquals("Estado con foto · con @a, @b, @c y 2 más", BorradoresEstado.etiqueta(b))
        assertEquals("Estado de texto", BorradoresEstado.etiqueta(BorradorEstado(id = "x", modo = "TEXTO")))
    }

    @Test
    fun `la antiguedad se dice en dias cuando pasa de un dia`() {
        assertEquals("hace un momento", BorradoresEstado.antiguedad(10_000))
        assertEquals("hace 5 min", BorradoresEstado.antiguedad(5 * 60_000L))
        assertEquals("hace 3 h", BorradoresEstado.antiguedad(3 * 3_600_000L))
        assertEquals("hace 1 día", BorradoresEstado.antiguedad(dia + 1))
        assertEquals("hace 6 días", BorradoresEstado.antiguedad(6 * dia + 5))
        assertEquals("un reloj para atras no da negativo", "hace un momento", BorradoresEstado.antiguedad(-5_000))
    }

    // ---------------------------------------------------------------- la foto editada

    @Test
    fun `la edicion de la foto vuelve igual que se guardo`() {
        val e = EdicionFoto(
            giro = 90, zoom = 2.5f, desplX = 0.1f, desplY = -0.2f,
            filtro = FiltroFoto.entries.last(),
            capas = listOf(
                Capa.Texto(id = 1, texto = "Lima", color = 0xFF26E0E0, conFondo = false, x = 0.2f, y = 0.8f, escala = 1.5f, giro = 12f),
                Capa.Sticker(id = 2, emoji = "🔥", x = 0.7f, y = 0.3f, escala = 2f, giro = -30f),
                Capa.Sticker(id = 3, ruta = "/files/stickers/a.webp"),
            ),
        )
        assertEquals(e, BorradoresEstado.leerEdicion(BorradoresEstado.codificarEdicion(e)))
    }

    @Test
    fun `sin edicion o con basura no hay edicion`() {
        assertEquals("", BorradoresEstado.codificarEdicion(null))
        assertNull(BorradoresEstado.leerEdicion(""))
        assertNull(BorradoresEstado.leerEdicion("{esto no es json"))
    }

    @Test
    fun `los numeros imposibles se acotan al leer`() {
        // Un zoom de mil o un NaN dejarian la foto fuera del marco sin forma
        // de traerla de vuelta.
        val json = """{"giro":450,"zoom":1000.0,"desplX":0.0,"desplY":0.0,"filtro":"NO_EXISTE",
            "capas":[{"tipo":"texto","id":1,"x":7.0,"y":-3.0,"escala":99.0,"texto":"a"},
                     {"tipo":"texto","id":2,"texto":"   "},
                     {"tipo":"sticker","id":3},
                     {"tipo":"marciano","id":4}]}"""
        val e = BorradoresEstado.leerEdicion(json)!!
        assertEquals(90, e.giro)
        assertEquals(Lienzo.ZOOM_MAX, e.zoom)
        assertEquals(FiltroFoto.ORIGINAL, e.filtro)
        assertEquals("solo sobrevive la capa con algo", 1, e.capas.size)
        val t = e.capas.single() as Capa.Texto
        assertEquals(1f, t.x)
        assertEquals(0f, t.y)
        assertEquals(6f, t.escala)
    }

    // ---------------------------------------------------------------- migracion

    /**
     * La migracion 40→41 y la entidad tienen que nombrar las mismas columnas,
     * con el tipo que Room espera y NOT NULL. Si no coinciden, Room aborta al
     * abrir la base en el telefono de quien actualiza -con su historial
     * adentro-; esto lo dice antes.
     */
    @Test
    fun `la tabla de la migracion es la de la entidad`() {
        val sql = BaseLocal.CREAR_BORRADOR_ESTADO
        val columnas = Regex("`(\\w+)` (TEXT|INTEGER) NOT NULL").findAll(sql)
            .associate { it.groupValues[1] to it.groupValues[2] }
        val campos = BorradorEstadoEnt::class.java.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
            .associate { f ->
                f.name to when (f.type) {
                    String::class.java -> "TEXT"
                    java.lang.Long.TYPE, Integer.TYPE, java.lang.Boolean.TYPE -> "INTEGER"
                    else -> "?"
                }
            }
        assertEquals(campos, columnas)
        assertTrue(sql.contains("PRIMARY KEY(`id`)"))
        assertTrue(sql.contains("`borrador_estado`"))
        assertFalse("sin DEFAULT: ver la nota de CREAR_HISTORIA", sql.contains("DEFAULT"))
    }
}
