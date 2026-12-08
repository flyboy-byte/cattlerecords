package com.flyboybyte.cattlerecords

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// The farm drawn by hand, like a surveyor's sheet: tap the corners of each pasture. It knows nothing about where on
// earth anything is, needs no signal and asks for no location. A real map underneath is docs/MAP.md.

private const val MAP_WIDTH = 1000

fun points(text: String): List<Pair<Int, Int>> = text.split(' ').mapNotNull { pair ->
    val (x, y) = pair.split(',').takeIf { it.size == 2 } ?: return@mapNotNull null
    (x.toIntOrNull() ?: return@mapNotNull null) to (y.toIntOrNull() ?: return@mapNotNull null)
}

private fun text(points: List<Pair<Int, Int>>) = points.joinToString(" ") { "${it.first},${it.second}" }

/** Is the spot inside the outline? */
fun inside(spot: Pair<Int, Int>, outline: List<Pair<Int, Int>>): Boolean {
    var hit = false
    outline.indices.forEach { i ->
        val (ax, ay) = outline[i]
        val (bx, by) = outline[(i + 1) % outline.size]
        if ((ay > spot.second) != (by > spot.second) && spot.first < (bx - ax).toFloat() * (spot.second - ay) / (by - ay) + ax) hit = !hit
    }
    return hit
}

private val THINGS = mapOf("creek" to "Creek", "road" to "Road", "house" to "House")

/** [drawing] is a pasture's id, or "creek", "road" or "house", while he is tapping it in. */
@Composable
fun MapScreen(herd: Herd, start: String?, nav: Nav, write: Write) {
    var drawing by rememberSaveable { mutableStateOf(start.orEmpty()) }
    var corners by rememberSaveable { mutableStateOf("") }
    var erasing by rememberSaveable { mutableStateOf("") }
    val tapped = points(corners)
    val pasture = herd.pastures.find { it.id == drawing }
    val needs = when {
        drawing == "house" -> 1
        pasture != null -> 3
        else -> 2
    }
    fun stop() {
        corners = ""
        // Sent here to draw one pasture: go back to it.
        if (start != null) nav.back() else drawing = ""
    }

    Page(if (drawing.isEmpty()) "Map" else "Draw ${pasture?.name ?: THINGS[drawing].orEmpty().lowercase()}", nav.back, bottom = {
        if (drawing.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(if (tapped.isEmpty()) "Cancel" else "Undo tap", Modifier.weight(1f)) {
                if (tapped.isEmpty()) stop() else corners = text(tapped.dropLast(1))
            }
            BigButton("Done", Modifier.weight(1f), primary = tapped.size >= needs) {
                if (tapped.size < needs) return@BigButton
                val old = herd.plot(drawing)
                val plot = if (pasture != null) (old ?: Plot(id = pasture.id)).copy(points = corners) else Plot(kind = drawing, points = corners)
                write { save(plot) }
                stop()
            }
        }
    }) {
        if (drawing.isNotEmpty()) Body(
            when (drawing) {
                "house" -> "Tap where it is."
                "creek", "road" -> "Tap along it, end to end."
                else -> "Tap each corner of the fence in turn."
            },
        )
        Sheet(herd, drawing, tapped) { spot ->
            when {
                drawing == "house" -> corners = text(listOf(spot))
                drawing.isNotEmpty() -> corners = text(tapped + spot)
                else -> herd.pastures.find { p -> inside(spot, points(herd.plot(p.id)?.points.orEmpty())) }?.let { nav.go("pasture/${it.id}") }
            }
        }
        if (drawing.isEmpty()) {
            val undrawn = herd.pastures.filter { herd.plot(it.id)?.points.isNullOrBlank() }.sortedBy { it.name.lowercase() }
            if (undrawn.isNotEmpty()) Heading("Draw a pasture")
            undrawn.forEach { p -> BigButton(p.name) { drawing = p.id; corners = "" } }
            Heading("Add to the map")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                THINGS.forEach { (kind, words) -> BigButton(words, Modifier.weight(1f).testTag("draw-$kind")) { drawing = kind; corners = "" } }
            }
            herd.plots.filter { it.kind in THINGS }.sortedBy { it.kind }.forEach { plot ->
                Link("Erase the ${plot.kind}") { erasing = plot.id }
            }
        }
    }
    herd.plot(erasing)?.let { plot ->
        Confirm("Erase the ${plot.kind} from the map?", "Erase", { erasing = "" }) {
            erasing = ""
            write { delete(plot) }
        }
    }
}

/** The sheet itself. A tap comes back in sheet units. */
@Composable
private fun Sheet(herd: Herd, drawing: String, tapped: List<Pair<Int, Int>>, onTap: (Pair<Int, Int>) -> Unit) {
    val tap by rememberUpdatedState(onTap)
    val ink = Ink
    val soft = Soft
    val line = Line
    val info = InfoColor
    val red = Red
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(MAP_WIDTH.toFloat() / MAP_HEIGHT).border(2.dp, Ink, Square).testTag("sheet")) {
        val wide = maxWidth
        val tall = maxHeight
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures { at ->
                    tap(
                        (at.x / size.width * MAP_WIDTH).roundToInt().coerceIn(0, MAP_WIDTH) to
                            (at.y / size.height * MAP_HEIGHT).roundToInt().coerceIn(0, MAP_HEIGHT),
                    )
                }
            },
        ) {
            fun at(p: Pair<Int, Int>) = Offset(p.first * size.width / MAP_WIDTH, p.second * size.height / MAP_HEIGHT)
            fun path(points: List<Pair<Int, Int>>, closed: Boolean) = Path().apply {
                points.forEachIndexed { i, p -> if (i == 0) moveTo(at(p).x, at(p).y) else lineTo(at(p).x, at(p).y) }
                if (closed) close()
            }
            val fields = herd.pastures.filter { it.id != drawing }.mapNotNull { p ->
                points(herd.plot(p.id)?.points.orEmpty()).takeIf { it.size >= 3 }?.let { p to it }
            }
            // Shaded means cows are on it.
            fields.forEach { (p, corners) -> if (herd.on(p).isNotEmpty()) drawPath(path(corners, true), info) }
            fields.forEach { (_, corners) -> drawPath(path(corners, true), ink, style = Stroke(2.dp.toPx())) }
            herd.plots.forEach { plot ->
                val way = points(plot.points)
                if (way.isNotEmpty()) draw(plot.kind, way.map(::at), line, ink, red)
            }
            if (tapped.isNotEmpty()) {
                drawPath(path(tapped, closed = false), soft, style = Stroke(3.dp.toPx()))
                tapped.forEach { drawRect(red, at(it) - Offset(5.dp.toPx(), 5.dp.toPx()), Size(10.dp.toPx(), 10.dp.toPx())) }
            }
        }
        herd.pastures.forEach { p ->
            val corners = points(herd.plot(p.id)?.points.orEmpty())
            if (p.id != drawing && corners.size >= 3) {
                val x = corners.sumOf { it.first } / corners.size
                val y = corners.sumOf { it.second } / corners.size
                Column(Modifier.offset(wide * (x.toFloat() / MAP_WIDTH) - 44.dp, tall * (y.toFloat() / MAP_HEIGHT) - 20.dp)) {
                    Text(p.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(herd.grazing(p).substringBefore(" · "), color = Soft, fontSize = 15.sp)
                }
            }
        }
    }
}

private fun DrawScope.draw(
    kind: String, way: List<Offset>, water: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color,
    roof: androidx.compose.ui.graphics.Color,
) {
    when (kind) {
        "creek" -> way.zipWithNext { a, b -> drawLine(water, a, b, 7.dp.toPx()) }
        "road" -> way.zipWithNext { a, b ->
            drawLine(ink, a, b, 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
        }
        "house" -> drawRect(roof, way.first() - Offset(10.dp.toPx(), 8.dp.toPx()), Size(20.dp.toPx(), 16.dp.toPx()))
    }
}
