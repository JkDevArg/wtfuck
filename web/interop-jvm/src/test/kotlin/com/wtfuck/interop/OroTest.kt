package com.wtfuck.interop

import com.wtfuck.protocol.Carga
import com.wtfuck.protocol.CodigoRecuperacion
import com.wtfuck.protocol.MensajeHistorico
import com.wtfuck.protocol.Relleno
import com.wtfuck.protocol.mencionesEn
import com.wtfuck.protocol.paraLaRed
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import kotlin.test.Test

/**
 * Las "pruebas de oro" de la web: Kotlin escribe los JSON de referencia en
 * `web/app/src/datos/oro/` y `protocolo.test.ts` exige que TypeScript los
 * produzca y los lea IGUAL, byte a byte.
 *
 * Si alguien cambia `Carga` en el contrato, este test reescribe los archivos,
 * el diff de git lo muestra y la prueba de la web falla hasta que se ajuste.
 * Mismos ajustes que la app: `jsonApp` (encodeDefaults, ignoreUnknownKeys).
 */
class OroTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val dir = File(System.getProperty("wtfuck.web") ?: "web", "app/src/datos/oro").apply { mkdirs() }

    private fun escribir(nombre: String, contenido: String) = File(dir, nombre).writeText(contenido + "\n")

    @Test
    fun `escribe los JSON de referencia`() {
        val textos = listOf("hola", "con ñ, tildes y 🙂", "", "comillas \" y \\ barra\nsalto")
        escribir(
            "textos.json",
            json.encodeToString(
                ListSerializer(String.serializer()),
                textos.map { json.encodeToString(Carga.serializer(), Carga.Texto(cuerpo = it)) },
            ),
        )

        val conClave = Carga.ConClaveGrupo("U0tETQ==", Carga.Texto(cuerpo = "a todos"))
        escribir("con-clave.json", json.encodeToString(Carga.serializer(), conClave))

        val historial = Carga.Historial(
            conversacionId = "0b4a5f0e-5b8f-4f43-9a3d-6a1f2a6b7c8d",
            mensajes = listOf(
                MensajeHistorico(id = "m1", autor = "ana", esMio = false, texto = "uno", creadoEn = 1_759_900_000_000),
                MensajeHistorico(id = "m2", autor = "beto", esMio = true, texto = "dos", creadoEn = 1_759_900_000_001),
            ),
        )
        escribir("historial.json", json.encodeToString(Carga.serializer(), historial))

        // W3: adjunto, edicion y respuesta.
        val adjunto = com.wtfuck.protocol.CargaAdjunto(
            adjuntoId = "0199aaaa-bbbb-7ccc-8ddd-eeeeffff0000", clase = "imagen",
            clave = "q3VhbGNsYXZlZGUzMmJ5dGVzcGFyYWxhcHJ1ZWJhIQ==", nonce = "AbCdEfGhIjKlMnOp",
            mime = "image/jpeg", nombre = "foto.jpg", bytes = 245_760, ancho = 1600, alto = 1200,
            pie = "Mira esto", miniatura = "/9j/4AAQ",
        )
        escribir("adjunto.json", json.encodeToString(Carga.serializer(), adjunto))
        escribir("edicion.json", json.encodeToString(Carga.serializer(), Carga.Edicion("m1", "texto corregido")))
        escribir(
            "respuesta.json",
            json.encodeToString(
                Carga.serializer(),
                Carga.Texto(cuerpo = "Sí", respondeA = "m1", respondeTexto = "¿Vienes?", respondeAutor = "tatiana"),
            ),
        )

        // Un archivo cifrado como CifradorArchivo de la app: AES-256-GCM en un
        // solo mensaje, etiqueta de 16 B al final, sin cabecera ni AAD.
        val clave = ByteArray(32) { (it * 7 + 1).toByte() }
        val nonce = ByteArray(12) { (it * 3 + 2).toByte() }
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(clave, "AES"), javax.crypto.spec.GCMParameterSpec(128, nonce))
        val b64e = Base64.getEncoder()
        escribir(
            "archivo.json",
            """{"clave":"${b64e.encodeToString(clave)}","nonce":"${b64e.encodeToString(nonce)}","claro":"archivo de prueba con ñ","cifrado":"${b64e.encodeToString(c.doFinal("archivo de prueba con ñ".toByteArray()))}"}""",
        )

        // La onda de una nota de voz: muestras -> 40 caracteres.
        val muestras = List(137) { i -> ((kotlin.math.sin(i / 7.0) + 1) / 2 * (i % 11) / 10).toFloat() }
        escribir(
            "onda.json",
            """{"muestras":[${muestras.joinToString(",")}],"pocas":"${com.wtfuck.protocol.Onda.codificar(listOf(0.2f, 0.9f, 0.5f))}","onda":"${com.wtfuck.protocol.Onda.codificar(muestras)}","vacia":"${com.wtfuck.protocol.Onda.codificar(emptyList())}"}""",
        )

        // Relleno: largos de entrada -> largo de salida.
        val largos = listOf(0, 1, 255, 256, 257, 8192, 8193, 16384, 16385, 61440, 61441, 70000)
        escribir(
            "relleno.json",
            json.encodeToString(
                ListSerializer(ListSerializer(Int.serializer())),
                largos.map { listOf(it, Relleno.poner(ByteArray(it) { 1 }).size) },
            ),
        )

        val conMenciones = "Hola @Ana y @beto_2, y @ana otra vez; @no y @x_muy_largo_mas_de_veinticuatro_caracteres"
        escribir("menciones.json", json.encodeToString(ListSerializer(String.serializer()), mencionesEn(conMenciones)))

        // Un texto rellenado, en base64: lo que de verdad se cifra.
        // W5b: el codigo de recuperacion. La web tiene que normalizarlo y derivar
        // el verificador EXACTAMENTE igual, o una cuenta web no se podria
        // recuperar desde la app (ni al reves).
        val codigos = listOf("QW7C-6TAE-28Q0-CZCS-CJHR-XHYR-86Y0", "R4MS-GN7J-P84P-6ANJ-5BNR-9314-RBC0", "7NFH-T2AZ-0F5Y-NC35-YA0E-BH18-07BG")
        val variantes = listOf(
            "qw7c 6tae 28q0 czcs cjhr xhyr 86y0", "QW7C6TAE28QOCZCSCJHRXHYR86YO", "R4MS-GN7J-P84P-6ANJ-5BNR-93l4-RBC0",
            "QW7C-6TAE-28Q0-CZCS-CJHR-XHYR-86Y1", "QW7C-6TAE-28Q0", "QW7C-6TAE-28Q0-CZCS-CJHR-XHYR-86Y0-0000", "QW7C-6TAE-28Q0-CZCS-CJHR-XHYR-86U0",
        )
        val b64 = Base64.getEncoder()
        escribir(
            "recuperacion.json",
            "{\"codigos\":[" + codigos.joinToString(",") { c ->
                val n = CodigoRecuperacion.normalizar(c)!!
                "{\"codigo\":\"$c\",\"normalizado\":\"$n\"," +
                    "\"verificador\":\"${b64.encodeToString(CodigoRecuperacion.verificadorServidor(n))}\"," +
                    "\"identidad\":\"${b64.encodeToString(CodigoRecuperacion.claveDeIdentidad(n))}\"}"
            } + "],\"variantes\":[" + variantes.joinToString(",") { v ->
                "[\"$v\"," + (CodigoRecuperacion.normalizar(v)?.let { "\"$it\"" } ?: "null") + "]"
            } + "]}",
        )

        val claro = Relleno.poner(json.encodeToString(Carga.serializer(), Carga.Texto(cuerpo = "hola")).toByteArray())
        escribir("texto-rellenado.b64", Base64.getEncoder().encodeToString(claro))

        // Contenido especial: ubicacion, en vivo, contacto, encuesta, evento,
        // voto, pedido de ubicacion, llamada programada y privacidad avanzada.
        // Coordenadas NO enteras a proposito: un Double entero sale "1.0" en
        // Kotlin y "1" en JS (los dos se leen bien, pero no son iguales byte a
        // byte, y aqui se compara byte a byte).
        val especiales = linkedMapOf<String, Carga>(
            "ubicacion" to Carga.Ubicacion(lat = -12.046374, lon = -77.042793, precisionM = 15, etiqueta = "Plaza de Armas"),
            "ubicacionConMapa" to Carga.Ubicacion(lat = -12.119123, lon = -77.034912, precisionM = 8, conMapa = true),
            "vivo" to Carga.UbicacionEnVivo(
                mensajeId = "0199aaaa-bbbb-7ccc-8ddd-000000000001", lat = -12.05, lon = -77.04, precisionM = 20,
                hasta = 1_790_000_000_000, secuencia = 3, recibidaEn = 1_789_999_000_000, conMapa = true,
                estela = listOf(com.wtfuck.protocol.PuntoEstela(-12.04, -77.03, 1_789_998_000_000)),
            ).paraLaRed(),
            "vivoFin" to Carga.UbicacionEnVivoFin("0199aaaa-bbbb-7ccc-8ddd-000000000001"),
            "contacto" to Carga.Contacto(username = "ana_prueba", nombre = "Ana Prueba"),
            "encuesta" to Carga.Encuesta("¿Dónde almorzamos?", listOf("Chifa", "Pollería", "Menú"), multiple = true, cierraEn = 1_790_000_000_000),
            "encuestaSimple" to Carga.Encuesta("¿Sí o no?", listOf("Sí", "No")),
            "evento" to Carga.Evento("Reunión de equipo", 1_790_000_000_000, lugar = "Sala 3", nota = "Traer laptop"),
            "eventoSolo" to Carga.Evento("Pichanga", 1_790_000_000_000),
            "voto" to Carga.Voto("0199aaaa-bbbb-7ccc-8ddd-000000000002", listOf(0, 2)),
            "votoRetirado" to Carga.Voto("0199aaaa-bbbb-7ccc-8ddd-000000000002"),
            // PedidosUbicacion.TEXTO vive en la app (no en el contrato): se copia aqui.
            "pedido" to Carga.Texto(cuerpo = "📍 ¿Me compartes tu ubicación?", pedidoUbicacion = com.wtfuck.protocol.PedidoUbicacion()),
            "llamada" to Carga.Texto(
                cuerpo = "📅 Llamada programada",
                llamadaProgramada = com.wtfuck.protocol.LlamadaProgramada("Revisión semanal", 1_790_000_000_000, conVideo = true),
            ),
            "privacidad" to Carga.Texto(cuerpo = "Activó la privacidad avanzada", privacidadAvanzada = true),
        )
        escribir(
            "especiales.json",
            json.encodeToString(
                kotlinx.serialization.builtins.MapSerializer(String.serializer(), String.serializer()),
                especiales.mapValues { (_, c) -> json.encodeToString(Carga.serializer(), c) },
            ),
        )
    }
}
