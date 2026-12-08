package com.flyboybyte.cattlerecords

import android.content.Context
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// The once-a-year jobs: adding up a year, and the day the vet checks everyone.

@Composable
fun YearScreen(herd: Herd, nav: Nav) {
    val now = LocalDate.now().year
    var back by rememberSaveable { mutableIntStateOf(0) }
    val first = minOf(herd.firstYear() ?: now, now)
    val year = maxOf(now - back, first)
    Page("Year at a glance", nav.back) {
        YearTurner(
            "$year",
            earlier = if (year > first) ({ back = now - year + 1 }) else null,
            later = if (year < now) ({ back = now - year - 1 }) else null,
        )
        // Who is here is only known for today.
        if (year == now) {
            val here = herd.animals.filter { it.status == Status.HERE }
            Table(
                listOf("HERE NOW", "HEAD"),
                listOf(
                    listOf("Everyone", "${here.size}"),
                    listOf("Beef cows", "${herd.mamas(now).size}"),
                    listOf("Milk cows", "${here.count { it.milk && it.female && it.type != "Calf" }}"),
                ),
            )
        }
        val c = herd.yearCount(year)
        Table(
            listOf("IN $year", "COUNT"),
            listOf(
                "Calves born" to c.born, "Heifers" to c.heifers, "Steers and bulls" to c.steers, "Heifers still here" to c.kept,
                "Born dead" to c.dead, "Sold" to c.sold, "Died" to c.died,
            ).map { listOf(it.first, "${it.second}") },
        )
        BigButton("Compare years") { nav.go("compare") }
        BigButton("Print the calving record") { nav.go("print") }
    }
}

@Composable
fun CompareScreen(herd: Herd, nav: Nav) {
    val crops = herd.crops(LocalDate.now().year)
    Page("Calf crops", nav.back) {
        Body("Beef cows.")
        Table(listOf("YEAR", "COWS", "CALVES", "LOST"), crops.map { listOf("${it.year}", "${it.cows}", "${it.calves}", "${it.lost}") })
        Heading("Heifers and steers")
        Table(
            listOf("YEAR", "HEIFERS", "STEERS", "FIRST CALF"),
            crops.map { listOf("${it.year}", "${it.heifers}", "${it.steers}", margin(it.first).substringBefore("\n")) },
        )
    }
}

/** One year's calving, a line per cow: what goes on paper. */
fun calvingSheet(herd: Herd, year: Int, thisYear: Int): List<List<String>> {
    fun tag(a: Animal) = if (a.named) a.name else "${a.color} ${a.tag.ifBlank { "no tag" }}"
    val cows = if (year == thisYear) herd.mamas(year) else herd.mamasIn(year)
    return cows.map { cow ->
        val had = herd.calving(cow, year)
        if (had == null) listOf(tag(cow), "", "", "")
        else listOf(
            tag(cow), margin(had.date).substringBefore("\n"),
            (had.calves.map(::tag) + List(had.dead) { "dead" }).joinToString(", "),
            had.calves.joinToString(", ") { it.sex.take(1) },
        )
    }
}

private val SHEET = listOf("COW", "BORN", "CALF", "SEX")

private fun html(words: String) = words.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

fun sheetHtml(title: String, rows: List<List<String>>): String {
    val head = SHEET.joinToString("") { "<th>$it</th>" }
    val body = rows.joinToString("") { row -> "<tr>" + row.joinToString("") { "<td>${html(it)}</td>" } + "</tr>" }
    return "<html><head><style>body{font-family:serif}h1{border-bottom:3px double black}table{width:100%;border-collapse:collapse}" +
        "th,td{text-align:left;padding:5px;border-bottom:1px solid gray}th{border-bottom:2px solid black}</style></head>" +
        "<body><h1>${html(title)}</h1><table><thead><tr>$head</tr></thead><tbody>$body</tbody></table></body></html>"
}

/** Hands the page to Android, whose print screen also saves it as a PDF. Nothing is loaded from outside. */
private fun printPage(context: Context, title: String, page: String) {
    val web = WebView(context)
    web.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String?) {
            val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print(title, view.createPrintDocumentAdapter(title), null)
            printing = null
        }
    }
    // Held until the page is drawn, or it can be collected first.
    printing = web
    web.loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
}

private var printing: WebView? = null

@Composable
fun PrintScreen(herd: Herd, nav: Nav) {
    val context = LocalContext.current
    val now = LocalDate.now().year
    var back by rememberSaveable { mutableIntStateOf(0) }
    val first = minOf(herd.firstCalvingYear() ?: now, now)
    val year = maxOf(now - back, first)
    val rows = calvingSheet(herd, year, now)
    val title = "Calving record, $year"
    var problem by rememberSaveable { mutableStateOf("") }
    Page("Print", nav.back, bottom = {
        BigButton("Print or save as PDF", primary = true) {
            problem = runCatching { printPage(context, title, sheetHtml(title, rows)) }
                .fold({ "" }, { "This phone can't print. (${it.javaClass.simpleName})" })
        }
    }) {
        if (first < now) YearTurner(
            "$year",
            earlier = if (year > first) ({ back = now - year + 1 }) else null,
            later = if (year < now) ({ back = now - year - 1 }) else null,
        )
        if (problem.isNotEmpty()) Banner(problem, WarnColor)
        Column(Modifier.fillMaxWidth().border(1.dp, Ink, Square).padding(12.dp)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            DoubleRule()
            Table(SHEET, rows)
        }
    }
}

/** Everyone who might be checked, with yes and no beside each. Nothing is written until Save. */
@Composable
fun PregDayScreen(herd: Herd, nav: Nav, write: Write) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var said by rememberSaveable { mutableStateOf(mapOf<String, Boolean>()) }
    var done by remember { mutableStateOf(false) }
    val beef = herd.mamas(LocalDate.now().year)
    val milk = herd.animals.filter { it.milk && it.female && it.type != "Calf" && it.status == Status.HERE }
        .sortedBy { it.label.lowercase() }
    // A check already written for that day is shown, and changing it rewrites it instead of adding another.
    fun written(a: Animal) = herd.events.find { it.animalId == a.id && it.date == date && (it.kind == Kind.PREGNANT || it.kind == Kind.OPEN) }
    val changed = (beef + milk).mapNotNull { a ->
        val yes = said[a.id] ?: return@mapNotNull null
        val kind = if (yes) Kind.PREGNANT else Kind.OPEN
        val old = written(a)
        if (old?.kind == kind) null else old?.copy(kind = kind) ?: Event(animalId = a.id, kind = kind, date = date)
    }

    Page(
        "Preg check day", nav.back,
        bottom = {
            val words = when (changed.size) {
                0 -> "Tap yes or no"
                1 -> "Save 1 check"
                else -> "Save ${changed.size} checks"
            }
            BigButton(words, primary = changed.isNotEmpty()) {
                if (changed.isNotEmpty() && !done) {
                    done = true
                    write { together { changed.forEach { save(it) } } }
                    nav.back()
                }
            }
        },
    ) {
        DateField("Date", date) {
            date = it
            said = emptyMap()
        }
        @Composable
        fun Cows(words: String, cows: List<Animal>) {
            if (cows.isEmpty()) return
            Heading(words)
            Column {
                cows.forEach { a ->
                    val answer = said[a.id] ?: written(a)?.let { it.kind == Kind.PREGNANT }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            if (a.named) Text(a.name, fontSize = 21.sp, fontWeight = FontWeight.Black)
                            else EarTag(a.label, a.color)
                        }
                        listOf(true to "Yes", false to "No").forEach { (yes, word) ->
                            BigButton(word, Modifier.width(90.dp).testTag("${word.lowercase()}-${a.color}-${a.label}"), primary = answer == yes) {
                                // Tapping the picked one again takes it back.
                                said = if (said[a.id] == yes) said - a.id else said + (a.id to yes)
                            }
                        }
                    }
                    Rule()
                }
            }
        }
        if (beef.isEmpty() && milk.isEmpty()) Body("No cows yet.")
        Cows("Beef cows", beef)
        Cows("Milk cows", milk)
    }
}
