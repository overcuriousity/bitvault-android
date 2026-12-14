package org.overcuriousity.bitvault.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

private const val DARK = 0xFF000000.toInt()
private const val LIGHT = 0xFFFFFFFF.toInt()

/**
 * ARGB pixels, row by row, of a `sizePx` square QR code of [text]: error correction M, a quiet
 * zone of 4 modules. Always black on white, whatever the theme, so every scanner reads it.
 */
fun qrPixels(text: String, sizePx: Int): IntArray {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 4,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    return IntArray(sizePx * sizePx) { i -> if (m[i % sizePx, i / sizePx]) DARK else LIGHT }
}

/** [qrPixels] as a bitmap for Compose. */
fun qrBitmap(text: String, sizePx: Int): ImageBitmap =
    Bitmap.createBitmap(qrPixels(text, sizePx), sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
