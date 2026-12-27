package com.example.notes

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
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
const val STICKY = 4
const val LASSO = 5
const val TEXTBOX = 6
private const val IMAGE = 7
private const val PAD = 100f
private const val PIN = 18f
private const val CARD = 162f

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

/**
 * A note pinned to a spot on a page, with typed text and handwriting. [open] shows it on the page.
 * A [plain] one is a text box: no background and always shown, at [scale] size.
 */
data class Sticky(
  val id: String,
  val x: Float,
  val y: Float,
  val text: String = "",
  val open: Boolean = false,
  val lines: List<List<Float>> = emptyList(),
  val plain: Boolean = false,
  val scale: Float = 1f,
)

/** A picture placed on a page, kept inside the note file so backup and rename carry it. */
private class Picture(val box: RectF, val data: String) {
  val bitmap: Bitmap? by lazy {
    runCatching {
      val bytes = Base64.decode(data, Base64.NO_WRAP)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
  }
}

private fun textHeight(sticky: Sticky) = if (sticky.text.isBlank()) 0f else stickyLayout(sticky.text).height.toFloat()

private val pinFill = Paint().apply { color = 0xFFFFE082.toInt() }
private val pinLine = Paint().apply { color = 0xFF8D6E00.toInt(); strokeWidth = 1f }
private val pinText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt(); textSize = 10f }

private fun stickyLayout(text: String): StaticLayout {
  val shown = labels(text)
  return StaticLayout.Builder.obtain(shown, 0, shown.length, pinText, (CARD - 12f).toInt()).build()
}

/** A stroke with its saved form, built once so saving stays quick. */
private class Mark(
  val stroke: Stroke?,
  val json: String,
  val rects: List<RectF> = emptyList(),
  val sticky: Sticky? = null,
  val picture: Picture? = null,
) {
  /** x, y pairs used to decide what a lasso caught and how big the selection is. */
  fun points(): List<Float> = when {
    stroke != null -> (0 until stroke.inputs.size).flatMap { stroke.inputs.get(it).let { at -> listOf(at.x, at.y) } }
    picture != null -> listOf(picture.box.centerX(), picture.box.centerY())
    sticky != null -> listOf(sticky.x + PIN / 2, sticky.y + PIN / 2)
    else -> rects.flatMap { listOf(it.centerX(), it.centerY()) }
  }

  fun bounds(): RectF {
    if (picture != null) return RectF(picture.box)
    if (sticky != null) {
      if (sticky.plain) {
        return RectF(sticky.x, sticky.y, sticky.x + CARD * sticky.scale, sticky.y + textHeight(sticky) * sticky.scale)
      }
      val tall = textHeight(sticky) + (if (sticky.lines.isEmpty()) 0f else PAD) + 12f
      return if (sticky.open) RectF(sticky.x, sticky.y, sticky.x + CARD, sticky.y + tall)
      else RectF(sticky.x, sticky.y, sticky.x + PIN, sticky.y + PIN)
    }
    if (stroke == null) return RectF(rects.first()).also { all -> rects.forEach { all.union(it) } }
    val points = points()
    val all = RectF(points[0], points[1], points[0], points[1])
    for (i in 0 until points.size step 2) {
      all.left = minOf(all.left, points[i])
      all.right = maxOf(all.right, points[i])
      all.top = minOf(all.top, points[i + 1])
      all.bottom = maxOf(all.bottom, points[i + 1])
    }
    return all
  }
}

private fun mark(sticky: Sticky): Mark {
  val json = JSONObject().put("tool", STICKY).put("id", sticky.id).put("x", sticky.x.toDouble())
    .put("y", sticky.y.toDouble()).put("text", sticky.text).put("open", sticky.open)
    .put("plain", sticky.plain).put("scale", sticky.scale.toDouble())
    .put("lines", JSONArray().also { all ->
      sticky.lines.forEach { line -> all.put(JSONArray().also { one -> line.forEach { one.put(it.toDouble()) } }) }
    })
  return Mark(null, json.toString(), sticky = sticky)
}

private fun mark(picture: Picture): Mark {
  val box = picture.box
  val json = JSONObject().put("tool", IMAGE).put("x", box.left.toDouble()).put("y", box.top.toDouble())
    .put("w", box.width().toDouble()).put("h", box.height().toDouble()).put("data", picture.data)
  return Mark(null, json.toString(), picture = picture)
}

/** Pictures are drawn first, so writing sits on top of them. */
private fun ordered(marks: List<Mark>) = marks.sortedBy { it.picture == null }

/** A copy moved by dx, dy after scaling about cx, cy, and optionally recoloured. */
private fun changed(old: Mark, dx: Float, dy: Float, scale: Float, cx: Float, cy: Float, color: Int?): Mark {
  fun x(value: Float) = cx + (value - cx) * scale + dx
  fun y(value: Float) = cy + (value - cy) * scale + dy
  old.sticky?.let {
    return mark(it.copy(x = x(it.x), y = y(it.y), scale = if (it.plain) it.scale * scale else it.scale))
  }
  old.picture?.let {
    return mark(Picture(RectF(x(it.box.left), y(it.box.top), x(it.box.right), y(it.box.bottom)), it.data))
  }
  if (old.stroke == null) return mark(old.rects.map { RectF(x(it.left), y(it.top), x(it.right), y(it.bottom)) })
  val json = JSONObject(old.json)
  val points = json.getJSONArray("points")
  for (i in 0 until points.length() step 4) {
    points.put(i, x(points.getDouble(i).toFloat()).toDouble())
    points.put(i + 1, y(points.getDouble(i + 1).toFloat()).toDouble())
  }
  json.put("size", json.getDouble("size") * scale)
  // A recoloured highlighter stays see-through.
  if (color != null) json.put("color", (json.getInt("color") and 0xFF000000.toInt()) or (color and 0x00FFFFFF))
  return read(json)
}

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

/** The same stroke as a neat line or shape, or unchanged if it was not close to one. */
private fun snapped(old: Mark): Mark {
  val shape = Shapes.fit(old.points()) ?: return old
  val json = JSONObject(old.json)
  val from = json.getJSONArray("points")
  val count = from.length() / 4
  val pressure = (0 until count).map { from.getDouble(it * 4 + 3) }.average()
  val last = shape.size / 2 - 1
  val time = from.getLong((count - 1) * 4 + 2).coerceAtLeast(last.toLong())
  val points = JSONArray()
  for (i in 0..last) {
    points.put(shape[i * 2].toDouble()).put(shape[i * 2 + 1].toDouble()).put(time * i / last).put(pressure)
  }
  return read(json.put("points", points))
}

private fun read(json: JSONObject): Mark {
  if (json.getInt("tool") == STICKY) {
    return mark(Sticky(
      json.getString("id"), json.getDouble("x").toFloat(), json.getDouble("y").toFloat(),
      json.optString("text"), json.optBoolean("open"),
      json.optJSONArray("lines")?.let { all ->
        (0 until all.length()).map { i -> all.getJSONArray(i).let { one -> (0 until one.length()).map { one.getDouble(it).toFloat() } } }
      }.orEmpty(),
      json.optBoolean("plain"), json.optDouble("scale", 1.0).toFloat(),
    ))
  }
  if (json.getInt("tool") == IMAGE) {
    val x = json.getDouble("x").toFloat()
    val y = json.getDouble("y").toFloat()
    val box = RectF(x, y, x + json.getDouble("w").toFloat(), y + json.getDouble("h").toFloat())
    return mark(Picture(box, json.getString("data")))
  }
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
    set(value) {
      if (field == value) return
      field = value
      deselect()
    }
  var onSticky: (Sticky) -> Unit = {}
  var onSelected: (Boolean) -> Unit = {}

  private var selected: List<Mark> = emptyList()
  private val loop = mutableListOf<Float>()
  private var looping = false
  private var dragging = false
  private var dragX = 0f
  private var dragY = 0f
  private var erasing = false
  private var downX = 0f
  private var downY = 0f
  private var moved = false
  private var restX = 0f
  private var restY = 0f
  private var restSince = 0L
  private val snap = mutableSetOf<InProgressStrokeId>()
  private val dashes = Paint().apply {
    style = Paint.Style.STROKE
    color = 0xFF3D8BFF.toInt()
    strokeWidth = 1f
    pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
  }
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
      deselect()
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
        ordered(pages.getOrNull(index).orEmpty()).forEach { drawEditable(canvas, it, viewMatrix) }
        drawSelection(canvas)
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
    ordered(pages.getOrNull(number).orEmpty()).forEach { drawEditable(canvas, it, matrix) }
    if (number == index) drawSelection(canvas)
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
    mark.picture?.let { picture -> picture.bitmap?.let { canvas.drawBitmap(it, null, picture.box, picturePaint) } }
    mark.sticky?.let { note ->
      val box = mark.bounds()
      if (note.plain) {
        canvas.save()
        canvas.translate(box.left, box.top)
        canvas.scale(note.scale, note.scale)
        stickyLayout(note.text).draw(canvas)
        canvas.restore()
        return@let
      }
      canvas.drawRect(box, pinFill)
      if (note.open) {
        canvas.save()
        canvas.translate(box.left + 6f, box.top + 6f)
        if (note.text.isNotBlank()) stickyLayout(note.text).draw(canvas)
        canvas.translate(0f, textHeight(note))
        note.lines.forEach { line ->
          for (i in 2 until line.size step 2) canvas.drawLine(line[i - 2], line[i - 1], line[i], line[i + 1], pinLine)
        }
        canvas.restore()
      } else for (row in 1..3) {
        canvas.drawLine(box.left + 4f, box.top + row * 4.5f, box.right - 4f, box.top + row * 4.5f, pinLine)
      }
    }
  }

  /** Draws a mark, shifted while it is being dragged. */
  private fun drawEditable(canvas: Canvas, mark: Mark, transform: Matrix) {
    if (!dragging || mark !in selected) return drawMark(canvas, mark, transform)
    canvas.save()
    canvas.translate(dragX, dragY)
    drawMark(canvas, mark, Matrix(transform).apply { preTranslate(dragX, dragY) })
    canvas.restore()
  }

  private fun selection(): RectF? {
    val first = selected.firstOrNull() ?: return null
    return first.bounds().also { all -> selected.forEach { all.union(it.bounds()) } }.apply { inset(-6f, -6f) }
  }

  private fun drawSelection(canvas: Canvas) {
    for (i in 2 until loop.size step 2) canvas.drawLine(loop[i - 2], loop[i - 1], loop[i], loop[i + 1], dashes)
    selection()?.let {
      if (dragging) it.offset(dragX, dragY)
      canvas.drawRect(it, dashes)
    }
  }

  fun deselect() {
    loop.clear()
    looping = false
    dragging = false
    if (selected.isNotEmpty()) {
      selected = emptyList()
      onSelected(false)
    }
    invalidate()
    page.invalidate()
  }

  /** Replaces the selected marks as one undoable step. */
  private fun replaceSelected(change: (Mark) -> Mark?) {
    val list = pages[index]
    val before = list.toList()
    val next = mutableListOf<Mark>()
    for (i in list.indices) {
      val old = list[i]
      if (old !in selected) continue
      val new = change(old)
      if (new != null) next.add(new)
    }
    val rest = before.filter { it !in selected }
    list.clear()
    list.addAll(rest + next)
    history.add {
      list.clear()
      list.addAll(before)
    }
    selected = next
    onSelected(next.isNotEmpty())
    save()
    page.invalidate()
  }

  fun deleteSelected() = replaceSelected { null }

  fun recolorSelected(color: Int) = replaceSelected {
    if (it.stroke == null) it else changed(it, 0f, 0f, 1f, 0f, 0f, color)
  }

  fun resizeSelected(scale: Float) {
    val box = selection() ?: return
    replaceSelected { changed(it, 0f, 0f, scale, box.centerX(), box.centerY(), null) }
  }

  /** Adds a sticky note holding [text] in the middle of the screen. */
  fun stickyHere(text: String) {
    target(index)
    val point = floatArrayOf(width / 2f, height / 2f)
    viewToPage.mapPoints(point)
    var x = point[0]
    var y = point[1]
    if (!endless) {
      val (w, h) = if (pdf == null) pageW to pageH else sizeOf(index)
      x = x.coerceIn(0f, w - PIN)
      y = y.coerceIn(0f, h - PIN)
    }
    keep(Sticky(java.util.UUID.randomUUID().toString().take(8), x, y, text))
  }

  /** Places a picture in the middle of the screen and selects it. */
  fun addImage(data: String, width: Int, height: Int) {
    if (width <= 0 || height <= 0) return
    target(index)
    val point = floatArrayOf(this.width / 2f, this.height / 2f)
    viewToPage.mapPoints(point)
    var wide = pageW * 0.6f
    var tall = wide * height / width
    if (tall > pageH * 0.6f) {
      tall = pageH * 0.6f
      wide = tall * width / height
    }
    var left = point[0] - wide / 2
    var top = point[1] - tall / 2
    if (!endless) {
      val (w, h) = if (pdf == null) pageW to pageH else sizeOf(index)
      left = left.coerceIn(0f, (w - wide).coerceAtLeast(0f))
      top = top.coerceIn(0f, (h - tall).coerceAtLeast(0f))
    }
    tool = LASSO
    val list = pages[index]
    val added = mark(Picture(RectF(left, top, left + wide, top + tall), data))
    list.add(added)
    history.add { list.remove(added) }
    selected = listOf(added)
    onSelected(true)
    save()
    page.invalidate()
  }

  /** Adds a sticky note to the current page, or replaces the one with the same id. */
  fun keep(sticky: Sticky) {
    val list = pages.firstOrNull { marks -> marks.any { it.sticky?.id == sticky.id } } ?: pages[index]
    val before = list.toList()
    val at = list.indexOfFirst { it.sticky?.id == sticky.id }
    if (at < 0) list.add(mark(sticky)) else list[at] = mark(sticky)
    history.add {
      list.clear()
      list.addAll(before)
    }
    save()
    page.invalidate()
  }

  fun remove(sticky: Sticky) {
    val list = pages.firstOrNull { marks -> marks.any { it.sticky?.id == sticky.id } } ?: return
    val before = list.toList()
    list.removeAll { it.sticky?.id == sticky.id }
    history.add {
      list.clear()
      list.addAll(before)
    }
    save()
    page.invalidate()
  }

  /** Goes to the page holding a sticky note and opens it. */
  fun reveal(id: String) {
    val number = pages.indexOfFirst { marks -> marks.any { it.sticky?.id == id } }
    if (number < 0) return onStatus("That sticky note is no longer here.")
    index = number
    val found = pages[number].first { it.sticky?.id == id }.sticky ?: return
    post {
      show(number)
      onSticky(found)
    }
  }

  private fun stickyAt(x: Float, y: Float): Sticky? {
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    return pages[index].lastOrNull { it.sticky != null && it.bounds().contains(point[0], point[1]) }?.sticky
  }

  /** A tap opens the sticky note there, or starts one when the sticky tool is chosen. */
  private fun tap(x: Float, y: Float) {
    if (pdf != null) {
      val hit = visible().firstOrNull { onScreen(it).contains(x, y) } ?: return
      target(hit)
      onPage(index + 1, pages.size)
    }
    val existing = stickyAt(x, y)
    if (existing != null) return onSticky(existing)
    if (tool != STICKY && tool != TEXTBOX) return
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    if (pdf == null && !endless && !RectF(0f, 0f, pageW, pageH).contains(point[0], point[1])) return
    val id = java.util.UUID.randomUUID().toString().take(8)
    onSticky(Sticky(id, point[0], point[1], plain = tool == TEXTBOX))
  }

  private fun startLasso(x: Float, y: Float) {
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    if (selection()?.contains(point[0], point[1]) == true) {
      dragging = true
      dragX = 0f
      dragY = 0f
      downX = point[0]
      downY = point[1]
    } else {
      deselect()
      looping = true
      loop.add(point[0])
      loop.add(point[1])
    }
  }

  private fun moveLasso(x: Float, y: Float) {
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    if (dragging) {
      dragX = point[0] - downX
      dragY = point[1] - downY
    } else {
      loop.add(point[0])
      loop.add(point[1])
    }
    page.invalidate()
  }

  private fun endLasso() {
    if (dragging) {
      dragging = false
      if (dragX != 0f || dragY != 0f) replaceSelected { changed(it, dragX, dragY, 1f, 0f, 0f, null) }
    } else if (looping) {
      // A mark is caught when more than half of it is inside the loop.
      selected = pages[index].filter { mark ->
        val points = mark.points()
        val within = (0 until points.size step 2).count { Shapes.inside(points[it], points[it + 1], loop) }
        within * 4 > points.size
      }
      loop.clear()
      looping = false
      onSelected(selected.isNotEmpty())
    }
    page.invalidate()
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
              ordered(marks.getOrNull(number).orEmpty()).forEach { drawMark(canvas, it, twice) }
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
          val drawn = mark(used, done)
          val added = if (snap.remove(id)) snapped(drawn) else drawn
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
    deselect()
    history.removeLastOrNull()?.invoke()
    save()
    page.invalidate()
  }

  /** Moves [by] pages or rows; going past the last page of a handwritten note adds one. */
  fun turn(by: Int) {
    if (stroke != null) return
    deselect()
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
    if (stroke != null) return
    deselect()
    show(number.coerceIn(0, pages.size - 1))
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
          val rubber = type == MotionEvent.TOOL_TYPE_ERASER
          if (pdf != null && ((pen && ((tool != STICKY && tool != TEXTBOX) || rubber)) || tool == TEXT)) {
            val hit = visible().firstOrNull { onScreen(it).contains(event.getX(at), event.getY(at)) }
              ?: return true
            target(hit)
            onPage(index + 1, pages.size)
          }
          pointer = event.getPointerId(at)
          stylus = pen
          lastX = event.getX(at)
          lastY = event.getY(at)
          downX = event.getX(at)
          downY = event.getY(at)
          moved = false
          erasing = pen && (tool == ERASER || rubber)
          if (tool == TEXT && !rubber && second == -1) {
            selectFrom = pagePoint(event.getX(at), event.getY(at))
          } else if (pen) {
            requestUnbufferedDispatch(event)
            if (erasing) erase(event.getX(at), event.getY(at))
            else if (tool == LASSO) startLasso(event.getX(at), event.getY(at))
            else if (tool != STICKY && tool != TEXTBOX) {
              restX = downX
              restY = downY
              restSince = event.eventTime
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
          val slop = 8f * resources.displayMetrics.density
          if (kotlin.math.hypot(event.getX(moving) - downX, event.getY(moving) - downY) > slop && !dragging) moved = true
          if (current != null) {
            wet.addToStroke(event, pointer, current)
            if (kotlin.math.hypot(event.getX(moving) - restX, event.getY(moving) - restY) > slop) {
              restX = event.getX(moving)
              restY = event.getY(moving)
              restSince = event.eventTime
            }
          } else if (selectFrom != null) select(event.getX(moving), event.getY(moving))
          else if (erasing) erase(event.getX(moving), event.getY(moving))
          else if (looping || dragging) moveLasso(event.getX(moving), event.getY(moving))
          else if (!stylus) {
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
            else {
              // Holding still at the end of a stroke asks for a straight line.
              if (event.eventTime - restSince >= 500) snap.add(current)
              wet.finishStroke(event, pointer, current)
            }
          }
          val cancelled = event.flags and MotionEvent.FLAG_CANCELED != 0
          if (looping || dragging) {
            if (cancelled || second != -1) deselect() else endLasso()
          }
          val tapped = !moved && !cancelled && second == -1 && current == null && !erasing && tool != TEXT && tool != LASSO
          if (tapped && (!stylus || tool == STICKY || tool == TEXTBOX)) tap(event.getX(at), event.getY(at))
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
    if (looping || dragging) deselect()
    erasing = false
    pointer = -1
    second = -1
    stylus = false
    stroke = null
    selectFrom = null
    pending = emptyList()
    page.invalidate()
  }
}
