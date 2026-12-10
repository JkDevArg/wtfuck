package com.wtfuck.app

import com.wtfuck.app.datos.DiagnosticoLlamada
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticoLlamadaTest {

    private val codec = "codec" to mapOf<String, Any?>("id" to "C1", "mimeType" to "video/VP8")

    @Test fun sinVideoNoHayLinea() {
        assertNull(DiagnosticoLlamada.resumir(listOf("inbound-rtp" to mapOf("kind" to "audio"))))
    }

    @Test fun resumeLoQueRecibeYLoQueEnvia() {
        val l = DiagnosticoLlamada.resumir(listOf(
            codec,
            "inbound-rtp" to mapOf(
                "kind" to "video", "codecId" to "C1", "decoderImplementation" to "c2.mtk.vp8.decoder",
                "frameWidth" to 640L, "frameHeight" to 480L, "framesPerSecond" to 23.5,
                "framesDecoded" to 900L, "freezeCount" to 3L, "totalFreezesDuration" to 4.25,
                "packetsLost" to 12, "pliCount" to 2L,
            ),
            "outbound-rtp" to mapOf(
                "kind" to "video", "codecId" to "C1", "encoderImplementation" to "libvpx",
                "qualityLimitationReason" to "cpu", "framesEncoded" to java.math.BigInteger.valueOf(880),
            ),
        ))!!
        assertTrue(l, "recibe VP8 dec=c2.mtk.vp8.decoder 640x480 fps=23.50" in l)
        assertTrue(l, "congel=3/4.25s" in l)
        assertTrue(l, "envia VP8 cod=libvpx" in l)
        assertTrue(l, "limite=cpu" in l)
        assertTrue(l, "cod=880" in l)
    }

    @Test fun noLlevaDireccionesNiCandidatos() {
        val l = DiagnosticoLlamada.resumir(listOf(
            "inbound-rtp" to mapOf("kind" to "video"),
            "local-candidate" to mapOf("address" to "192.168.1.20", "port" to 5000),
            "candidate-pair" to mapOf(
                "nominated" to true, "state" to "succeeded", "currentRoundTripTime" to 0.012,
                "availableOutgoingBitrate" to 1_500_000.0,
            ),
        ))!!
        assertFalse(l, "192.168" in l)
        assertTrue(l, "rtt=0.01s" in l)
        assertTrue(l, "subida=1500000" in l)
    }
}
