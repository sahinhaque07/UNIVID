package com.univid.app.ui

import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.ByteArrayOutputStream
import java.io.File

// added = when a later run first found this video, or 0 if it was there from the first run
class Video(val id: String, val title: String, val isNew: Boolean, val added: Long = 0L) {
    val link get() = "https://www.youtube.com/watch?v=$id"
}

private const val WIDTH = 595  // A4 in points
private const val HEIGHT = 842  // the tallest a page can be
private const val EDGE = 24f    // space around the table
private const val LEFT = EDGE
private const val RIGHT = WIDTH - EDGE

// ---- Change these to adjust the table ----
// true if your playlist adds new videos at the bottom, false if it adds them at the top
private const val NEWEST_AT_END = false
private const val NAME_SHARE = 0.55f   // width of the Name column: 0.6f means 60% Name, 40% Link
private const val BORDER_LINE = 2.5f  // thickness of the outer, middle and heading lines
private const val ROW_LINE = 1f       // thickness of the lines between videos
private const val ROW_SPACE = 22f     // empty height added around the text in each row
private const val MIDDLE = LEFT + (RIGHT - LEFT) * NAME_SHARE
private val TEXT = Color.parseColor("#D7D7D7")
private val NEW = Color.parseColor("#1ED760")

private class Area(val page: Int, val box: RectF, val url: String)

// Android shapes every language itself. LTR makes Arabic-style titles start at the left
private fun block(text: String, size: Float, color: Int, width: Float, center: Boolean = false): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.DEFAULT_BOLD
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt())
        .setTextDirection(TextDirectionHeuristics.LTR)
        .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
        .build()
}

private fun Canvas.put(text: StaticLayout, x: Float, y: Float) {
    save()
    translate(x, y)
    text.draw(this)
    restore()
}

fun writePlaylistPdf(videos: List<Video>, out: File, onProgress: (Float) -> Unit) {
    val document = PdfDocument()
    val areas = mutableListOf<Area>()
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEXT; style = Paint.Style.STROKE }
    val nameWidth = MIDDLE - LEFT - 20f
    val linkWidth = RIGHT - MIDDLE - 20f
    class Row(val video: Video, val name: StaticLayout, val link: StaticLayout) {
        val height = maxOf(name.height, link.height) + ROW_SPACE
    }
    // Most recently added first. Videos found together keep the playlist's newest-first order
    val ordered = (if (NEWEST_AT_END) videos.asReversed() else videos).sortedByDescending { it.added }
    val rows = ordered.mapIndexed { index, video ->
        val color = if (video.isNew) NEW else TEXT
        Row(video, block("${index + 1}.  ${video.title}", 11f, color, nameWidth), block(video.link, 9f, color, linkWidth))
    }
    var next = 0
    var number = 0
    try {
        while (next < rows.size) {
            number++
            val top = if (number == 1) 82f else EDGE
            // Choose this page's rows first, so the page can be cut to exactly their height
            val chosen = mutableListOf<Row>()
            var end = top + 48f
            while (next < rows.size && (chosen.isEmpty() || end + rows[next].height <= HEIGHT - EDGE)) {
                end += rows[next].height
                chosen += rows[next++]
            }
            val pageHeight = kotlin.math.ceil(end + EDGE).toInt()
            val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, pageHeight, number).create())
            val canvas = page.canvas
            canvas.drawColor(Color.parseColor("#262624"))
            if (number == 1) {
                // YouTube logo, then the two totals
                val summary = "Total : ${videos.size}      New Added : ${videos.count { it.isNew }}"
                val text = block(summary, 13f, TEXT, 400f)
                val start = (WIDTH - 52f - text.getLineWidth(0)) / 2
                fill.color = Color.parseColor("#FF0033")
                canvas.drawRoundRect(start, 34f, start + 40f, 62f, 7f, 7f, fill)
                fill.color = Color.WHITE
                canvas.drawPath(Path().apply {
                    moveTo(start + 16f, 42f); lineTo(start + 27f, 48f); lineTo(start + 16f, 54f); close()
                }, fill)
                canvas.put(text, start + 52f, 48f - text.height / 2f)
            }
            val table = RectF(LEFT, top, RIGHT, end)
            fill.color = Color.parseColor("#30302E")
            canvas.drawRoundRect(table, 12f, 12f, fill)
            line.strokeWidth = ROW_LINE
            var y = top + 48f
            chosen.forEachIndexed { index, row ->
                canvas.put(row.name, LEFT + 10f, y + (row.height - row.name.height) / 2)
                canvas.put(row.link, MIDDLE + 10f, y + (row.height - row.link.height) / 2)
                // PDF measures from the bottom of the page
                val area = RectF(MIDDLE + 10f, pageHeight - y - row.height, RIGHT - 10f, pageHeight - y)
                areas += Area(number - 1, area, row.video.link)
                y += row.height
                onProgress(0.95f * (next - chosen.size + index + 1) / rows.size)
                // The last row is closed by the table's own border
                if (index < chosen.lastIndex) canvas.drawLine(LEFT, y, RIGHT, y, line)
            }
            line.strokeWidth = BORDER_LINE
            canvas.drawRoundRect(table, 12f, 12f, line)
            canvas.drawLine(MIDDLE, top, MIDDLE, end, line)
            canvas.drawLine(LEFT, top + 48f, RIGHT, top + 48f, line)
            canvas.put(block("Name", 16f, TEXT, MIDDLE - LEFT, true), LEFT, top + 14f)
            canvas.put(block("Link", 16f, TEXT, RIGHT - MIDDLE, true), MIDDLE, top + 14f)
            document.finishPage(page)
        }
        val bytes = ByteArrayOutputStream().also { document.writeTo(it) }.toByteArray()
        out.writeBytes(withLinks(bytes, areas))
        onProgress(1f)
    } finally {
        document.close()
    }
}

// PdfDocument can't make links, so they are appended as a standard PDF "incremental update"
private fun withLinks(bytes: ByteArray, areas: List<Area>): ByteArray {
    val pdf = String(bytes, Charsets.ISO_8859_1)
    val objects = Regex("""(?s)(?<=\n)(\d+) 0 obj\n(.*?)\nendobj""").findAll(pdf)
        .associate { it.groupValues[1].toInt() to it.groupValues[2] }
    val trailer = pdf.substring(pdf.lastIndexOf("trailer"))
    val root = Regex("""/Root (\d+) 0 R""").find(trailer)!!.groupValues[1].toInt()
    var size = Regex("""/Size (\d+)""").find(trailer)!!.groupValues[1].toInt()
    val previous = Regex("""startxref\s+(\d+)""").find(trailer)!!.groupValues[1]

    // Page objects in reading order, following the page tree
    fun pages(id: Int): List<Int> {
        val kids = Regex("""/Kids \[([^\]]*)]""").find(objects.getValue(id)) ?: return listOf(id)
        return Regex("""(\d+) 0 R""").findAll(kids.groupValues[1]).toList().flatMap { pages(it.groupValues[1].toInt()) }
    }
    val tree = Regex("""/Pages (\d+) 0 R""").find(objects.getValue(root))!!.groupValues[1].toInt()
    val order = pages(tree)

    val added = StringBuilder("\n")
    val offsets = sortedMapOf<Int, Int>()
    fun add(id: Int, body: String) {
        offsets[id] = bytes.size + added.length
        added.append("$id 0 obj\n$body\nendobj\n")
    }
    areas.groupBy { it.page }.forEach { (index, links) ->
        val references = links.joinToString(" ") { area ->
            val id = size++
            val b = area.box
            add(id, "<</Type /Annot /Subtype /Link /Rect [${b.left} ${b.top} ${b.right} ${b.bottom}] " +
                    "/Border [0 0 0] /A <</S /URI /URI (${area.url})>>>>")
            "$id 0 R"
        }
        val page = objects.getValue(order[index])
        add(order[index], page.substring(0, page.lastIndexOf(">>")) + "\n/Annots [$references]>>")
    }
    val table = bytes.size + added.length
    added.append("xref\n")
    offsets.forEach { (id, offset) -> added.append("$id 1\n%010d 00000 n \n".format(java.util.Locale.US, offset)) }
    added.append("trailer\n<</Size $size /Root $root 0 R /Prev $previous>>\nstartxref\n$table\n%%EOF\n")
    return bytes + added.toString().toByteArray(Charsets.ISO_8859_1)
}