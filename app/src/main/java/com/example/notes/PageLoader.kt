package com.example.notes

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

private const val KEPT = 12

/**
 * Draws PDF pages away from the screen thread, so scrolling never waits for a page.
 * It has its own reader. Call everything here from the screen thread.
 */
class PageLoader(private val file: File, private val onReady: () -> Unit) {
  private val worker = Executors.newSingleThreadExecutor()
  private val screen = Handler(Looper.getMainLooper())
  /** Page sizes in points, filled in shortly after opening. */
  val sizes = ConcurrentHashMap<Int, Pair<Float, Float>>()
  private val pictures = object : LinkedHashMap<Int, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>) = size > KEPT
  }
  private val queued = mutableSetOf<Int>()
  @Volatile private var wanted: Set<Int> = emptySet()
  @Volatile private var round = 0
  // Only touched on the worker.
  private var renderer: PdfRenderer? = null
  private var closed = false

  init {
    worker.execute {
      renderer = runCatching {
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
      }.getOrNull()
    }
  }

  /** Reads every page size, a few at a time so that pages still draw in between. */
  fun measure(from: Int = 0) {
    worker.execute {
      val open = renderer ?: return@execute
      val to = minOf(from + 20, open.pageCount)
      for (number in from until to) {
        runCatching { open.openPage(number).use { sizes[number] = it.width.toFloat() to it.height.toFloat() } }
      }
      screen.post {
        if (!closed) {
          onReady()
          if (to < open.pageCount) measure(to)
        }
      }
    }
  }

  fun get(number: Int): Bitmap? = pictures[number]

  /** Asks for these pages, most urgent first, [width] pixels wide. Others still waiting are dropped. */
  fun want(numbers: List<Int>, width: Int) {
    val list = numbers.take(KEPT)
    wanted = list.toSet()
    list.forEach { number ->
      if (number in pictures || number in queued) return@forEach
      queued.add(number)
      val asked = round
      worker.execute {
        var made: Bitmap? = null
        if (number in wanted && asked == round) {
          runCatching {
            renderer?.openPage(number)?.use { page ->
              val wide = width.coerceIn(1, 1800)
              val tall = (wide.toFloat() * page.height / page.width).toInt().coerceIn(1, 3600)
              made = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                it.prepareToDraw()
              }
            }
          }
        }
        screen.post {
          // A picture made before a resize is the wrong size.
          if (closed || asked != round) return@post
          queued.remove(number)
          made?.let {
            pictures[number] = it
            onReady()
          }
        }
      }
    }
  }

  fun clear() {
    round++
    queued.clear()
    pictures.clear()
  }

  fun close() {
    if (closed) return
    clear()
    closed = true
    wanted = emptySet()
    worker.execute { renderer?.close() }
    worker.shutdown()
  }
}
