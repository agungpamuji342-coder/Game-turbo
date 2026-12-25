package id.turbo.gameturbo.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenConfigTest {

    @Test
    fun `layar bawaan Pad Mini diskalakan dengan rasio tetap`() {
        val c = ScreenConfig.parse("Physical size: 800x1340", "Physical density: 213")!!
        assertNull(c.sizeOverride)
        assertNull(c.densityOverride)
        assertEquals(ScaledScreen(680, 1140, 181), c.scaled(85))
        assertEquals(ScaledScreen(600, 1004, 160), c.scaled(75))
        assertEquals(ScaledScreen(480, 804, 128), c.scaled(60))
    }

    @Test
    fun `override milik pengguna dipakai sebagai dasar dan disimpan`() {
        val c = ScreenConfig.parse(
            "Physical size: 800x1340\nOverride size: 720x1206",
            "Physical density: 213\nOverride density: 190",
        )!!
        assertEquals(720, c.width)
        assertEquals("720x1206", c.sizeOverride)
        assertEquals("190", c.densityOverride)
    }

    @Test
    fun `output tidak dikenal ditolak`() {
        assertNull(ScreenConfig.parse("Error: denied", "Physical density: 213"))
        assertNull(ScreenConfig.parse("Physical size: 800x1340", ""))
    }
}
