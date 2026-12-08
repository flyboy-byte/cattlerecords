package com.flyboybyte.cattlerecords

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

// Cow records: the herd as a family tree, getting it in, matching calves, and adding this year's calf.

private fun day(iso: String) = margin(iso).replace("\n", " ")

/** The main screen. One line per mama cow; open one like a folder to see who came from her. */
@Composable
fun RecordsScreen(herd: Herd, nav: Nav) {
    val today = LocalDate.now()
    var query by rememberSaveable { mutableStateOf("") }
    // How many years back the page is turned, so "this year" stays this year after New Year.
    var back by rememberSaveable { mutableIntStateOf(0) }
    val first = minOf(herd.firstCalvingYear() ?: today.year, today.year)
    val year = maxOf(today.year - back, first)
    val past = year < today.year
    val mamas = if (past) herd.mamasIn(year) else herd.mamas(year)
    val calved = mamas.count { herd.calving(it, year) != null }
    val rest = herd.animals.filter { it.status == Status.HERE && !it.milk && it !in mamas && herd.mother(it) !in mamas }.sortedWith(byTag)

    if (herd.animals.isEmpty()) {
        Page("Cow Records", bottom = { Tabs("home", nav) }) {
            UpdateBanner()
            Body("No cows yet.")
            BigButton("Add cows", primary = true) { nav.go("quickadd") }
        }
        return
    }

    Page(
        "Cow Records",
        bottom = { Tabs("home", nav) },
        action = { AddButton { nav.go("quickadd") } },
    ) {
        UpdateBanner()
        if (Sync.clashes.isNotEmpty()) BigButton(
            if (Sync.clashes.size == 1) "Check 1 change from sharing" else "Check ${Sync.clashes.size} changes from sharing",
            color = Danger,
        ) { nav.go("clashes") }
        val count = "$year · $calved of ${mamas.size} calved"
        if (first == today.year) Text(count, color = Soft, fontSize = 20.sp)
        else YearTurner(
            count,
            earlier = if (year > first) ({ back = today.year - year + 1 }) else null,
            later = if (past) ({ back = today.year - year - 1 }) else null,
        )
        TagField("Find tag number", query, { query = it })
        if (query.isNotBlank()) {
            // Everything, including sold and dead.
            val hits = herd.animals.filter { "${it.tag} ${it.name}".contains(query.trim(), ignoreCase = true) }.sortedWith(byTag)
            if (hits.isEmpty()) Body("No cattle found.")
            Column { hits.forEach { a -> AnimalRow(a, a.color + " tag") { nav.go("animal/${a.id}") } } }
            return@Page
        }
        Column {
            Row(Modifier.fillMaxWidth()) {
                Text("COW", Modifier.weight(1f), color = Red, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("CALF BORN", color = Red, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(thickness = 2.dp, color = Ink)

            @Composable
            fun Line(a: Animal, depth: Int, path: String, seen: Set<String>, rails: List<Boolean> = emptyList()) {
                // A past year is just who calved; the family tree belongs to today.
                val calves = if (past) emptyList() else herd.calvesOf(a.id).filter { it.id !in seen }
                TreeRow(
                    herd, a, depth, rails,
                    onRow = { nav.go("animal/${a.id}") },
                    onTag = { nav.go("animal/${a.id}") },
                ) {
                    if (depth == 0) {
                        val had = herd.calving(a, year)
                        if (had == null && past) {
                            Text("no calf", color = Soft, fontSize = 17.sp)
                        } else if (had == null) {
                            Text(
                                "+ calf",
                                Modifier.testTag("calf-${a.color}-${a.tag}").border(2.dp, Red, Square).clickable { nav.go("calf/${a.id}") }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                color = Red, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            )
                        } else {
                            val what = had.calves.map { it.label } + List(had.dead) { "✚ dead" }
                            Column(horizontalAlignment = Alignment.End) {
                                // The year is already at the top of the page.
                                Text(margin(had.date).substringBefore("\n"), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Text(what.joinToString(", "), color = Soft, fontSize = 16.sp)
                            }
                        }
                    } else if (a.born.isNotBlank()) {
                        Text(day(a.born), fontSize = 17.sp, textAlign = TextAlign.End)
                    }
                }
                // Her whole line, always showing. A second calf goes in from her own page.
                val above = if (rails.size == depth) rails else List(depth) { false }
                calves.asReversed().let { newest ->
                    newest.forEachIndexed { i, calf -> Line(calf, depth + 1, "$path/${calf.id}", seen + a.id, above + (i < newest.lastIndex)) }
                }
            }

            // One stack per tag color once there is more than one; folding the others away is how he picks one.
            val stacks = mamas.groupBy { it.color }
            stacks.forEach { (color, cows) ->
                val shut = stacks.size > 1 && color in Settings.folded
                if (stacks.size > 1) ColorStack(color, cows.size, shut) { Settings.fold(color) }
                if (!shut) cows.forEach { Line(it, 0, it.id, emptySet()) }
            }
            if (!past && rest.isNotEmpty()) {
                Text(
                    "Steers, bulls and others · ${rest.size}",
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    fontSize = 19.sp, fontWeight = FontWeight.Bold,
                )
                rest.forEach { Line(it, 1, "other/${it.id}", emptySet()) }
            }
        }
    }
}

/** How far each generation steps in. */
private const val STEP = 26

@Composable
private fun TreeRow(
    herd: Herd, a: Animal, depth: Int,
    /**
     * One per step in from the margin: does that line carry on below this row? The last is this animal's own branch.
     * Shorter than [depth] means it hangs off no cow, so nothing is drawn.
     */
    rails: List<Boolean>,
    onRow: () -> Unit, onTag: () -> Unit, end: @Composable () -> Unit,
) {
    val steps = minOf(depth, 3)
    val gone = a.status != Status.HERE
    val branches = if (rails.size == depth) rails.takeLast(steps) else emptyList()
    val ink = Soft
    // The lines are drawn outside the fading, so one sold calf doesn't break its mother's line.
    val lines = Modifier.drawBehind {
        branches.forEachIndexed { i, carriesOn ->
            val x = (i * STEP + STEP / 2).dp.toPx()
            val own = i == branches.lastIndex
            val middle = 34.dp.toPx()
            if (carriesOn) drawLine(ink, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            else if (own) drawLine(ink, Offset(x, 0f), Offset(x, middle), 2.dp.toPx())
            if (own) drawLine(ink, Offset(x, middle), Offset((steps * STEP + 8).dp.toPx(), middle), 2.dp.toPx())
        }
    }
    Column(lines.alpha(if (gone) 0.5f else 1f)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onRow).padding(start = (steps * STEP).dp).heightIn(min = 68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(8.dp))
            EarTag(a.label, a.color, modifier = Modifier.testTag("tag-${a.color}-${a.tag}").clickable(onClick = onTag))
            val calves = herd.calvesOf(a.id).size
            val info = listOfNotNull(
                if (gone) (if (a.status == Status.SOLD) "$ sold" else "✚ died") else null,
                if (a.milk) "milk" else null,
                if (depth > 0 && a.sex.isNotBlank()) (if (a.sex == "Heifer") "♀ " else "♂ ") + a.sex.lowercase() else null,
                if (calves > 0) {
                    val star = if (!gone && everyYearSince(herd.births(a), LocalDate.now().year) != null) "★ " else ""
                    "$star$calves ${if (calves == 1) "calf" else "calves"}"
                } else null,
            ).joinToString(" · ")
            Text(info, Modifier.weight(1f).padding(horizontal = 8.dp), color = Soft, fontSize = 16.sp)
            end()
        }
        Rule()
    }
}

/** Ear tags in a grid, for picking by sight. */
@Composable
fun TagBoard(animals: List<Animal>, faded: Set<String> = emptySet(), chosen: Set<String> = emptySet(), onPick: (Animal) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        animals.chunked(4).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { a ->
                    Box(
                        Modifier.weight(1f).testTag("pick-${a.color}-${a.tag}")
                            .border(if (a.id in chosen) 4.dp else 0.dp, if (a.id in chosen) Ink else Paper, Square)
                            .alpha(if (a.id in faded) 0.25f else 1f).clickable { onPick(a) }.padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) { EarTag(a.label, a.color, modifier = Modifier.fillMaxWidth()) }
                }
                repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The ten tag colors, named so they can't be mistaken. */
@Composable
fun ColorBoard(picked: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TAG_COLORS.chunked(5).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { color ->
                    Box(
                        Modifier.weight(1f).height(56.dp).background(tagPaint(color), Square)
                            .border(if (color == picked) 5.dp else 1.dp, Ink, Square).clickable { onPick(color) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(color, color = tagInk(color), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * One cow after another: type the number, Save, type the next. Color and kind stay put until changed, so a run of
 * mixed-up numbers is just the digits and Save.
 */
@Composable
fun QuickAddScreen(herd: Herd, nav: Nav, write: Write) {
    // The color most of the herd wears is the best guess.
    val usual = herd.animals.filter { !it.milk }.groupingBy { it.color }.eachCount().maxByOrNull { it.value }?.key ?: TAG_COLORS.first()
    var color by rememberSaveable { mutableStateOf(usual) }
    var type by rememberSaveable { mutableStateOf("Cow") }
    var tag by rememberSaveable { mutableStateOf("") }
    var colors by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var added by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    // Held here too, so a quick second number is checked before the database has caught up.
    var last by remember { mutableStateOf<Animal?>(null) }

    fun store() {
        val animal = Animal(tag = tag, color = color, type = type)
        write { save(animal) }
        added = ArrayList(added + animal.id)
        last = animal
        tag = ""
    }

    fun trySave() {
        when {
            tag.isBlank() -> error = "Type the number."
            tagTaken(herd.animals + listOfNotNull(last), tag, color) -> askDuplicate = true
            else -> store()
        }
    }

    Page(
        "Add cows",
        nav.back,
        bottom = {
            if (error.isNotBlank()) Banner(error, WarnColor)
            Keypad(
                onDigit = { if (tag.length < 6) tag += it; error = "" },
                onErase = { tag = tag.dropLast(1) },
                onSave = ::trySave,
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EarTag(tag.ifBlank { "?" }, color, big = true)
            BigButton("$color tag  ›", Modifier.padding(start = 16.dp).weight(1f)) { colors = !colors }
        }
        if (colors) ColorBoard(color) { color = it; colors = false }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Cow", "Heifer", "Steer", "Bull").forEach { BigButton(it, Modifier.weight(1f), primary = it == type) { type = it } }
        }
        val newest = added.lastOrNull()?.let { herd.animal(it) }
        if (newest != null) {
            Banner("Added ${newest.color.lowercase()} ${newest.tag} · ${added.size} so far", InfoColor)
            Link("Take ${newest.tag} back out") {
                added = ArrayList(added.dropLast(1))
                last = null
                write { erase(newest, null) }
            }
        }
        Link("Name, birth date, mother or letters") { nav.go("add") }
    }
    if (askDuplicate) Confirm("A ${color.lowercase()} $tag is already in the herd. Add another?", "Add", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
}

/** Tap a mother, then tap her calves. Each tap is saved at once; tap again to take it back. */
@Composable
fun MatchScreen(herd: Herd, nav: Nav, write: Write) {
    var momId by rememberSaveable { mutableStateOf<String?>(null) }
    var tapped by rememberSaveable { mutableStateOf(listOf<String>()) }
    val here = herd.animals.filter { it.status == Status.HERE && !it.milk }.sortedWith(byTag)
    val mom = momId?.let(herd::animal)
    val matched = here.count { herd.mother(it) != null }

    fun toggle(child: Animal, mother: Animal) {
        val changed = child.copy(motherId = if (child.motherId == mother.id) null else mother.id)
        // A calf moved off its mother takes its birth record with it, so her history stays true.
        val birth = herd.birthOf(child)
        write { fix(changed, null, birth) }
    }

    if (mom == null) {
        Page("Match calves", nav.back, bottom = { BigButton("Done for now", primary = true) { nav.home() } }) {
            Body("$matched of ${here.size} have a mother.")
            Heading("Tap a mother")
            TagBoard(here.filter { it.female }) {
                momId = it.id
                tapped = emptyList()
            }
        }
        return
    }
    val children = herd.calvesOf(mom.id)
    val line = herd.ancestors(mom).map { it.id }.toSet()
    // Her own mother and grandmothers can't also be her calves.
    val choices = here.filter { it.id != mom.id && it.id !in line }
    Page(
        "Match calves",
        back = { momId = null },
        bottom = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Undo", Modifier.weight(1f)) {
                    val last = tapped.lastOrNull()?.let(herd::animal)
                    if (last != null) {
                        // Always unlink: flipping could put it back if the screen hadn't caught up yet.
                        val unlinked = last.copy(motherId = null)
                        val birth = herd.birthOf(last)
                        write { fix(unlinked, null, birth) }
                        tapped = tapped.dropLast(1)
                    }
                }
                BigButton("Next mother", Modifier.weight(2f), primary = true) { momId = null }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth().border(2.dp, Ink, Square).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            EarTag(mom.label, mom.color, big = true)
            Text("is the mother of…", Modifier.padding(start = 14.dp), fontSize = 20.sp)
        }
        Body(if (children.isEmpty()) "Tap tags below." else children.joinToString(", ") { herd.nameOf(it) })
        // Calves already matched to another cow are faded; fix those from the calf itself.
        val taken = choices.filter { it.motherId != null && it.motherId != mom.id && herd.mother(it) != null }.map { it.id }.toSet()
        TagBoard(choices, faded = taken, chosen = children.map { it.id }.toSet()) {
            if (it.id !in taken) {
                toggle(it, mom)
                tapped = if (it.motherId == mom.id) tapped - it.id else tapped + it.id
            }
        }
    }
}

/** This year's calf in a few taps: number, heifer or steer, save. The date is already today. */
@Composable
fun CalfScreen(herd: Herd, mother: Animal, nav: Nav, write: Write) {
    // Start on the color of the last calf born, which is usually this year's color.
    val usual = herd.animals.filter { it.motherId != null && it.born.isNotBlank() }.maxByOrNull { it.born }?.color ?: mother.color
    var color by rememberSaveable { mutableStateOf(usual) }
    var tag by rememberSaveable { mutableStateOf("") }
    var sex by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var dead by rememberSaveable { mutableStateOf(false) }
    var later by rememberSaveable { mutableStateOf(false) }
    var keep by rememberSaveable { mutableStateOf(true) } // they usually stay to milk
    var colors by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var askDuplicate by rememberSaveable { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    fun store() {
        if (done) return
        done = true
        val number = if (dead || later) "" else tag
        val calf = if (dead) null else Animal(tag = number, color = color, type = "Calf", sex = sex, born = date, motherId = mother.id,
            milk = mother.milk && keep && sex == "Heifer",
        )
        val event = Event(animalId = mother.id, kind = Kind.CALVED, date = date, calfTag = number, stillborn = dead)
        val grown = if (mother.type == "Cow") null else mother.copy(type = "Cow")
        write { record(event, listOfNotNull(calf, grown)) }
        nav.back()
    }

    fun trySave() {
        when {
            !dead && !later && tag.isBlank() -> error = "Type the calf's number."
            !dead && sex.isBlank() -> error = "Tap Heifer or Steer."
            !dead && !later && tagTaken(herd.animals, tag, color) -> askDuplicate = true
            else -> store()
        }
    }

    Page(
        "Calf for ${herd.nameOf(mother)}",
        nav.back,
        bottom = {
            if (error.isNotBlank()) Banner(error, WarnColor)
            if (!dead && !later) {
                Keypad(
                    onDigit = { if (tag.length < 6) tag += it; error = "" },
                    onErase = { tag = tag.dropLast(1) },
                    onSave = ::trySave,
                )
            } else BigButton("Save", primary = true) { trySave() }
        },
    ) {
        if (!dead) {
            if (!later) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EarTag(tag.ifBlank { "?" }, color, big = true)
                    BigButton("$color tag  ›", Modifier.padding(start = 16.dp).weight(1f)) { colors = !colors }
                }
                if (colors) ColorBoard(color) { color = it; colors = false }
            }
            Choices(listOf("Heifer", "Steer"), sex) { sex = it; error = "" }
            if (mother.milk && sex == "Heifer") Check("Keep her to milk", keep) { keep = it }
        }
        DateField("Born", date) { date = it }
        if (!dead) Check("Tag it later", later) { later = it; error = "" }
        Check("Born dead", dead) { dead = it; error = "" }
    }
    if (askDuplicate) Confirm("A ${color.lowercase()} $tag is already in the herd. Save anyway?", "Save", { askDuplicate = false }) {
        askDuplicate = false
        store()
    }
}

/** Our own number pad: big, always in the same place, with Save on it. */
@Composable
private fun Keypad(onDigit: (String) -> Unit, onErase: () -> Unit, onSave: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "Save")).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { key ->
                    val save = key == "Save"
                    Surface(
                        onClick = { if (save) onSave() else if (key == "⌫") onErase() else onDigit(key) },
                        modifier = Modifier.weight(1f).height(56.dp).testTag("key-$key"),
                        color = if (save) Ink else Paper, contentColor = if (save) Paper else Ink,
                        shape = Square, border = androidx.compose.foundation.BorderStroke(2.dp, Ink),
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(key, fontSize = if (save) 21.sp else 26.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

/** Everything that matters less than tags and dates. */
@Composable
fun MoreScreen(herd: Herd, nav: Nav) {
    Page("More", bottom = { Tabs("more", nav) }) {
        BigButton("Calendar") { nav.go("calendar") }
        BigButton("Year at a glance") { nav.go("year") }
        BigButton("To-do list" + herd.tasks.count { !it.done }.let { if (it > 0) " ($it)" else "" }) { nav.go("todo") }
        BigButton("Sold cows") { nav.go("past") }
        Heading("Working the herd")
        BigButton("Preg check day") { nav.go("pregday") }
        BigButton("Count the herd") { nav.go("count") }
        BigButton("Note for several") { nav.go("notemany") }
        Heading("The rest")
        BigButton("Match calves to mothers") { nav.go("match") }
        BigButton("Bull") { nav.go("bull") }
        BigButton("Settings") { nav.go("settings") }
        BigButton("Feedback") { nav.go("feedback") }
    }
}

/** Grandmother down to this animal, on one cow's page. */
@Composable
fun FamilyLine(line: List<Animal>, current: String, nav: Nav) {
    val herd = LocalHerd.current
    Column(Modifier.fillMaxWidth().border(2.dp, Ink, Square).padding(horizontal = 6.dp)) {
        line.forEachIndexed { depth, a ->
            Box(Modifier.background(if (a.id == current) InfoColor else Paper)) {
                TreeRow(herd, a, depth, List(depth) { false }, onRow = { nav.go("animal/${a.id}") }, onTag = { nav.go("animal/${a.id}") }) {
                    if (a.born.isNotBlank()) Text(day(a.born), fontSize = 17.sp)
                }
            }
        }
    }
}
