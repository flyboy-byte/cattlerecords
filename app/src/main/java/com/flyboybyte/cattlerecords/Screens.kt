package com.flyboybyte.cattlerecords

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun HomeScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    val here = herd.animals.filter { it.status == Status.HERE }
    val due = here.mapNotNull { a -> dueDate(herd.eventsFor(a.id))?.let { a to it } }
        .filter { !it.second.isAfter(today.plusDays(30)) }.sortedBy { it.second }
    val holds = herd.animals.mapNotNull { a -> holdUntil(herd.eventsFor(a.id), today)?.let { a to it } }
    val last = LocalContext.current.prefs().getString(LAST_BACKUP, null)
    val stale = (herd.animals.isNotEmpty() || herd.expenses.isNotEmpty()) && (last == null || LocalDate.parse(last).isBefore(today.minusDays(30)))

    val untagged = here.filter { it.tag.isBlank() }
    val bull = openWindows(herd.bull, today).firstOrNull()?.let(::window)

    Page("My Herd") {
        BigButton("Find a cow", primary = true) { nav.go("find") }
        BigButton("Add a cow") { nav.go("add") }
        BigButton("Milk cows (${here.count { it.milk }})") { nav.go("milk") }
        BigButton("Bull") { nav.go("bull") }
        BigButton("Expenses") { nav.go("expenses") }
        if (untagged.isNotEmpty()) Heading("Needs a tag")
        untagged.forEach { a -> AnimalRow(a, if (a.born.isBlank()) "" else "Born " + nice(a.born)) { nav.go("animal/${a.id}") } }
        if (bull != null && !bull.first.isAfter(today.plusDays(30))) Banner("Bull calves " + describe(bull), InfoColor)
        DryOffList(here, herd, nav, today)
        if (due.isNotEmpty()) Heading("Calving soon")
        due.forEach { (a, date) ->
            AnimalRow(a, (if (date.isBefore(today)) "Overdue: " else "Due ") + nice(date)) { nav.go("animal/${a.id}") }
        }
        if (holds.isNotEmpty()) Heading("Do not sell yet")
        holds.forEach { (a, date) -> AnimalRow(a, "Medicine hold through " + nice(date)) { nav.go("animal/${a.id}") } }
        Body("${here.size} head on the place")
        if (stale) Banner("Your records are not backed up.", WarnColor)
        BigButton("Backup") { nav.go("backup") }
    }
}

@Composable
fun FindScreen(herd: Herd, nav: Nav) {
    var query by rememberSaveable { mutableStateOf("") }
    var showGone by rememberSaveable { mutableStateOf(false) }
    val hits = herd.animals
        .filter { (showGone || it.status == Status.HERE) && "${it.tag} ${it.name}".contains(query.trim(), ignoreCase = true) }
        .sortedWith(byTag)
    Page("Find a cow", nav.back) {
        Field("Tag number or name", query, { query = it })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(showGone, { showGone = it })
            Body("Show sold and dead")
        }
        if (hits.isEmpty()) Body("No cattle found.")
        // ponytail: draws every match; switch to LazyColumn if a big herd scrolls badly.
        hits.forEach { a -> AnimalRow(a) { nav.go("animal/${a.id}") } }
    }
}

@Composable
fun EditScreen(herd: Herd, animal: Animal?, nav: Nav, write: Write, milk: Boolean = false) {
    var tag by rememberSaveable { mutableStateOf(animal?.tag ?: "") }
    var name by rememberSaveable { mutableStateOf(animal?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(animal?.type ?: "Cow") }
    var born by rememberSaveable { mutableStateOf(animal?.born ?: "") }
    var milkCow by rememberSaveable { mutableStateOf(animal?.milk ?: milk) }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) } // stops a double tap adding two

    fun store() {
        if (done) return
        done = true
        val saved = (animal ?: Animal(tag = "")).copy(
            tag = tag.trim(), name = name.trim(), type = type, born = born,
            milk = milkCow && (type == "Cow" || type == "Heifer"),
        )
        write { save(saved) }
        if (animal == null) nav.replace("animal/${saved.id}") else nav.back()
    }

    Page(if (animal == null) "Add a cow" else "Edit", nav.back) {
        Field("Tag number", tag, { tag = it; error = "" })
        Field("Name (if any)", name, { name = it })
        Heading("Type")
        TYPES.chunked(3).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { t -> FilterChip(type == t, { type = t }, { Text(t, fontSize = 18.sp) }, Modifier.height(52.dp)) }
            }
        }
        if (type == "Cow" || type == "Heifer") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Switch(milkCow, { milkCow = it })
                Spacer(Modifier.width(12.dp))
                Body("Milk cow")
            }
        }
        DateField("Born", born) { born = it }
        if (error.isNotBlank()) Banner(error, WarnColor)
        BigButton("Save", primary = true) {
            when {
                tag.isBlank() && (animal == null || animal.tag.isNotBlank()) -> error = "Type a tag number."
                tagTaken(herd.animals, tag, animal?.id) -> askDuplicate = true
                else -> store()
            }
        }
        if (animal != null) {
            Spacer(Modifier.height(24.dp))
            BigButton("Delete this animal", color = Danger) { askDelete = true }
        }
    }
    if (askDuplicate) Confirm("Another animal already has tag ${tag.trim()}. Save anyway?", "Save", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
    if (askDelete && animal != null) {
        Confirm("Delete ${animal.label} and all its records? This cannot be undone.", "Delete", { askDelete = false }) {
            askDelete = false
            write { delete(animal) }
            nav.home()
        }
    }
}

@Composable
fun AnimalScreen(herd: Herd, animal: Animal, nav: Nav, write: Write) {
    val events = herd.eventsFor(animal.id)
    val hold = holdUntil(events, LocalDate.now())
    val due = dueDate(events)
    val mother = animal.motherId?.let { herd.animal(it) }
    val calves = herd.animals.filter { it.motherId == animal.id }.sortedWith(byTag)
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    Page(if (animal.tag.isBlank()) "No tag" else "Tag ${animal.tag}", nav.back) {
        val born = if (animal.born.isBlank()) "" else "born " + nice(animal.born)
        Body(listOf(animal.name, if (animal.milk) "Milk " + animal.type.lowercase() else animal.type, animal.sex, born).filter { it.isNotBlank() }.joinToString(" · "))
        if (animal.status != Status.HERE) Banner(if (animal.status == Status.SOLD) "Sold" else "Died", WarnColor)
        if (hold != null) Banner("Do not sell. Medicine hold through ${nice(hold)}.", WarnColor)
        if (animal.status == Status.HERE) {
            if (animal.tag.isBlank()) BigButton("Give this calf a tag", primary = true) { nav.go("edit/${animal.id}") }
            if (due != null) Banner("Calf due about ${nice(due)}", InfoColor)
            bullWindow(animal, events, herd.bull, LocalDate.now())?.let { Banner("If bull bred, calves " + describe(it), InfoColor) }
            if (animal.milk && isDry(events)) Banner("Dry (not being milked)", InfoColor)
            dryOffDate(animal, events)?.let { Banner("Dry off by ${nice(it)}", WarnColor) }
            Kind.entries.filter { it.appliesTo(animal) }.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k -> BigButton(k.button, Modifier.weight(1f)) { nav.go("log/${animal.id}/${k.name}") } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (mother != null) {
            Heading("Mother")
            AnimalRow(mother) { nav.go("animal/${mother.id}") }
        }
        if (calves.isNotEmpty()) Heading("Calves")
        calves.forEach { c -> AnimalRow(c) { nav.go("animal/${c.id}") } }
        Heading("History")
        if (events.isEmpty()) Body("Nothing recorded yet.")
        events.forEach { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Body("${e.kind.past} · ${nice(e.date)}")
                    if (details(e).isNotBlank()) Body(details(e))
                }
                TextButton(onClick = { removing = e.id }) { Text("✕", fontSize = 24.sp) }
            }
            HorizontalDivider()
        }
        BigButton("Edit tag, name, type") { nav.go("edit/${animal.id}") }
    }

    events.find { it.id == removing }?.let { e ->
        val note = if (e.kind == Kind.CALVED) " The calf stays in the herd." else ""
        Confirm("Remove this record?$note", "Remove", { removing = null }) {
            val restored = if (e.kind == Kind.SOLD || e.kind == Kind.DIED) animal.copy(status = Status.HERE) else null
            write { remove(e, restored) }
            removing = null
        }
    }
}

@Composable
fun LogScreen(herd: Herd, animal: Animal, kind: Kind, nav: Nav, write: Write) {
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var medicine by rememberSaveable { mutableStateOf("") }
    var holdDays by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var calfTag by rememberSaveable { mutableStateOf("") }
    var calfSex by rememberSaveable { mutableStateOf("Heifer") }
    var sire by rememberSaveable { mutableStateOf("") }
    var stillborn by rememberSaveable { mutableStateOf(false) }
    var tagLater by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    fun store() {
        if (done) return
        done = true
        val event = Event(
            animalId = animal.id, kind = kind, date = date, medicine = medicine.trim(),
            holdDays = holdDays.toIntOrNull() ?: 0, weight = weight.trim(), price = price.trim(),
            calfTag = if (stillborn || tagLater) "" else calfTag.trim(), note = note.trim(),
            sire = sire.trim(), stillborn = stillborn,
        )
        val changed = when (kind) {
            Kind.CALVED -> listOfNotNull(
                if (stillborn) null else Animal(tag = event.calfTag, type = "Calf", sex = calfSex, born = date, motherId = animal.id),
                if (animal.type == "Heifer") animal.copy(type = "Cow") else null,
            )
            Kind.SOLD -> listOf(animal.copy(status = Status.SOLD))
            Kind.DIED -> listOf(animal.copy(status = Status.DIED))
            else -> emptyList()
        }
        write { record(event, changed) }
        nav.back()
    }

    Page("${kind.button} · ${animal.label}", nav.back) {
        DateField("Date", date) { date = it }
        when (kind) {
            Kind.TREATED -> {
                Field("What medicine?", medicine, { medicine = it; error = "" })
                // Tap a medicine used before instead of typing it again.
                herd.events.map { it.medicine }.filter { it.isNotBlank() }.distinct().take(6).forEach { m ->
                    SuggestionChip({ medicine = m; error = "" }, { Text(m, fontSize = 18.sp) })
                }
                Field("Withdrawal days (from the label)", holdDays, { holdDays = it.filter(Char::isDigit).take(4) }, number = true)
            }
            Kind.WEIGHED -> Field("Weight (lb)", weight, { weight = it.filter(Char::isDigit).take(5); error = "" }, number = true)
            Kind.CALVED -> {
                Check("Born dead", stillborn) { stillborn = it; error = "" }
                if (!stillborn) {
                    Check("Tag it later", tagLater) { tagLater = it; error = "" }
                    if (!tagLater) Field("Calf tag number", calfTag, { calfTag = it; error = "" })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Heifer", "Bull").forEach { s ->
                            FilterChip(calfSex == s, { calfSex = s }, { Text("$s calf", fontSize = 18.sp) }, Modifier.height(52.dp))
                        }
                    }
                }
            }
            Kind.BRED -> {
                Field("Which bull or straw? (if AI)", sire, { sire = it })
                herd.events.map { it.sire }.filter { it.isNotBlank() }.distinct().take(6).forEach { used ->
                    SuggestionChip({ sire = used }, { Text(used, fontSize = 18.sp) })
                }
            }
            Kind.SOLD -> Field("Sale price ($)", price, { price = it.filter { c -> c.isDigit() || c == '.' } }, number = true)
            else -> {}
        }
        Field("Note", note, { note = it; error = "" }, lines = 3)
        if (error.isNotBlank()) Banner(error, WarnColor)
        BigButton("Save", primary = true) {
            when {
                kind == Kind.TREATED && medicine.isBlank() -> error = "Type the medicine."
                kind == Kind.WEIGHED && weight.isBlank() -> error = "Type the weight."
                kind == Kind.NOTE && note.isBlank() -> error = "Type the note."
                kind == Kind.CALVED && !stillborn && !tagLater && calfTag.isBlank() -> error = "Type the calf tag number."
                kind == Kind.CALVED && !stillborn && !tagLater && tagTaken(herd.animals, calfTag) -> askDuplicate = true
                else -> store()
            }
        }
    }
    if (askDuplicate) Confirm("Tag ${calfTag.trim()} is already used. Save anyway?", "Save", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
}

private const val LAST_BACKUP = "lastBackup"
private fun Context.prefs() = getSharedPreferences("app", Context.MODE_PRIVATE)

private fun Context.writeText(uri: Uri, text: String): Boolean = runCatching {
    contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
}.isSuccess

@Composable
fun BackupScreen(herd: Herd, nav: Nav, write: Write) {
    val context = LocalContext.current
    var last by remember { mutableStateOf(context.prefs().getString(LAST_BACKUP, null)) }
    var loaded by remember { mutableStateOf<Herd?>(null) }
    fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (context.writeText(uri, toBackup(herd))) {
            last = LocalDate.now().toString()
            context.prefs().edit().putString(LAST_BACKUP, last).apply()
            say("Backup saved.")
        } else say("COULD NOT SAVE the backup.")
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) say(if (context.writeText(uri, toCsv(herd))) "Spreadsheet saved." else "COULD NOT SAVE.")
    }
    val saveSpending = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) say(if (context.writeText(uri, expensesCsv(herd))) "Spreadsheet saved." else "COULD NOT SAVE.")
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        loaded = runCatching {
            fromBackup(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        }.getOrNull()
        if (loaded == null) say("That file is not a cattle backup. Nothing was changed.")
    }

    Page("Backup", nav.back) {
        Body("Save a copy of your records somewhere safe, like Google Drive.")
        Body("Last backup: " + (last?.let { nice(it) } ?: "never"))
        BigButton("Save a backup", primary = true) { saveBackup.launch("cattle-backup-${LocalDate.now()}.json") }
        BigButton("Save cattle spreadsheet") { saveCsv.launch("cattle-${LocalDate.now()}.csv") }
        BigButton("Save expenses spreadsheet") { saveSpending.launch("expenses-${LocalDate.now()}.csv") }
        BigButton("Load a backup") { load.launch(arrayOf("*/*")) }
    }
    loaded?.let { new ->
        Confirm(
            "Replace everything on this phone (${herd.animals.size} animals) with this backup (${new.animals.size} animals)?",
            "Replace", { loaded = null },
        ) {
            write { replaceAll(new) }
            loaded = null
            nav.home()
        }
    }
}
