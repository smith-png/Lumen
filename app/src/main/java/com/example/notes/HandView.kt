package com.example.notes

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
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
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

const val PEN = 0
const val MARKER = 1
const val ERASER = 2

private const val PAGE_WIDTH = 595f
private const val PAGE_HEIGHT = 842f
private val writer = Executors.newSingleThreadExecutor()

/** A stroke with its saved form, built once so saving stays quick. */
private class Mark(val stroke: Stroke, val json: String)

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

private fun read(json: JSONObject): Mark {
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

/** One handwritten note. The stylus draws and erases; one finger scrolls and two fingers zoom. */
@SuppressLint("ViewConstructor")
class HandView(context: Context, private var file: File, private val onPage: (Int, Int) -> Unit) : FrameLayout(context) {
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
  private val pageToView = Matrix()
  private val viewToPage = Matrix()
  private val renderer = CanvasStrokeRenderer.create()
  private val line = Paint().apply { color = 0xFFC9CED6.toInt(); strokeWidth = 0.7f }
  private val sheet = Paint().apply { color = Color.WHITE }

  private val page = object : View(context) {
    override fun onDraw(canvas: Canvas) {
      canvas.save()
      canvas.concat(pageToView)
      canvas.drawRect(0f, 0f, PAGE_WIDTH, PAGE_HEIGHT, sheet)
      // Paper: 0 blank, 1 ruled, 2 grid, 3 dots.
      var y = 48f
      while (paper > 0 && y < PAGE_HEIGHT) {
        if (paper != 3) canvas.drawLine(0f, y, PAGE_WIDTH, y, line)
        var x = 24f
        while (paper == 3 && x < PAGE_WIDTH) {
          canvas.drawCircle(x, y, 0.9f, line)
          x += 24f
        }
        y += 24f
      }
      var x = 24f
      while (paper == 2 && x < PAGE_WIDTH) {
        canvas.drawLine(x, 0f, x, PAGE_HEIGHT, line)
        x += 24f
      }
      pages.getOrNull(index)?.forEach { renderer.draw(canvas, it.stroke, pageToView) }
      canvas.restore()
    }
  }

  private val wet = InProgressStrokesView(context)

  init {
    load()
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
        val saved = json.getJSONArray("pages")
        for (p in 0 until saved.length()) {
          val marks = saved.getJSONArray(p)
          pages.add(MutableList(marks.length()) { read(marks.getJSONObject(it)) })
        }
      }
    }.onFailure { broken = true }
    if (pages.isEmpty()) pages.add(mutableListOf())
  }

  /** A file that failed to load is left untouched. */
  private fun save() {
    if (broken || pages.isEmpty()) return
    val text = pages.joinToString(",", "{\"paper\":$paper,\"pages\":[", "]}") { marks ->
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

  /** Moves [by] pages; going past the last one adds a page. */
  fun turn(by: Int) {
    if (stroke != null) return
    val next = (index + by).coerceAtLeast(0)
    if (next == pages.size) {
      if (pages.last().isEmpty()) return
      pages.add(mutableListOf())
      save()
    }
    index = next
    scroll = 0f
    scrollX2 = 0f
    place()
    onPage(index + 1, pages.size)
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    place()
  }

  private fun place() {
    if (width == 0) return
    val scale = width / PAGE_WIDTH * zoom
    scrollX2 = scrollX2.coerceIn(0f, (PAGE_WIDTH * scale - width).coerceAtLeast(0f))
    scroll = scroll.coerceIn(0f, (PAGE_HEIGHT * scale - height).coerceAtLeast(0f))
    pageToView.setScale(scale, scale)
    pageToView.postTranslate(-scrollX2, -scroll)
    pageToView.invert(viewToPage)
    page.invalidate()
  }

  private fun erase(x: Float, y: Float) {
    val point = floatArrayOf(x, y)
    viewToPage.mapPoints(point)
    val list = pages[index]
    val hit = list.filter { mark ->
      val inputs = mark.stroke.inputs
      val reach = 7f + mark.stroke.brush.size / 2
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
        }
        if (pointer == -1) {
          pointer = event.getPointerId(at)
          stylus = pen
          lastX = event.getX(at)
          lastY = event.getY(at)
          if (pen) {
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

  private fun distance(event: MotionEvent): Float {
    val a = event.findPointerIndex(pointer)
    val b = event.findPointerIndex(second)
    if (a < 0 || b < 0) return 0f
    return kotlin.math.hypot(event.getX(a) - event.getX(b), event.getY(a) - event.getY(b))
  }

  /** Zooms from 1x to 4x, holding the page point between the fingers still. */
  private fun pinch(event: MotionEvent) {
    val now = distance(event)
    if (now <= 0f || spread <= 0f) return
    val a = event.findPointerIndex(pointer)
    val b = event.findPointerIndex(second)
    val x = (event.getX(a) + event.getX(b)) / 2
    val y = (event.getY(a) + event.getY(b)) / 2
    val next = (zoom * now / spread).coerceIn(1f, 4f)
    val ratio = next / zoom
    scrollX2 = (scrollX2 + x) * ratio - x
    scroll = (scroll + y) * ratio - y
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
  }
}
