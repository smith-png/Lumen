package com.example.notes

private val HEADING = Regex("(?m)^(#{1,3}) .*$")
private val BOLD = Regex("\\*\\*[^*\\n]+\\*\\*")
private val ITALIC = Regex("(?<![*\\w])\\*(?![*\\s])[^*\\n]*?(?<![*\\s])\\*(?![*\\w])")
// The address part of a sticky note or timestamp link.
private val TARGET = Regex("#[@^][^\\[\\]\\n]*(?=\\]\\])")
private val WIKI = Regex("\\[\\[[^\\[\\]\\n]+\\]\\]")

/** A typed time such as 4:05 or 1:02:30. */
val TYPED_TIME = Regex("(?<![\\d:.@])\\d{1,3}(:[0-5]\\d){1,2}(?![\\d:])")

fun timeMs(time: String): Long = time.split(':').fold(0L) { total, part -> total * 60 + part.toLong() } * 1000

private val LABELLED = Regex("\\[\\[([^\\[\\]#\\n]*)#[@^][^\\[\\]\\n]*\\]\\]")

/** Text as shown on a page: sticky and timestamp links are cut down to their labels. */
fun labels(text: String): String = LABELLED.replace(text) { it.groupValues[1] }

/** A styled range of the source text. [kind] 1..3 is a heading level. */
data class Span(val start: Int, val end: Int, val kind: Int)

const val BOLD_SPAN = 4
const val ITALIC_SPAN = 5
const val LINK_SPAN = 6
const val CALLOUT_SPAN = 7

private val CALLOUT = Regex("(?m)^> \\[!\\w+\\].*(\\n>.*)*")
private val CALLOUT_MARK = Regex("(?m)^> ?(\\[!\\w+\\] ?)?")

/** Which characters live preview hides, the styles to draw, and the offset maps between both texts. */
class Preview(text: String, from: Int, to: Int) {
  val spans = mutableListOf<Span>()
  val shown: String
  val toShown = IntArray(text.length + 1)
  val toSource: IntArray

  init {
    val hidden = BooleanArray(text.length)
    // Lines holding the cursor or selection keep their marks. A negative [from] means no cursor.
    val first = if (from < 0) -1 else text.lastIndexOf('\n', from - 1).let { if (from == 0) 0 else it + 1 }
    val last = if (from < 0) -1 else text.indexOf('\n', to).let { if (it < 0) text.length else it }
    fun hide(start: Int, count: Int) {
      if (from >= 0 && start >= first && start <= last) return
      for (i in start until start + count) hidden[i] = true
    }
    fun mark(regex: Regex, kind: Int, width: Int) = regex.findAll(text).forEach {
      val end = it.range.last + 1
      spans += Span(it.range.first, end, kind)
      hide(it.range.first, width)
      hide(end - width, width)
    }
    HEADING.findAll(text).forEach {
      val level = it.groupValues[1].length
      spans += Span(it.range.first, it.range.last + 1, level)
      hide(it.range.first, level + 1)
    }
    CALLOUT.findAll(text).forEach { box ->
      spans += Span(box.range.first, box.range.last + 1, CALLOUT_SPAN)
      CALLOUT_MARK.findAll(box.value).forEach { hide(box.range.first + it.range.first, it.value.length) }
    }
    mark(BOLD, BOLD_SPAN, 2)
    mark(ITALIC, ITALIC_SPAN, 1)
    mark(WIKI, LINK_SPAN, 2)
    TARGET.findAll(text).forEach { hide(it.range.first, it.value.length) }

    val out = StringBuilder()
    val back = IntArray(text.length + 1)
    for (i in text.indices) {
      toShown[i] = out.length
      if (!hidden[i]) {
        back[out.length] = i
        out.append(text[i])
      }
    }
    toShown[text.length] = out.length
    back[out.length] = text.length
    shown = out.toString()
    toSource = back.copyOf(out.length + 1)
  }
}
