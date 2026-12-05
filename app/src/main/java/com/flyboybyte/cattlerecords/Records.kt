package com.flyboybyte.cattlerecords

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

// Pure record rules. Dates are ISO strings (yyyy-MM-dd), which also sort correctly.

const val GESTATION_DAYS = 283L
val TYPES = listOf("Cow", "Heifer", "Bull", "Steer", "Calf")

enum class Status { HERE, SOLD, DIED }

enum class Kind(val button: String, val past: String, val femaleOnly: Boolean = false) {
    TREATED("Gave medicine", "Medicine"),
    WEIGHED("Weighed", "Weight"),
    BRED("Bred", "Bred", true),
    CALVED("Had a calf", "Calved", true),
    OPEN("Not pregnant", "Not pregnant", true),
    NOTE("Note", "Note"),
    SOLD("Sold", "Sold"),
    DIED("Died", "Died");

    fun appliesTo(type: String) = !femaleOnly || type == "Cow" || type == "Heifer"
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
)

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
)

data class Herd(val animals: List<Animal> = emptyList(), val events: List<Event> = emptyList()) {
    fun animal(id: String) = animals.find { it.id == id }
    fun eventsFor(id: String) = events.filter { it.animalId == id }.sortedByDescending { it.date }
}

/** From the latest breeding, unless a later calving or "not pregnant" closed it. */
fun dueDate(events: List<Event>): LocalDate? {
    val bred = events.filter { it.kind == Kind.BRED }.maxByOrNull { it.date } ?: return null
    val closed = events.any { (it.kind == Kind.CALVED || it.kind == Kind.OPEN) && it.date >= bred.date }
    return if (closed) null else LocalDate.parse(bred.date).plusDays(GESTATION_DAYS)
}

/** Last day of a medicine withdrawal that is still running. */
fun holdUntil(events: List<Event>, today: LocalDate): LocalDate? =
    events.filter { it.kind == Kind.TREATED && it.holdDays > 0 }
        .map { LocalDate.parse(it.date).plusDays(it.holdDays.toLong()) }
        .filter { !it.isBefore(today) }
        .maxOrNull()

fun tagTaken(animals: List<Animal>, tag: String, exceptId: String? = null) =
    animals.any { it.id != exceptId && it.status == Status.HERE && it.tag.equals(tag.trim(), ignoreCase = true) }

/** Numeric tags in number order (9 before 10), then the rest. */
val byTag: Comparator<Animal> = compareBy({ it.tag.toLongOrNull() ?: Long.MAX_VALUE }, { it.tag.lowercase() })
