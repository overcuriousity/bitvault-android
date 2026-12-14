package org.overcuriousity.bitvault.ui

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Decodes the exact pixels [qrBitmap] wraps. The Bitmap itself needs a device (android.jar's
 * classes are stubs on the JVM), so the test reads [qrPixels], which qrBitmap hands over unchanged.
 */
class QrTest {
    private fun decode(pixels: IntArray, size: Int): String {
        val source = RGBLuminanceSource(size, size, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }

    @Test
    fun qr_encodes_the_url() {
        val url = "https://paste.example.org/apple-banana-cherry"
        assertEquals(url, decode(qrPixels(url, 512), 512))
    }

    @Test
    fun qr_encodes_a_short_url_at_a_small_size() {
        val url = "https://s.example.org/abc"
        assertEquals(url, decode(qrPixels(url, 200), 200))
    }

    @Test
    fun qr_pixels_fill_the_requested_square() {
        assertEquals(300 * 300, qrPixels("x", 300).size)
    }
}
