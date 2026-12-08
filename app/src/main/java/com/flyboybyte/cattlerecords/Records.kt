package com.flyboybyte.cattlerecords

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

// Pure record rules. Dates are ISO strings (yyyy-MM-dd), which also sort correctly.

const val GESTATION_DAYS = 283L
const val DRY_DAYS = 60L
val TYPES = listOf("Cow", "Heifer", "Bull", "Steer", "Calf")
/** Ear tag colors, in the order the herd sorts. Color plus number is what identifies an animal. */
val TAG_COLORS = listOf("Yellow", "Orange", "Red", "Pink", "Purple", "Blue", "Green", "White", "Black", "Brown")
const val MAX_IMPORT = 300

enum class Status { HERE, SOLD, DIED }

/** Medicine and weights are no longer logged (2026-12-05). The kinds stay so old records still load. */
val Kind.retired get() = this == Kind.TREATED || this == Kind.WEIGHED

enum class Kind(val button: String, val past: String, val femaleOnly: Boolean = false, val milkOnly: Boolean = false) {
    TREATED("Gave medicine", "Medicine"),
    WEIGHED("Weighed", "Weight"),
    HEAT("Heat", "In heat", true, true),
    BRED("Bred", "Bred", true),
    CALVED("Had a calf", "Calved", true),
    PREGNANT("Preg check: yes", "Pregnant", true),
    OPEN("Preg check: no", "Not pregnant", true),
    DRY("Dried off", "Dried off", true, true),
    NOTE("Note", "Note"),
    SOLD("Sold", "Sold"),
    DIED("Died", "Died");

    fun appliesTo(animal: Animal) = (!femaleOnly || animal.female) && (!milkOnly || animal.milk)
}

fun newId() = UUID.randomUUID().toString()

@Entity(tableName = "animals")
data class Animal(
    @PrimaryKey val id: String = newId(),
    val tag: String,
    val name: String = "",
    val type: String = "Cow",
    val sex: String = "",
    val born: String = "",
    val motherId: String? = null,
    val status: Status = Status.HERE,
    val milk: Boolean = false,
    val color: String = "Yellow",
    /** A2 milk test result: "A2A2", "A1A2", "A1A1", or blank for not tested. */
    val a2: String = "",
) {
    val female get() = type == "Cow" || type == "Heifer" || (type == "Calf" && sex == "Heifer")
    /** Milk cows go by name; everyone else by tag number. */
    val named get() = milk && name.isNotBlank()
    val label get() = if (named) name else tag.ifBlank { "No tag" }
}

/** One stretch with the bull out. A blank dateOut means he is still in. */
@Entity(tableName = "bull")
data class BullStint(@PrimaryKey val id: String = newId(), val dateIn: String, val dateOut: String = "")

/** Something he typed to remember. */
@Entity(tableName = "tasks")
data class Task(@PrimaryKey val id: String = newId(), val text: String, val done: Boolean = false, val created: String = "")

@Entity(tableName = "pastures")
data class Pasture(
    @PrimaryKey val id: String = newId(), val name: String,
    /** The day the last animal left; blank while some are on it, or if none ever were. */
    val emptied: String = "",
)

/** Where one animal is. The id is the animal's, so it is only ever in one place and the newest move wins. */
@Entity(tableName = "stays")
data class Stay(@PrimaryKey val id: String, val pastureId: String, val since: String)

/**
 * What is drawn on the map, and how big a pasture is. A pasture's plot has the pasture's id; a creek, road or house has
 * its own. [points] is "x,y x,y …" on a sheet 1000 wide and [MAP_HEIGHT] tall: a drawing, not a place on earth.
 * Kept apart from the pasture so an older phone editing a pasture can't wipe it.
 */
@Entity(tableName = "plots")
data class Plot(@PrimaryKey val id: String = newId(), val kind: String = "pasture", val acres: String = "", val points: String = "")

const val MAP_HEIGHT = 1300

/** One lot of cows walked from one place to another. A blank id means no pasture; -1 means not known. */
@Entity(tableName = "moves")
data class Move(
    @PrimaryKey val id: String = newId(), val date: String, val fromId: String = "", val toId: String, val head: Int,
    val grazed: Int = -1, val rested: Int = -1,
)

/** A deleted animal and what went with it, kept [KEEP_DELETED] days so it can be put back. The id is the animal's. */
@Entity(tableName = "trash")
data class Trash(@PrimaryKey val id: String, val date: String, val data: String)

const val KEEP_DELETED = 30L

@Entity(tableName = "expenses")
data class Expense(@PrimaryKey val id: String = newId(), val date: String, val cents: Long, val what: String)

@Entity(
    tableName = "events",
    foreignKeys = [ForeignKey(Animal::class, ["id"], ["animalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("animalId")],
)
data class Event(
    @PrimaryKey val id: String = newId(),
    val animalId: String,
    val kind: Kind,
    val date: String,
    val medicine: String = "",
    val holdDays: Int = 0,
    val weight: String = "",
    val price: String = "",
    val calfTag: String = "",
    val note: String = "",
    val sire: String = "",
    val stillborn: Boolean = false,
)

data class Calving(val date: String, val calves: List<Animal>, val dead: Int)

/** One time she calved: more than one calf means twins. */
data class Birth(val date: String, val calves: List<Animal>, val dead: Int, val sinceLast: Long?)

/** The counts for one year's page. */
data class YearCount(val born: Int, val heifers: Int, val steers: Int, val dead: Int, val kept: Int, val sold: Int, val died: Int)

data class Herd(
    val animals: List<Animal> = emptyList(),
    val events: List<Event> = emptyList(),
    val bull: List<BullStint> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val pastures: List<Pasture> = emptyList(),
    val stays: List<Stay> = emptyList(),
    val plots: List<Plot> = emptyList(),
    val moves: List<Move> = emptyList(),
    val trash: List<Trash> = emptyList(),
) {
    fun plot(id: String) = plots.find { it.id == id }
    fun history(p: Pasture) = moves.filter { it.fromId == p.id || it.toId == p.id }.sortedByDescending { it.date }
    /** Deleted ones that can still be put back, newest first. */
    fun deleted(today: LocalDate = LocalDate.now()) =
        trash.filter { it.date >= today.minusDays(KEEP_DELETED).toString() }.sortedByDescending { it.date }

    fun pastureOf(a: Animal): Pasture? = stays.find { it.id == a.id }?.let { s -> pastures.find { it.id == s.pastureId } }

    /** Who is standing on it: sold and dead ones have left. */
    fun on(p: Pasture): List<Animal> {
        val here = stays.filter { it.pastureId == p.id }.map { it.id }.toSet()
        return animals.filter { it.id in here && it.status == Status.HERE }.sortedWith(byTag)
    }

    /** "9 head · 12 days", counted from the first of them to arrive. */
    fun grazing(p: Pasture, today: LocalDate = LocalDate.now()): String {
        fun days(since: String) = runCatching { ChronoUnit.DAYS.between(LocalDate.parse(since), today) }.getOrNull()?.takeIf { it > 0 }
        fun said(n: Long) = if (n == 1L) "1 day" else "$n days"
        val here = on(p).map { it.id }.toSet()
        if (here.isEmpty()) return "empty" + (days(p.emptied)?.let { " ${said(it)}" } ?: "")
        val first = stays.filter { it.id in here }.minOf { it.since }
        return "${here.size} head" + (days(first)?.let { " · ${said(it)}" } ?: "")
    }

    fun animal(id: String) = animals.find { it.id == id }
    fun mother(a: Animal) = a.motherId?.let(::animal)

    fun calvesOf(id: String) = animals.filter { it.motherId == id }.sortedWith(compareBy<Animal> { it.born }.then(byTag))

    /** Her mother, grandmother and so on, oldest first. Stops if the records loop. */
    fun ancestors(a: Animal): List<Animal> {
        val line = mutableListOf<Animal>()
        var next = mother(a)
        while (next != null && next.id != a.id && line.none { it.id == next!!.id }) {
            line.add(0, next)
            next = mother(next)
        }
        return line
    }

    /** Everything down from one animal, depth first, with how many generations down it is. */
    fun family(root: Animal): List<Pair<Animal, Int>> {
        val seen = mutableSetOf<String>()
        fun walk(a: Animal, depth: Int): List<Pair<Animal, Int>> =
            if (!seen.add(a.id)) emptyList() else listOf(a to depth) + calvesOf(a.id).flatMap { walk(it, depth + 1) }
        return walk(root, 0)
    }

    /** The AI bull or straw behind this calf: the mother's last breeding about nine months before the birth. */
    fun sireOf(a: Animal): String {
        val mother = mother(a) ?: return ""
        val born = runCatching { LocalDate.parse(a.born) }.getOrNull() ?: return ""
        val range = born.minusDays(GESTATION_DAYS + 30).toString()..born.minusDays(GESTATION_DAYS - 30).toString()
        return eventsFor(mother.id).firstOrNull { it.kind == Kind.BRED && it.date in range }?.sire ?: ""
    }

    /** "12", or "green 12" once the herd has more than one color. */
    fun nameOf(a: Animal): String {
        if (a.named) return a.name
        val number = a.tag.ifBlank { a.name.ifBlank { return "untagged cow" } }
        return if (animals.map { it.color }.distinct().size > 1) "${a.color.lowercase()} $number" else number
    }

    /** The cows that get their own line: grown females still here. A kept heifer calf joins two years on. */
    fun mamas(year: Int): List<Animal> = animals.filter { a ->
        a.status == Status.HERE && a.female && !a.milk &&
            (a.type != "Calf" || (a.born.take(4).toIntOrNull() ?: year) <= year - 2)
    }.sortedWith(byTag)

    /** The cows on a past year's page: those who had a calf then, and grown ones who hadn't left yet. */
    fun mamasIn(year: Int): List<Animal> = animals.filter { a ->
        if (!a.female || a.milk) return@filter false
        val born = a.born.take(4).toIntOrNull() ?: if (a.type == "Calf") year else 0
        val left = if (a.status == Status.HERE) year
        else eventsFor(a.id).firstOrNull { it.kind == Kind.SOLD || it.kind == Kind.DIED }?.date?.take(4)?.toIntOrNull() ?: 0
        calving(a, year) != null || (born <= year - 2 && left >= year)
    }.sortedWith(byTag)

    /** The earliest year a beef cow has a calf written down. */
    fun firstCalvingYear(): Int? {
        val born = animals.filter { a -> mother(a)?.milk == false }.map { it.born }
        val dead = events.filter { it.kind == Kind.CALVED && it.stillborn && animal(it.animalId)?.milk == false }.map { it.date }
        return (born + dead).mapNotNull { it.take(4).toIntOrNull() }.minOrNull()
    }

    /** What she had in a year: her calves born then, and whether one was born dead. */
    fun calving(cow: Animal, year: Int): Calving? {
        val calves = calvesOf(cow.id).filter { it.born.startsWith("$year-") }
        val dead = eventsFor(cow.id).filter { it.kind == Kind.CALVED && it.stillborn && it.date.startsWith("$year-") }
        val date = (calves.map { it.born } + dead.map { it.date }).minOrNull() ?: return null
        return Calving(date, calves, dead.size)
    }

    /** Every time she calved that has a date, newest first. */
    fun births(cow: Animal): List<Birth> {
        val calves = calvesOf(cow.id).filter { it.born.isNotBlank() }.groupBy { it.born }
        val dead = eventsFor(cow.id).filter { it.kind == Kind.CALVED && it.stillborn }.groupingBy { it.date }.eachCount()
        val dates = (calves.keys + dead.keys).sorted()
        return dates.mapIndexed { i, date ->
            val since = dates.getOrNull(i - 1)?.let {
                runCatching { ChronoUnit.DAYS.between(LocalDate.parse(it), LocalDate.parse(date)) }.getOrNull()
            }
            Birth(date, calves[date].orEmpty(), dead[date] ?: 0, since)
        }.reversed()
    }

    fun yearCount(year: Int): YearCount {
        fun String.inYear() = startsWith("$year-")
        val born = animals.filter { it.born.inYear() && (it.motherId != null || it.type == "Calf") }
        val dead = events.count { it.kind == Kind.CALVED && it.stillborn && it.date.inYear() }
        fun left(kind: Kind) = events.filter { it.kind == kind && it.date.inYear() }.map { it.animalId }.distinct().size
        val heifers = born.filter { it.sex == "Heifer" || it.type == "Heifer" || it.type == "Cow" }
        val steers = born.count { it.sex == "Steer" || it.sex == "Bull" || it.type == "Steer" || it.type == "Bull" }
        return YearCount(born.size, heifers.size, steers, dead, heifers.count { it.status == Status.HERE }, left(Kind.SOLD), left(Kind.DIED))
    }

    /** The earliest year with anything to count. */
    fun firstYear(): Int? = (
        animals.filter { it.motherId != null || it.type == "Calf" }.map { it.born } +
            events.filter { it.kind == Kind.SOLD || it.kind == Kind.DIED || (it.kind == Kind.CALVED && it.stillborn) }.map { it.date }
        ).mapNotNull { it.take(4).toIntOrNull() }.minOrNull()

    /** The birth record that goes with a calf, so fixing the calf fixes the mother's history too. */
    fun birthOf(calf: Animal): Event? = calf.motherId?.let { mom ->
        events.find { it.animalId == mom && it.kind == Kind.CALVED && !it.stillborn && it.date == calf.born && it.calfTag == calf.tag }
    }

    fun eventsFor(id: String) = events.filter { it.animalId == id }.sortedByDescending { it.date }
}

/** The year a run of calving every single year began, if it is at least three long and still going. */
fun everyYearSince(births: List<Birth>, thisYear: Int): Int? {
    val years = births.mapNotNull { it.date.take(4).toIntOrNull() }.distinct()
    if (years.isEmpty() || years.first() < thisYear - 1) return null
    var run = 1
    while (run < years.size && years[run] == years[run - 1] - 1) run++
    return if (run >= 3) years[run - 1] else null
}

/** One run at getting her in calf: every AI since she last calved. */
data class Cycle(val first: String, val straw: String, val tries: Int, val result: String)

/** Newest first. [events] are one cow's. */
fun cycles(events: List<Event>): List<Cycle> {
    val done = mutableListOf<Cycle>()
    val bred = mutableListOf<Event>()
    var state = "waiting"
    fun close(result: String) {
        if (bred.isNotEmpty()) done += Cycle(bred.first().date, bred.lastOrNull { it.sire.isNotBlank() }?.sire.orEmpty(), bred.size, result)
        bred.clear()
        state = "waiting"
    }
    events.sortedBy { it.date }.forEach {
        when (it.kind) {
            Kind.BRED -> { bred += it; state = "waiting" }
            Kind.PREGNANT -> state = "pregnant"
            Kind.OPEN -> state = "open"
            Kind.CALVED -> close(it.date)
            else -> {}
        }
    }
    close(state)
    return done.reversed()
}

/** A beef calf crop, for setting years side by side. */
data class Crop(val year: Int, val cows: Int, val calves: Int, val lost: Int, val heifers: Int, val steers: Int, val first: String)

fun Herd.crops(thisYear: Int): List<Crop> {
    val from = minOf(firstCalvingYear() ?: thisYear, thisYear)
    return (thisYear downTo from).map { year ->
        val cows = if (year == thisYear) mamas(year) else mamasIn(year)
        val calves = animals.filter { it.born.startsWith("$year-") && mother(it)?.milk == false }
        val dead = events.filter { it.kind == Kind.CALVED && it.stillborn && it.date.startsWith("$year-") && animal(it.animalId)?.milk == false }
        Crop(
            year, cows.size, calves.size, dead.size, calves.count { it.sex == "Heifer" }, calves.count { it.sex == "Steer" },
            (calves.map { it.born } + dead.map { it.date }).minOrNull().orEmpty(),
        )
    }
}

/** From the latest breeding, unless a later calving, "not pregnant" or a new heat closed it. */
fun dueDate(events: List<Event>): LocalDate? {
    val bred = events.filter { it.kind == Kind.BRED }.maxByOrNull { it.date } ?: return null
    // A heat a few days after AI is the same heat; later than that means she didn't take.
    val repeat = LocalDate.parse(bred.date).plusDays(5).toString()
    val closed = events.any {
        ((it.kind == Kind.CALVED || it.kind == Kind.OPEN) && it.date >= bred.date) || (it.kind == Kind.HEAT && it.date > repeat)
    }
    return if (closed) null else LocalDate.parse(bred.date).plusDays(GESTATION_DAYS)
}

const val HEAT_CYCLE_DAYS = 21L
const val PREG_CHECK_DAYS = 35L

/** A date a milk cow needs him: what is coming, worked out from what he tapped. */
data class MilkDate(val date: LocalDate, val animal: Animal, val what: String)

fun milkDates(herd: Herd, today: LocalDate): List<MilkDate> = herd.animals
    .filter { it.milk && it.status == Status.HERE }
    .flatMap { cow ->
        val events = herd.eventsFor(cow.id)
        fun last(kind: Kind) = events.filter { it.kind == kind }.maxOfOrNull { it.date }
        val due = dueDate(events)
        // A heat watch that is well past just means she was missed; don't nag about it.
        fun watch(from: String) = LocalDate.parse(from).plusDays(HEAT_CYCLE_DAYS)
            .takeIf { !it.isBefore(today.minusDays(3)) }?.let { MilkDate(it, cow, "Watch for heat") }
        if (due != null) {
            val bred = last(Kind.BRED)!!
            val sure = (last(Kind.PREGNANT) ?: "") >= bred
            listOfNotNull(
                if (sure) null else watch(bred),
                // Dropped if still unanswered two months on, so it can't nag forever.
                LocalDate.parse(bred).plusDays(PREG_CHECK_DAYS).takeIf { !sure && !it.isBefore(today.minusDays(60)) }
                    ?.let { MilkDate(it, cow, "Preg check") },
                dryOffDate(cow, events)?.let { MilkDate(it, cow, "Dry off") },
                MilkDate(due, cow, "Calf due"),
            )
        } else {
            val heat = last(Kind.HEAT)
            listOfNotNull(heat?.takeIf { it >= (last(Kind.CALVED) ?: "") }?.let(::watch))
        }
    }
    .sortedWith(compareBy<MilkDate> { it.date }.thenBy(byTag) { it.animal })

fun tagTaken(animals: List<Animal>, tag: String, color: String = "Yellow", exceptId: String? = null) =
    tag.isNotBlank() && animals.any {
        it.id != exceptId && it.status == Status.HERE && it.color == color && it.tag.equals(tag.trim(), ignoreCase = true)
    }

/** By color, then numbers in number order (9 before 10), then the rest. */
val byTag: Comparator<Animal> = compareBy(
    { TAG_COLORS.indexOf(it.color) }, { it.tag.toLongOrNull() ?: Long.MAX_VALUE }, { it.tag.lowercase() },
)

/** When to stop milking: only milk cows with a due date who haven't been dried off since breeding. */
fun dryOffDate(animal: Animal, events: List<Event>): LocalDate? {
    val due = if (animal.milk) dueDate(events) else null
    if (due == null) return null
    val bred = events.filter { it.kind == Kind.BRED }.maxOf { it.date }
    return if (events.any { it.kind == Kind.DRY && it.date >= bred }) null else due.minusDays(DRY_DAYS)
}

fun isDry(events: List<Event>): Boolean {
    val dried = events.filter { it.kind == Kind.DRY }.maxOfOrNull { it.date } ?: return false
    return events.none { it.kind == Kind.CALVED && it.date >= dried }
}

/** Calves expected from one bull stint. No end while he is still in. */
data class Window(val first: LocalDate, val last: LocalDate?)

fun window(stint: BullStint) = Window(
    LocalDate.parse(stint.dateIn).plusDays(GESTATION_DAYS),
    stint.dateOut.ifBlank { null }?.let { LocalDate.parse(it).plusDays(GESTATION_DAYS) },
)

/** Windows still ahead of us (with two weeks' grace for late calves), earliest first. */
fun openWindows(stints: List<BullStint>, today: LocalDate) = stints.sortedBy { it.dateIn }
    .filter { s -> window(s).last?.let { !it.plusDays(14).isBefore(today) } ?: true }

/**
 * The bull window for one cow. Milk cows are AI bred, and a recorded AI date wins. A "not pregnant"
 * check after the bull went in, or a calf late enough to be his, closes it.
 */
fun bullWindow(animal: Animal, events: List<Event>, stints: List<BullStint>, today: LocalDate): Window? {
    if (animal.milk || !animal.female || animal.status != Status.HERE || dueDate(events) != null) return null
    return openWindows(stints, today).firstOrNull { s ->
        val earliestCalf = LocalDate.parse(s.dateIn).plusDays(GESTATION_DAYS - 30).toString()
        events.none { (it.kind == Kind.OPEN && it.date >= s.dateIn) || (it.kind == Kind.CALVED && it.date >= earliestCalf) }
    }?.let(::window)
}

/** "12 to 15" as tags; empty if backwards or more than [MAX_IMPORT] at once. */
fun tagRange(from: String, to: String): List<String> {
    val a = from.trim().toIntOrNull() ?: return emptyList()
    val b = to.trim().toIntOrNull() ?: return emptyList()
    return if (a < 0 || b < a || b - a >= MAX_IMPORT) emptyList() else (a..b).map { it.toString() }
}

fun details(e: Event) = listOfNotNull(
    e.medicine.ifBlank { null },
    e.weight.ifBlank { null }?.let { "$it lb" },
    if (e.holdDays > 0) "hold ${e.holdDays} days" else null,
    e.price.ifBlank { null }?.let { "$$it" },
    e.calfTag.ifBlank { null }?.let { "calf $it" },
    if (e.stillborn) "calf born dead" else null,
    e.sire.ifBlank { null }?.let { "bull/straw $it" },
    e.note.ifBlank { null },
).joinToString(" · ")
