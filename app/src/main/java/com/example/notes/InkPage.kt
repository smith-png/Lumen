package com.example.notes

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke

/**
 * One PDF page with stylus writing and text-snapping highlights (Batch 0 test).
 * Everything is stored in page coordinates, so marks stay put after rotation.
 * Only the stylus writes; a finger or the stylus can highlight.
 */
@SuppressLint("ViewConstructor")
class InkPageLayout(context: Context, private val onStatus: (String) -> Unit) : FrameLayout(context) {

  var highlightMode = false

  private var page: PdfRenderer.Page? = null
  private var pageIndex = 0
  private var bitmap: Bitmap? = null
  private val pageToView = Matrix()
  private val viewToPage = Matrix()

  private val strokes = mutableMapOf<Int, MutableList<Stroke>>()
  private val highlights = mutableMapOf<Int, MutableList<RectF>>()
  private val pageOfStroke = mutableMapOf<InProgressStrokeId, Int>()

  private var activePointer = NONE
  private var activeIsStylus = false
  private var activeStroke: InProgressStrokeId? = null
  private var selectStart: Point? = null
  private var pending: List<RectF> = emptyList()
  private var pendingText = ""

  private val renderer = CanvasStrokeRenderer.create()
  private val highlightPaint = Paint().apply { color = 0x66FFD54F }

  private val pageView = object : View(context) {
    override fun onDraw(canvas: Canvas) {
      val image = bitmap ?: return
      val current = page ?: return
      canvas.save()
      canvas.concat(pageToView)
      canvas.drawBitmap(image, null, RectF(0f, 0f, current.width.toFloat(), current.height.toFloat()), null)
      highlights[pageIndex]?.forEach { canvas.drawRect(it, highlightPaint) }
      pending.forEach { canvas.drawRect(it, highlightPaint) }
      strokes[pageIndex]?.forEach { renderer.draw(canvas, it, pageToView) }
      canvas.restore()
    }
  }

  private val wetInk = InProgressStrokesView(context)

  init {
    addView(pageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    addView(wetInk, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    wetInk.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
      override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
        strokes.forEach { (id, stroke) ->
          val target = pageOfStroke.remove(id) ?: pageIndex
          this@InkPageLayout.strokes.getOrPut(target) { mutableListOf() }.add(stroke)
        }
        wetInk.removeFinishedStrokes(strokes.keys)
        pageView.invalidate()
      }
    })
    wetInk.eagerInit()
  }

  /** The caller owns [newPage] and closes it after calling this with another page or null. */
  fun showPage(newPage: PdfRenderer.Page?, index: Int) {
    cancelActive(null)
    page = newPage
    pageIndex = index
    bitmap = null
    layoutPage()
  }

  fun undo() {
    // Highlight mode removes the last highlighted line; pen mode removes the last stroke.
    val list: MutableList<*>? = if (highlightMode) highlights[pageIndex] else strokes[pageIndex]
    list?.removeLastOrNull()
    pageView.invalidate()
  }

  fun clearDocument() {
    cancelActive(null)
    strokes.clear()
    highlights.clear()
    pageOfStroke.clear()
    pageView.invalidate()
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    cancelActive(null)
    layoutPage()
  }

  private fun layoutPage() {
    val current = page
    if (current == null || width == 0 || height == 0) {
      pageView.invalidate()
      return
    }
    val scale = minOf(width.toFloat() / current.width, height.toFloat() / current.height)
    val bitmapWidth = (current.width * scale).toInt().coerceAtLeast(1)
    val bitmapHeight = (current.height * scale).toInt().coerceAtLeast(1)
    bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888).also {
      it.eraseColor(Color.WHITE)
      current.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
    }
    pageToView.setScale(scale, scale)
    pageToView.postTranslate((width - current.width * scale) / 2f, (height - current.height * scale) / 2f)
    pageToView.invert(viewToPage)
    pageView.invalidate()
  }

  override fun onInterceptTouchEvent(ev: MotionEvent) = true

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    val index = event.actionIndex
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
        val stylus = event.getToolType(index) == MotionEvent.TOOL_TYPE_STYLUS
        val finger = highlightMode && event.getToolType(index) == MotionEvent.TOOL_TYPE_FINGER
        // The stylus takes over from a resting hand that started a finger highlight.
        if (stylus && activePointer != NONE && !activeIsStylus) cancelActive(event)
        if ((stylus || finger) && activePointer == NONE && page != null) {
          activeIsStylus = stylus
          requestUnbufferedDispatch(event)
          activePointer = event.getPointerId(index)
          if (highlightMode) startHighlight(event, index) else startStroke(event)
        }
      }

      MotionEvent.ACTION_MOVE -> {
        val moving = event.findPointerIndex(activePointer)
        if (moving >= 0) {
          val stroke = activeStroke
          if (stroke != null) wetInk.addToStroke(event, activePointer, stroke)
          else if (selectStart != null) updateHighlight(event, moving)
        }
      }

      MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
        if (event.getPointerId(index) == activePointer) {
          if (event.flags and MotionEvent.FLAG_CANCELED != 0) cancelActive(event) else finish(event, index)
        }
      }

      MotionEvent.ACTION_CANCEL -> cancelActive(event)
    }
    // Always claim the gesture, so a stylus arriving after a resting palm is still delivered.
    return true
  }

  private fun startStroke(event: MotionEvent) {
    // Size and epsilon are in page points (1/72 inch).
    val brush = Brush.createWithColorIntArgb(StockBrushes.pressurePen(), 0xFF1A237E.toInt(), 2f, 0.05f)
    val id = wetInk.startStroke(event, activePointer, brush, viewToPage)
    activeStroke = id
    pageOfStroke[id] = pageIndex
  }

  private fun startHighlight(event: MotionEvent, index: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      onStatus("This highlight test needs Android 15 or newer")
      return
    }
    selectStart = pagePoint(event, index)
  }

  private fun updateHighlight(event: MotionEvent, index: Int) {
    val start = selectStart ?: return
    val current = page ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      select(current, start, pagePoint(event, index))
      pageView.invalidate()
    }
  }

  @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
  private fun select(current: PdfRenderer.Page, start: Point, stop: Point) {
    val contents = runCatching {
      current.selectContent(SelectionBoundary(start), SelectionBoundary(stop))?.selectedTextContents
    }.getOrNull().orEmpty()
    pending = contents.flatMap { it.bounds }.map { RectF(it) }
    pendingText = contents.joinToString(" ") { it.text }
  }

  private fun pagePoint(event: MotionEvent, index: Int): Point {
    val point = floatArrayOf(event.getX(index), event.getY(index))
    viewToPage.mapPoints(point)
    return Point(point[0].toInt(), point[1].toInt())
  }

  private fun finish(event: MotionEvent, index: Int) {
    val stroke = activeStroke
    if (stroke != null) {
      wetInk.finishStroke(event, activePointer, stroke)
    } else if (selectStart != null) {
      updateHighlight(event, index)
      if (pending.isEmpty()) {
        onStatus("No text found there. A scanned page has no text to snap to.")
      } else {
        highlights.getOrPut(pageIndex) { mutableListOf() }.addAll(pending)
        onStatus("Highlighted: ${pendingText.take(80)}")
      }
    }
    reset()
  }

  private fun cancelActive(event: MotionEvent?) {
    activeStroke?.let {
      wetInk.cancelStroke(it, event)
      pageOfStroke.remove(it)
    }
    reset()
  }

  private fun reset() {
    activePointer = NONE
    activeStroke = null
    selectStart = null
    pending = emptyList()
    pendingText = ""
    pageView.invalidate()
  }

  private companion object {
    const val NONE = -1
  }
}
