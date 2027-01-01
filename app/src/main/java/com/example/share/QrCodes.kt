package com.example.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import java.util.concurrent.Executors
import kotlin.math.abs

/** A tiled code with the Lumen mark, in shades of the accent. Dark on light, so every scanner reads it. */
internal fun qrBitmap(text: String, accent: Int, size: Int = 720): Bitmap {
    val matrix = Encoder.encode(text, ErrorCorrectionLevel.Q, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
    val count = matrix.width
    val cell = size.toFloat() / (count + 6)
    val start = cell * 3
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val paper = qrPaper(accent)
    val ink = ColorUtils.blendARGB(accent, Color.BLACK, 0.55f)
    val eye = ColorUtils.blendARGB(accent, Color.BLACK, 0.3f)
    canvas.drawColor(paper)
    val mid = (count - 1) / 2
    paint.color = ink
    for (y in 0 until count) for (x in 0 until count) {
        val corner = (x < 7 && y < 7) || (x >= count - 7 && y < 7) || (x < 7 && y >= count - 7)
        val hole = abs(x - mid) <= 3 && abs(y - mid) <= 3
        if (!corner && !hole && matrix.get(x, y).toInt() == 1) {
            val left = start + (x + 0.05f) * cell
            val top = start + (y + 0.05f) * cell
            canvas.drawRoundRect(left, top, left + cell * 0.9f, top + cell * 0.9f, cell * 0.28f, cell * 0.28f, paint)
        }
    }
    fun block(x: Int, y: Int, side: Int, round: Float, color: Int) {
        paint.color = color
        val left = start + x * cell
        val top = start + y * cell
        canvas.drawRoundRect(left, top, left + side * cell, top + side * cell, round * cell, round * cell, paint)
    }
    for ((x, y) in listOf(0 to 0, count - 7 to 0, 0 to count - 7)) {
        block(x, y, 7, 1.2f, ink)
        block(x + 1, y + 1, 5, 0.4f, paper)
        block(x + 2, y + 2, 3, 0.1f, eye)
    }
    // Three rising panels in the middle; level Q error correction covers the gap.
    val centre = start + (mid + 0.5f) * cell
    for (k in 0..2) {
        paint.color = if (k == 1) eye else ink
        val left = centre + (-1.9f + 1.3f * k) * cell
        val top = centre + (0.6f - k) * cell
        canvas.drawRoundRect(left, top, left + 1.1f * cell, top + (1.6f + 0.8f * k) * cell, 0.4f * cell, 0.4f * cell, paint)
    }
    return bitmap
}

/** The light tint behind a code. */
internal fun qrPaper(accent: Int): Int = ColorUtils.blendARGB(accent, Color.WHITE, 0.92f)

private fun read(image: ImageProxy): String? {
    val plane = image.planes[0]
    val stride = plane.rowStride
    val data = ByteArray(stride * image.height)
    plane.buffer.rewind()
    plane.buffer.get(data, 0, minOf(plane.buffer.remaining(), data.size))
    val source = PlanarYUVLuminanceSource(data, stride, image.height, 0, 0, image.width, image.height, false)
    return runCatching {
        QRCodeReader().decode(
            BinaryBitmap(HybridBinarizer(source)),
            mapOf(DecodeHintType.CHARACTER_SET to "UTF-8"),
        ).text
    }.getOrNull()
}

/** Back camera preview that reports the first code [accept] takes. */
@Composable
internal fun QrScanner(accept: (String) -> Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(accept)
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        var found = false
        var live = true
        controller.setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(worker) { image ->
            val text = image.use { read(it) }
            if (text != null) main.execute { if (live && !found) found = latest(text) }
        }
        controller.bindToLifecycle(owner)
        onDispose {
            live = false
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            worker.shutdown()
        }
    }
    AndroidView({ PreviewView(it).also { view ->
        // TextureView draws correctly inside clipped, animated Compose layouts.
        view.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        view.controller = controller
    } }, modifier)
}
