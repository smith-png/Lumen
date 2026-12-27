package com.example.notes

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import java.io.File
import java.io.OutputStream
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

const val PEN = 0
const val MARKER = 1
const val ERASER = 2
const val TEXT = 3

// PDF view options, in menu order.
const val SINGLE = 0
const val SCROLL = 1
const val SPREAD = 2
const val BOOK = 3
const val ACROSS = 4
private const val GAP = 12f

private val highlight = Paint().apply { color = 0x66FFD54F }
private val match = Paint().apply { color = 0x553D8BFF }
private val writer = Executors.newSingleThreadExecutor()

/** A stroke with its saved form, built once so saving stays quick. */
private class Mark(val stroke: Stroke?, val json: String, val rects: List<RectF> = emptyList())

private fun brush(tool: Int, color: Int, size: Float) = Brush.createWithColorIntArgb(
  if (tool == MARKER) StockBrushes.marker() else StockBrushes.pressurePen(), color, size, 0.05f,
)

private fun mark(tool: Int, stroke: Stroke): Mark {
  val points = JSONArray()
  for (i in 0 until stroke.inputs.size) {
    val input = stroke.inputs.get(i)
    points.put(input.x.toDouble()).put(input.y.toDouble()).put(input.elapsedTimeMillis).put(input.pressure.toDouble())
  }
  val json = JSONObject().put("tool", tool).put("color", stroke.brush.colorIntArgb)
    .put("size", stroke.brush.size.toDouble()).put("points", points)
  return Mark(stroke, json.toString())
}

/** A text highlight: boxes in page points. */
private fun mark(rects: List<RectF>): Mark {
  val values = JSONArray()
  rects.forEach { values.put(it.left.toDouble()).put(it.top.toDouble()).put(it.right.toDouble()).put(it.bottom.toDouble()) }
  return Mark(null, JSONObject().put("tool", TEXT).put("rects", values).toString(), rects)
}

private fun read(json: JSONObject): Mark {
  if (json.getInt("tool") == TEXT) {
    val values = json.getJSONArray("rects")
    fun at(i: Int) = values.getDouble(i).toFloat()
    return mark((0 until values.length() step 4).map { RectF(at(it), at(it + 1), at(it + 2), at(it + 3)) })
  }
  val points = json.getJSONArray("points")
  val batch = MutableStrokeInputBatch()
  for (i in 0 until points.length() step 4) {
    batch.add(
      type = InputToolType.STYLUS,
      x = points.getDouble(i).toFloat(),
      y = points.getDouble(i + 1).toFloat(),
      elapsedTimeMillis = points.getLong(i + 2),
      pressure = points.getDouble(i + 3).toFloat(),
    )
  }
  val tool = json.getInt("tool")
  return Mark(Stroke(brush(tool, json.getInt("color"), json.getDouble("size").toFloat()), batch), json.toString())
}

/**
 * One handwritten note, or the marks on a PDF when [pdf] is given. The stylus draws and erases;
 * one finger scrolls (or highlights with the text tool) and two fingers zoom and move.
 */
@SuppressLint("ViewConstructor")
class HandView(
  context: Context,
  private var file: File,
  private val pdf: File?,
  private val onStatus: (String) -> Unit,
  private val onPage: (Int, Int) -> Unit,
) : FrameLayout(context) {
  var tool = PEN
  var color = 0xFF1A237E.toInt()
  var width2 = 2f
  var paper = 1
    set(value) {
      if (field == value) return
      field = value
      save()
      page.invalidate()
    }

  /** A canvas with no edges. Only for handwritten notes, not PDFs. */
  var endless = false
    set(value) {
      if (field == value) return
      field = value
      if (!value) zoom = zoom.coerceAtLeast(1f)
      save()
      place()
    }

  private val source = pdf?.let {
    runCatching { PdfRenderer(ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY)) }.getOrNull()
  }
  // The size of the first page sets the cell every page is fitted into.
  private var pageW = 595f
  private var pageH = 842f
  private val sizes = mutableMapOf<Int, Pair<Float, Float>>()
  private val pictures = object : LinkedHashMap<Int, Bitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>) = size > 8
  }
  private val viewMatrix = Matrix()
  private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
  private val invert = Paint().apply {
    // Flips lightness and keeps hue, so pen colours stay recognisable on a dark page.
    colorFilter = ColorMatrixColorFilter(
      floatArrayOf(
        0.333f, -0.667f, -0.667f, 0f, 255f,
        -0.667f, 0.333f, -0.667f, 0f, 255f,
        -0.667f, -0.667f, 0.333f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
      ),
    )
  }

  /** How PDF pages are laid out. Handwritten notes always use one page. */
  var viewMode = SINGLE
    set(value) {
      val next = if (pdf == null) SINGLE else value
      if (field == next) return
      field = next
      zoom = 1f
      pictures.clear()
      show(index)
    }
  /** Search matches by page, drawn in blue and never saved. */
  var found: Map<Int, List<RectF>> = emptyMap()
    set(value) {
      if (field == value) return
      field = value
      page.invalidate()
    }
  var dark = false
    set(value) {
      if (field == value) return
      field = value
      page.invalidate()
    }
  private var selectFrom: Point? = null
  private var pending: List<RectF> = emptyList()
  private var midX = 0f
  private var midY = 0f

  private val pages = mutableListOf<MutableList<Mark>>()
  private var index = 0
  private var broken = false
  // Each entry puts one change back.
  private val history = mutableListOf<() -> Unit>()
  private val pageOfStroke = mutableMapOf<InProgressStrokeId, Pair<Int, Int>>()

  private var pointer = -1
  private var stylus = false
  private var stroke: InProgressStrokeId? = null
  private var lastX = 0f
  private var lastY = 0f
  private var scrollX2 = 0f
  private var scroll = 0f
  private var zoom = 1f
  private var second = -1
  private var spread = 0f
  private val viewToPage = Matrix()
  private val renderer = CanvasStrokeRenderer.create()
  private val line = Paint().apply { color = 0xFFC9CED6.toInt(); strokeWidth = 0.7f }
  private val sheet = Paint().apply { color = Color.WHITE }

  private val page = object : View(context) {
    override fun onDraw(canvas: Canvas) {
      if (dark) canvas.saveLayer(null, invert)
      if (pdf == null) {
        canvas.save()
        canvas.concat(viewMatrix)
        val area = RectF(0f, 0f, pageW, pageH)
        if (endless) {
          area.set(0f, 0f, width.toFloat(), height.toFloat())
          val back = Matrix()
          viewMatrix.invert(back)
          back.mapRect(area)
        }
        canvas.drawRect(area, sheet)
        drawPaper(canvas, area)
        pages.getOrNull(index)?.forEach { drawMark(canvas, it, viewMatrix) }
        pending.forEach { canvas.drawRect(it, highlight) }
        canvas.restore()
      } else visible().forEach { drawPdfPage(canvas, it) }
      if (dark) canvas.restore()
    }
  }

  private fun drawPdfPage(canvas: Canvas, number: Int) {
    val picture = picture(number) ?: return
    val (w, h) = sizeOf(number)
    val matrix = pageMatrix(number)
    val area = RectF(0f, 0f, w, h)
    canvas.save()
    canvas.concat(matrix)
    canvas.drawBitmap(picture, null, area, picturePaint)
    pages.getOrNull(number)?.forEach { drawMark(canvas, it, matrix) }
    found[number]?.forEach { canvas.drawRect(it, match) }
    if (number == index) pending.forEach { canvas.drawRect(it, highlight) }
    canvas.restore()
  }

  private fun sizeOf(number: Int): Pair<Float, Float> {
    val pdfSource = source ?: return pageW to pageH
    return sizes.getOrPut(number) { pdfSource.openPage(number).use { it.width.toFloat() to it.height.toFloat() } }
  }

  /** Renders a page once and keeps the last few; zooming scales these pictures. */
  private fun picture(number: Int): Bitmap? {
    val pdfSource = source ?: return null
    return pictures[number] ?: pdfSource.openPage(number).use { opened ->
      val wide = (pageW * base() * 1.5f).toInt().coerceIn(1, 1800)
      val tall = (wide.toFloat() * opened.height / opened.width).toInt().coerceIn(1, 3600)
      Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(Color.WHITE)
        opened.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        pictures[number] = it
      }
    }
  }

  private fun twoUp() = viewMode == SPREAD || viewMode == BOOK

  /** Where a page's cell sits in the layout. A booklet leaves the space left of the cover empty. */
  private fun cell(number: Int): RectF {
    val slot = if (viewMode == BOOK) number + 1 else number
    val column = when {
      viewMode == ACROSS -> number
      twoUp() -> slot % 2
      else -> 0
    }
    val row = when {
      viewMode == SCROLL -> number
      twoUp() -> slot / 2
      else -> 0
    }
    val x = column * (pageW + GAP)
    val y = row * (pageH + GAP)
    return RectF(x, y, x + pageW, y + pageH)
  }

  private fun world(): Pair<Float, Float> {
    if (viewMode == SINGLE) return pageW to pageH
    val last = cell(pages.size - 1)
    return (if (twoUp()) pageW * 2 + GAP else last.right) to last.bottom
  }

  /** Screen pixels per page point at zoom 1. */
  private fun base(): Float = when {
    viewMode == ACROSS -> height / pageH
    twoUp() -> width / (pageW * 2 + GAP)
    else -> width / pageW
  }

  private fun pageMatrix(number: Int): Matrix {
    if (pdf == null) return Matrix(viewMatrix)
    val (w, h) = sizeOf(number)
    val fit = minOf(pageW / w, pageH / h)
    val spot = cell(number)
    return Matrix().apply {
      setScale(fit, fit)
      postTranslate(spot.left, spot.top)
      postConcat(viewMatrix)
    }
  }

  private fun onScreen(number: Int): RectF = RectF(cell(number)).also { viewMatrix.mapRect(it) }

  private fun visible(): List<Int> {
    if (width == 0) return emptyList()
    if (viewMode == SINGLE) return listOf(index)
    val screen = RectF(0f, 0f, width.toFloat(), height.toFloat())
    // Jump near the first page in view rather than testing every page.
    val scale = base() * zoom
    val near = when {
      viewMode == ACROSS -> (scrollX2 / scale / (pageW + GAP)).toInt()
      twoUp() -> (scroll / scale / (pageH + GAP)).toInt() * 2
      else -> (scroll / scale / (pageH + GAP)).toInt()
    }
    return ((near - 2).coerceAtLeast(0)..(near + 12).coerceAtMost(pages.size - 1))
      .filter { RectF.intersects(screen, onScreen(it)) }
  }

  /** Points the pen at one page. */
  private fun target(number: Int) {
    index = number
    pageMatrix(number).invert(viewToPage)
  }

  /** Scrolls to a page and makes it the current one. */
  private fun show(number: Int) {
    index = number
    if (width == 0) return
    val scale = base() * zoom
    val spot = if (viewMode == SINGLE) RectF() else cell(number)
    scrollX2 = spot.left * scale
    scroll = spot.top * scale
    place()
    index = number
    target(number)
    onPage(index + 1, pages.size)
  }

  private fun drawPaper(canvas: Canvas, area: RectF) {
    // Paper: 0 blank, 1 ruled, 2 grid, 3 dots.
    if (paper == 0) return
    fun first(edge: Float) = kotlin.math.floor(edge / 24f) * 24f
    val left = if (endless) first(area.left) else 24f
    var y = if (endless) first(area.top) else 48f
    while (y < area.bottom) {
      if (paper != 3) canvas.drawLine(area.left, y, area.right, y, line)
      var x = left
      while (paper == 3 && x < area.right) {
        canvas.drawCircle(x, y, 0.9f, line)
        x += 24f
      }
      y += 24f
    }
    var x = left
    while (paper == 2 && x < area.right) {
      canvas.drawLine(x, area.top, x, area.bottom, line)
      x += 24f
    }
  }

  private fun drawMark(canvas: Canvas, mark: Mark, transform: Matrix) {
    mark.rects.forEach { canvas.drawRect(it, highlight) }
    mark.stroke?.let { renderer.draw(canvas, it, transform) }
  }

  override fun onDetachedFromWindow() {
    super.onDetachedFromWindow()
    pictures.clear()
    source?.close()
  }

  /** Writes a copy of the PDF with the marks drawn on it. Pages are saved as pictures. */
  fun export(out: OutputStream, done: (Boolean) -> Unit) {
    val original = pdf ?: return
    val marks = pages.map { it.toList() }
    writer.execute {
      val ok = runCatching {
        PdfRenderer(ParcelFileDescriptor.open(original, ParcelFileDescriptor.MODE_READ_ONLY)).use { from ->
          val result = PdfDocument()
          for (number in 0 until from.pageCount) {
            from.openPage(number).use { one ->
              val picture = Bitmap.createBitmap(one.width * 2, one.height * 2, Bitmap.Config.ARGB_8888)
              picture.eraseColor(Color.WHITE)
              one.render(picture, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
              val canvas = Canvas(picture)
              canvas.scale(2f, 2f)
              val twice = Matrix().apply { setScale(2f, 2f) }
              marks.getOrNull(number)?.forEach { drawMark(canvas, it, twice) }
              val target = result.startPage(PdfDocument.PageInfo.Builder(one.width, one.height, number + 1).create())
              target.canvas.drawBitmap(picture, null, RectF(0f, 0f, one.width.toFloat(), one.height.toFloat()), null)
              result.finishPage(target)
              picture.recycle()
            }
          }
          out.use { result.writeTo(it) }
          result.close()
        }
      }.isSuccess
      post { done(ok) }
    }
  }

  private val wet = InProgressStrokesView(context)

  init {
    load()
    source?.takeIf { it.pageCount > 0 }?.openPage(0)?.use {
      pageW = it.width.toFloat()
      pageH = it.height.toFloat()
    }
    addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    addView(wet, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    wet.addFinishedStrokesListener(object : InProgressStrokesFinishedListener {
      override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
        strokes.forEach { (id, done) ->
          val (number, used) = pageOfStroke.remove(id) ?: (index to PEN)
          val list = pages[number]
          val added = mark(used, done)
          list.add(added)
          history.add { list.remove(added) }
        }
        wet.removeFinishedStrokes(strokes.keys)
        save()
        page.invalidate()
      }
    })
    wet.eagerInit()
    post { onPage(index + 1, pages.size) }
  }

  private fun load() {
    runCatching {
      val text = if (file.exists()) file.readText() else ""
      if (text.isNotBlank()) {
        val json = JSONObject(text)
        paper = json.optInt("paper", 1)
        endless = json.optBoolean("endless")
        val saved = json.getJSONArray("pages")
        for (p in 0 until saved.length()) {
          val marks = saved.getJSONArray(p)
          pages.add(MutableList(marks.length()) { read(marks.getJSONObject(it)) })
        }
      }
    }.onFailure { broken = true }
    if (pages.isEmpty()) pages.add(mutableListOf())
    while (source != null && pages.size < source.pageCount) pages.add(mutableListOf())
  }

  /** A file that failed to load is left untouched. */
  private fun save() {
    if (broken || pages.isEmpty()) return
    val text = pages.joinToString(",", "{\"paper\":$paper,\"endless\":$endless,\"pages\":[", "]}") { marks ->
      marks.joinToString(",", "[", "]") { it.json }
    }
    writer.execute { NoteStore.write(file, text) }
  }

  /** Renames the file after any pending save; returns the new name, or null if it failed. */
  fun rename(name: String): String? {
    val clean = NoteStore.clean(name)
    if (broken || clean.isEmpty()) return null
    if (clean == file.nameWithoutExtension) return clean
    val target = NoteStore.free(File(file.parentFile, "$clean.$INK"))
    writer.submit {}.get()
    if (file.exists() && !file.renameTo(target)) return null
    file = target
    save()
    return target.nameWithoutExtension
  }

  /** Deletes the note for good and stops further saves. */
  fun delete() {
    broken = true
    writer.submit { file.delete() }.get()
  }

  fun undo() {
    history.removeLastOrNull()?.invoke()
    save()
    page.invalidate()
  }

  /** Moves [by] pages or rows; going past the last page of a handwritten note adds one. */
  fun turn(by: Int) {
    if (stroke != null) return
    val last = if (source != null) source.pageCount - 1 else pages.size
    val next = (index + by * if (twoUp()) 2 else 1).coerceIn(0, last)
    if (next == pages.size) {
      if (pages.last().isEmpty()) return
      pages.add(mutableListOf())
      save()
    }
    show(next)
  }

  fun go(number: Int) {
    if (stroke == null) show(number.coerceIn(0, pages.size - 1))
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    pictures.clear()
    show(index)
  }

  private fun place() {
    if (width == 0) return
    val scale = base() * zoom
    val (worldW, worldH) = world()
    if (!endless) {
      scrollX2 = scrollX2.coerceIn(0f, (worldW * scale - width).coerceAtLeast(0f))
      scroll = scroll.coerceIn(0f, (worldH * scale - height).coerceAtLeast(0f))
    }
    viewMatrix.setScale(scale, scale)
    viewMatrix.postTranslate(-scrollX2, -scroll)
    // While scrolling a PDF, the current page is the visible one nearest the middle.
    if (pdf != null && viewMode != SINGLE && !stylus) {
      val near = visible().minByOrNull {
        val spot = onScreen(it)
        kotlin.math.hypot(spot.centerX() - width / 2f, spot.centerY() - height / 2f)
      }
      if (near != null && near != index) {
        index = near
        onPage(index + 1, pages.size)
      }
    }
    pageMatrix(index).invert(viewToPage)
    page.invalidate()
  }

  private fun erase(x: Float, y: Float) {
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    val list = pages[index]
    val hit = list.filter { mark ->
      val drawn = mark.stroke ?: return@filter mark.rects.any { it.contains(point[0], point[1]) }
      val inputs = drawn.inputs
      val reach = 7f + drawn.brush.size / 2
      var last = inputs.get(0)
      (0 until inputs.size).any { i ->
        val next = inputs.get(i)
        // Distance to the line between two samples, so fast straight strokes can be hit.
        val dx = next.x - last.x
        val dy = next.y - last.y
        val length = dx * dx + dy * dy
        val t = if (length == 0f) 0f else (((point[0] - last.x) * dx + (point[1] - last.y) * dy) / length).coerceIn(0f, 1f)
        val ex = last.x + t * dx - point[0]
        val ey = last.y + t * dy - point[1]
        last = next
        ex * ex + ey * ey <= reach * reach
      }
    }
    if (hit.isEmpty()) return
    val before = list.toList()
    list.removeAll(hit)
    history.add {
      list.clear()
      list.addAll(before)
    }
    save()
    page.invalidate()
  }

  override fun onInterceptTouchEvent(ev: MotionEvent) = true

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    val at = event.actionIndex
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
        val type = event.getToolType(at)
        val pen = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
        // The stylus takes over from a resting hand that started a scroll.
        if (pen && !stylus) release()
        // A second finger turns a scroll into a pinch.
        if (!pen && !stylus && pointer != -1 && second == -1) {
          second = event.getPointerId(at)
          spread = distance(event)
          middle(event).let { (x, y) ->
            midX = x
            midY = y
          }
          selectFrom = null
          pending = emptyList()
          page.invalidate()
        }
        if (pointer == -1) {
          // Marking goes to whichever page is under the pen or highlighting finger.
          if (pdf != null && (pen || tool == TEXT)) {
            val hit = visible().firstOrNull { onScreen(it).contains(event.getX(at), event.getY(at)) }
              ?: return true
            target(hit)
            onPage(index + 1, pages.size)
          }
          pointer = event.getPointerId(at)
          stylus = pen
          lastX = event.getX(at)
          lastY = event.getY(at)
          if (tool == TEXT && type != MotionEvent.TOOL_TYPE_ERASER && second == -1) {
            selectFrom = pagePoint(event.getX(at), event.getY(at))
          } else if (pen) {
            requestUnbufferedDispatch(event)
            if (tool == ERASER || type == MotionEvent.TOOL_TYPE_ERASER) erase(event.getX(at), event.getY(at))
            else {
              val id = wet.startStroke(event, pointer, brush(tool, color, width2), viewToPage)
              stroke = id
              pageOfStroke[id] = index to tool
            }
          }
        }
      }

      MotionEvent.ACTION_MOVE -> {
        val moving = event.findPointerIndex(pointer)
        if (second != -1) pinch(event)
        else if (moving >= 0) {
          val current = stroke
          if (current != null) wet.addToStroke(event, pointer, current)
          else if (selectFrom != null) select(event.getX(moving), event.getY(moving))
          else if (stylus) erase(event.getX(moving), event.getY(moving))
          else {
            scrollX2 += lastX - event.getX(moving)
            lastX = event.getX(moving)
            scroll += lastY - event.getY(moving)
            lastY = event.getY(moving)
            place()
          }
        }
      }

      MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
        if (event.getPointerId(at) == pointer || event.getPointerId(at) == second) {
          val current = stroke
          if (current != null) {
            if (event.flags and MotionEvent.FLAG_CANCELED != 0) cancel(event)
            else wet.finishStroke(event, pointer, current)
          }
          if (selectFrom != null && event.flags and MotionEvent.FLAG_CANCELED == 0) keepHighlight()
          release()
        }
      }

      MotionEvent.ACTION_CANCEL -> {
        cancel(event)
        release()
      }
    }
    return true
  }

  private fun pagePoint(x: Float, y: Float): Point {
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    return Point(point[0].toInt(), point[1].toInt())
  }

  private fun select(x: Float, y: Float) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      pending = textBoxes(x, y)
      page.invalidate()
    }
  }

  @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
  private fun textBoxes(x: Float, y: Float): List<RectF> {
    val from = selectFrom ?: return emptyList()
    return runCatching {
      source?.openPage(index)?.use { open ->
        open.selectContent(SelectionBoundary(from), SelectionBoundary(pagePoint(x, y)))
          ?.selectedTextContents?.flatMap { it.bounds }?.map { RectF(it) }
      }
    }.getOrNull().orEmpty()
  }

  private fun keepHighlight() {
    if (pending.isEmpty()) {
      onStatus("No text there. Use the highlighter on scanned pages.")
      return
    }
    val list = pages[index]
    val added = mark(pending)
    list.add(added)
    history.add { list.remove(added) }
    save()
  }

  private fun middle(event: MotionEvent): Pair<Float, Float> {
    val a = event.findPointerIndex(pointer)
    val b = event.findPointerIndex(second)
    if (a < 0 || b < 0) return midX to midY
    return (event.getX(a) + event.getX(b)) / 2 to (event.getY(a) + event.getY(b)) / 2
  }

  private fun distance(event: MotionEvent): Float {
    val a = event.findPointerIndex(pointer)
    val b = event.findPointerIndex(second)
    if (a < 0 || b < 0) return 0f
    return kotlin.math.hypot(event.getX(a) - event.getX(b), event.getY(a) - event.getY(b))
  }

  /** Zooms up to 4x (down to 0.25x on an infinite canvas), holding the page point between the fingers still. */
  private fun pinch(event: MotionEvent) {
    val now = distance(event)
    if (now <= 0f || spread <= 0f) return
    val (x, y) = middle(event)
    val next = (zoom * now / spread).coerceIn(if (endless) 0.25f else 1f, 4f)
    val ratio = next / zoom
    scrollX2 = (scrollX2 + midX) * ratio - x
    scroll = (scroll + midY) * ratio - y
    midX = x
    midY = y
    zoom = next
    spread = now
    place()
  }

  private fun cancel(event: MotionEvent) {
    stroke?.let {
      wet.cancelStroke(it, event)
      pageOfStroke.remove(it)
    }
  }

  private fun release() {
    pointer = -1
    second = -1
    stylus = false
    stroke = null
    selectFrom = null
    pending = emptyList()
    page.invalidate()
  }
}
