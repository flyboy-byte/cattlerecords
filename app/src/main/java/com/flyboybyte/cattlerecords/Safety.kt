package com.flyboybyte.cattlerecords

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

// Getting things back: deleted cows, a change another phone wrote over, and a copy of the whole book in a file.
// The file goes only where he puts it. It never holds the Groq key or the sharing code.

@Composable
fun DeletedScreen(herd: Herd, nav: Nav, write: Write) {
    val today = LocalDate.now()
    // Past their time: gone for good.
    val old = herd.trash.filter { it.date < today.minusDays(KEEP_DELETED).toString() }
    LaunchedEffect(old.size) { if (old.isNotEmpty()) write { together { old.forEach { delete(it) } } } }
    Page("Deleted", nav.back) {
        val deleted = herd.deleted(today)
        Body(if (deleted.isEmpty()) "Nothing here." else "Kept for $KEEP_DELETED days.")
        deleted.forEach { trash ->
            val cow = runCatching { decode("animals", JSONObject(trash.data).getJSONObject("animal")) as Animal }.getOrNull() ?: return@forEach
            Column {
                AnimalRow(cow, "Deleted ${nice(trash.date)}") {}
                BigButton("Put ${cow.label} back") { write { restore(trash) } }
            }
        }
    }
}

private val WORDS = mapOf(
    "tag" to "Tag", "name" to "Name", "type" to "Kind", "sex" to "Sex", "born" to "Born", "status" to "Status",
    "color" to "Tag color", "milk" to "Milk cow", "a2" to "A2 test", "motherId" to "Mother", "date" to "Date",
    "note" to "Note", "kind" to "What", "sire" to "Straw or bull", "text" to "To do", "done" to "Done",
    "dateIn" to "Bull in", "dateOut" to "Bull out",
)

/** The words of one version, only for the parts that differ from the other. */
private fun said(herd: Herd, version: String?, other: String?): String {
    if (version == null) return "Deleted"
    val a = JSONObject(version)
    val b = other?.let(::JSONObject)
    val parts = WORDS.keys.filter { key -> a.has(key) && (b == null || a.optString(key) != b.optString(key)) }.mapNotNull { key ->
        val value = a.optString(key)
        val shown = if (key == "motherId") herd.animal(value)?.let(herd::nameOf) ?: "unknown" else value.ifBlank { "blank" }
        "${WORDS.getValue(key)}: $shown"
    }
    return parts.joinToString("\n").ifBlank { "A small detail" }
}

private fun about(herd: Herd, clash: Clash): String {
    val (table, id) = clash.key.split("/", limit = 2)
    val data = JSONObject(clash.kept ?: clash.other ?: "{}")
    val cow = herd.animal(if (table == "events") data.optString("animalId") else id)
    val name = cow?.let(herd::nameOf) ?: data.optString("tag").ifBlank { data.optString("name") }
    return when (table) {
        "animals" -> "Cow $name"
        "events" -> "A record for $name"
        "tasks" -> "A to-do line"
        "bull" -> "A bull date"
        "pastures" -> "A pasture"
        else -> "A record"
    }
}

/** One at a time: what the book says now, what it replaced, and which to keep. */
@Composable
fun ClashScreen(herd: Herd, nav: Nav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clash = Sync.clashes.firstOrNull()
    ClashPage(herd, clash, nav) { useOther ->
        val one = clash ?: return@ClashPage
        scope.launch {
            Sync.load(context.applicationContext).settle(one, useOther)
            Sync.refresh()
        }
    }
}

@Composable
fun ClashPage(herd: Herd, clash: Clash?, nav: Nav, settle: (useOther: Boolean) -> Unit) {
    Page("Check this one", nav.back, bottom = {
        if (clash != null) {
            BigButton("Keep it as it is", primary = true) { settle(false) }
            BigButton("Use the other one") { settle(true) }
        }
    }) {
        if (clash == null) {
            Body("Nothing to check.")
        } else {
            Body("Two phones changed this while apart.")
            Text(about(herd, clash), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Heading("In the book now")
            Body(said(herd, clash.kept, clash.other))
            Heading("The other one")
            Body(said(herd, clash.other, clash.kept))
        }
    }
}

/** The whole book as text: every record that is shared, plus the old money records. */
suspend fun HerdDao.copyText(): String {
    val rows = JSONArray()
    records().forEach { (key, d) -> rows.put(JSONObject().put("t", key.substringBefore('/')).put("d", JSONObject(d))) }
    expensesNow().forEach { rows.put(JSONObject().put("t", "expenses").put("d", JSONObject().put("id", it.id).put("date", it.date).put("cents", it.cents).put("what", it.what))) }
    return JSONObject().put("app", "cow-records").put("saved", LocalDate.now().toString()).put("rows", rows).toString()
}

/** The records in a saved copy. Throws if it isn't one; a single bad line is left out. */
fun readCopy(text: String): List<Any> {
    val file = JSONObject(text)
    require(file.getString("app") == "cow-records")
    val rows = file.getJSONArray("rows")
    return (0 until rows.length()).mapNotNull { i ->
        runCatching {
            val row = rows.getJSONObject(i)
            val d = row.getJSONObject("d")
            if (row.getString("t") == "expenses") Expense(d.getString("id"), d.getString("date"), d.getLong("cents"), d.getString("what"))
            else decode(row.getString("t"), d)
        }.getOrNull()
    }
}

/** A spreadsheet opens a cell starting with = + - @ as a sum, so those get a mark in front. */
private fun cell(value: String): String {
    val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

private fun csv(rows: List<List<String>>) = rows.joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",", transform = ::cell) }

fun cowsCsv(herd: Herd) = csv(
    listOf(listOf("Tag color", "Tag", "Name", "Kind", "Sex", "Born", "Mother", "Status", "Milk cow", "Pasture")) +
        herd.animals.sortedWith(byTag).map { a ->
            listOf(
                a.color, a.tag, a.name, a.type, a.sex, a.born, herd.mother(a)?.let(herd::nameOf).orEmpty(),
                a.status.name.lowercase(), if (a.milk) "yes" else "", herd.pastureOf(a)?.name.orEmpty(),
            )
        },
)

fun historyCsv(herd: Herd) = csv(
    listOf(listOf("Date", "Tag color", "Tag", "Name", "What", "Details")) +
        herd.events.sortedByDescending { it.date }.mapNotNull { e ->
            herd.animal(e.animalId)?.let { a -> listOf(e.date, a.color, a.tag, a.name, e.kind.past, details(e)) }
        },
)

private fun write(context: Context, to: Uri, text: String) {
    context.contentResolver.openOutputStream(to, "wt")!!.use { it.write(text.toByteArray()) }
}

@Composable
fun CopyScreen(herd: Herd, nav: Nav, write: Write) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var said by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Any>?>(null) }
    val today = LocalDate.now().toString()
    fun tried(work: () -> String) {
        said = runCatching(work).getOrElse {
            AppLog.add("Copy failed. ${it.javaClass.simpleName}")
            "That didn't work."
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { to ->
        if (to != null) scope.launch {
            val text = HerdDatabase.get(context).dao().copyText()
            tried {
                write(context, to, text)
                Settings.noteCopy(LocalDate.now().toString())
                "Copy saved."
            }
        }
    }
    val cows = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { to ->
        if (to != null) tried { write(context, to, cowsCsv(herd)); "Spreadsheet saved." }
    }
    val history = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { to ->
        if (to != null) tried { write(context, to, historyCsv(herd)); "Spreadsheet saved." }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from ->
        if (from != null) tried {
            val text = context.contentResolver.openInputStream(from)!!.use { it.readNBytesUpTo(20_000_000) }
            found = readCopy(text)
            ""
        }
    }

    Page("Keep a copy", nav.back) {
        Body("Sharing between phones is not a backup: a mistake goes to every phone.")
        if (said.isNotEmpty()) Banner(said, InfoColor)
        Heading("Save")
        BigButton("Save a copy of the book", primary = true) { save.launch("cow-records-$today.json") }
        if (Settings.copied.isNotBlank()) Body("Last copy: ${nice(Settings.copied)}")
        BigButton("Cows as a spreadsheet") { cows.launch("cows-$today.csv") }
        BigButton("History as a spreadsheet") { history.launch("cow-history-$today.csv") }
        Heading("Bring back")
        BigButton("Open a saved copy") { open.launch(arrayOf("*/*")) }
    }

    found?.let { records ->
        val animals = records.count { it is Animal }
        val shared = if (Sync.joined) " The other phones get it too." else ""
        Confirm(
            "Bring back $animals cows and their records? What is in the copy replaces what is here. Anything added since stays.$shared",
            "Bring back", { found = null },
        ) {
            found = null
            write {
                together {
                    put(records)
                    records.filterIsInstance<Expense>().forEach { save(it) }
                }
            }
            said = "Brought back."
        }
    }
}

private fun java.io.InputStream.readNBytesUpTo(most: Int): String {
    val out = java.io.ByteArrayOutputStream()
    val some = ByteArray(65536)
    while (true) {
        val n = read(some)
        if (n < 0) return out.toString("UTF-8")
        out.write(some, 0, n)
        require(out.size() <= most) { "too big" }
    }
}
