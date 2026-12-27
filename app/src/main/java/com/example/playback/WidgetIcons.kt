package com.example.playback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/** An accent circle holding a dark play or pause mark. */
internal fun roundButton(accent: Int, pause: Boolean): Bitmap {
    val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = accent
    canvas.drawCircle(72f, 72f, 72f, paint)
    paint.color = 0xFF08211F.toInt()
    if (pause) {
        canvas.drawRect(51f, 46f, 66f, 98f, paint)
        canvas.drawRect(78f, 46f, 93f, 98f, paint)
    } else {
        val play = Path().apply {
            moveTo(56f, 43f)
            lineTo(103f, 72f)
            lineTo(56f, 101f)
            close()
        }
        canvas.drawPath(play, paint)
    }
    return bitmap
}
