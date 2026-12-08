package com.wtfuck.app

import com.wtfuck.app.datos.PlanVideo
import com.wtfuck.app.datos.PlanVideo.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Que se hace con un video antes de mandarlo. Los bordes que importan: un
 * video que ya es chico no se toca, uno vertical se mide por el lado corto, y
 * uno largo se aprieta hasta caber o se dice cuanto cabe.
 */
class PlanVideoTest {

    private val mb = 1024L * 1024
    private val limite = 64 * mb

    private fun plan(
        ancho: Int = 1920,
        alto: Int = 1080,
        bps: Long? = 17_000_000,
        segundos: Int = 30,
        bytes: Long = 60 * mb,
        hd: Boolean = false,
    ) = PlanVideo.decidir(ancho, alto, bps, segundos * 1000L, bytes, hd, limite)

    @Test
    fun `un 1080p de camara en estandar baja a 720p y 2 Mbps`() {
        val p = plan() as Plan.Comprimir
        assertEquals(720, p.ladoCorto)
        assertEquals(PlanVideo.VIDEO_SD_BPS, p.videoBps)
        assertTrue("30 s a ~2.1 Mbps son unos 8 MB", p.bytesEstimados in 7 * mb..9 * mb)
    }

    @Test
    fun `en HD un 1080p se queda en 1080p pero baja el bitrate`() {
        val p = plan(hd = true) as Plan.Comprimir
        assertEquals(1080, p.ladoCorto)
        assertEquals(PlanVideo.VIDEO_HD_BPS, p.videoBps)
    }

    @Test
    fun `un vertical se mide por el lado corto`() {
        val p = plan(ancho = 1080, alto = 1920) as Plan.Comprimir
        assertEquals(720, p.ladoCorto)
    }

    @Test
    fun `un video ya chico sale tal cual`() {
        assertEquals(Plan.TalCual, plan(ancho = 1280, alto = 720, bps = 1_800_000, bytes = 7 * mb))
    }

    @Test
    fun `nunca se sube la resolucion`() {
        val p = plan(ancho = 640, alto = 480, bps = 8_000_000, bytes = 30 * mb, hd = true) as Plan.Comprimir
        assertEquals(480, p.ladoCorto)
    }

    @Test
    fun `uno largo se aprieta para caber en vez de rechazarse`() {
        // 6 minutos a 2 Mbps serian ~92 MB: no cabe con el bitrate de siempre.
        val p = plan(segundos = 360, bytes = 700 * mb) as Plan.Comprimir
        assertTrue(p.videoBps < PlanVideo.VIDEO_SD_BPS)
        assertTrue(p.videoBps >= PlanVideo.MINIMO_BPS)
        assertTrue("tiene que caber", p.bytesEstimados <= limite)
    }

    @Test
    fun `uno demasiado largo no cabe y dice cuanto cabe`() {
        val p = plan(segundos = 30 * 60, bytes = 3000 * mb) as Plan.NoCabe
        // 64 MB a 628 kbps son unos 13 minutos.
        assertTrue(p.minutosQueCaben in 11..14)
        assertTrue(PlanVideo.aviso(p).contains("${p.minutosQueCaben} min"))
    }

    @Test
    fun `sin bitrate declarado se calcula del tamano`() {
        // 7 MB en 30 s son ~1.9 Mbps: chico, va tal cual.
        assertEquals(Plan.TalCual, plan(ancho = 1280, alto = 720, bps = null, bytes = 7 * mb))
    }

    @Test
    fun `sin duracion no se puede planear`() {
        assertEquals(Plan.TalCual, plan(segundos = 0, bytes = 10 * mb))
        assertTrue(plan(segundos = 0, bytes = 100 * mb) is Plan.NoCabe)
    }

    @Test
    fun `sin medidas se comprime al objetivo`() {
        val p = plan(ancho = 0, alto = 0) as Plan.Comprimir
        assertEquals(720, p.ladoCorto)
    }
}
