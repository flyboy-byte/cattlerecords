package com.flyboybyte.cattlerecords

// Two herd books typed in apart, made into one when a phone joins. The same cow has a different id in each,
// so she is recognised the way he would: tag color and number, or a milk cow's name.

private fun sameYear(a: Animal, b: Animal) = a.born.isBlank() || b.born.isBlank() || a.born.take(4) == b.born.take(4)

private fun looksSame(a: Animal, b: Animal) = sameYear(a, b) && when {
    a.tag.isNotBlank() && b.tag.isNotBlank() -> a.color == b.color && a.tag.equals(b.tag, ignoreCase = true)
    else -> a.milk && b.milk && a.name.isNotBlank() && a.name.equals(b.name, ignoreCase = true)
}

/**
 * Everything in [theirs] (the shared records) plus what only [mine] knows. For a cow in both, the shared details
 * stand and mine fill the blanks; sold or died on either side counts.
 */
fun merge(mine: Herd, theirs: Herd): Herd {
    val match = mutableMapOf<String, String>() // my id -> their id
    val free = theirs.animals.associateBy { it.id }.toMutableMap()
    fun pair(a: Animal, b: Animal) {
        match[a.id] = b.id
        free.remove(b.id)
    }
    // The same record (a phone joining again) before any look-alike can claim it.
    mine.animals.forEach { a -> free[a.id]?.let { pair(a, it) } }
    mine.animals.filter { it.id !in match }.forEach { a ->
        // A number gets reused after a sale, so prefer the one that is still here, or gone, like mine.
        free.values.filter { looksSame(a, it) }
            .minByOrNull { if ((it.status == Status.HERE) == (a.status == Status.HERE)) 0 else 1 }
            ?.let { pair(a, it) }
    }
    // Calves not tagged yet: same mother, same day, same sex.
    mine.animals.filter { it.id !in match && it.tag.isBlank() && it.name.isBlank() && it.born.isNotBlank() }.forEach { a ->
        val mom = a.motherId?.let { match[it] } ?: return@forEach
        free.values.find { it.tag.isBlank() && it.name.isBlank() && it.motherId == mom && it.born == a.born && it.sex == a.sex }
            ?.let { pair(a, it) }
    }

    fun id(old: String) = match[old] ?: old
    val animals = theirs.animals.associateBy { it.id }.toMutableMap()
    mine.animals.forEach { a ->
        val t = match[a.id]?.let { animals.getValue(it) }
        val mother = a.motherId?.let(::id)
        if (t == null) animals[a.id] = a.copy(motherId = mother)
        else animals[t.id] = t.copy(
            tag = t.tag.ifBlank { a.tag },
            color = if (t.tag.isBlank() && a.tag.isNotBlank()) a.color else t.color,
            name = t.name.ifBlank { a.name },
            sex = t.sex.ifBlank { a.sex },
            born = t.born.ifBlank { a.born },
            a2 = t.a2.ifBlank { a.a2 },
            motherId = t.motherId ?: mother,
            status = if (t.status == Status.HERE) a.status else t.status,
            milk = t.milk || a.milk,
        )
    }

    fun what(e: Event) = listOf(e.animalId, e.kind, e.date, e.calfTag, e.note, e.sire, e.stillborn)
    val had = theirs.events.map(::what).toSet()
    val events = mine.events.map { it.copy(animalId = id(it.animalId)) }
        .filter { e -> theirs.events.none { it.id == e.id } && what(e) !in had }
    val bull = mine.bull.filter { b -> theirs.bull.none { it.id == b.id || it.dateIn == b.dateIn } }
    val tasks = mine.tasks.filter { t -> theirs.tasks.none { it.id == t.id || it.text.trim().equals(t.text.trim(), true) } }
    // Pastures are the same one if called the same; where the shared records put a cow stands.
    val field = mine.pastures.associate { p ->
        p.id to (theirs.pastures.find { it.id == p.id || it.name.trim().equals(p.name.trim(), true) }?.id ?: p.id)
    }
    val pastures = theirs.pastures + mine.pastures.filter { field[it.id] == it.id && theirs.pastures.none { t -> t.id == it.id } }
    val placed = theirs.stays.map { it.id }.toSet()
    val stays = mine.stays.map { it.copy(id = id(it.id), pastureId = field[it.pastureId] ?: it.pastureId) }.filter { it.id !in placed }
    // A drawing or a pasture's size follows the pasture; what the shared records already have stands.
    val drawn = theirs.plots.map { it.id }.toSet()
    val plots = mine.plots.map { it.copy(id = field[it.id] ?: it.id) }.filter { it.id !in drawn }
    val moved = theirs.moves.map { it.id }.toSet()
    val moves = mine.moves.filter { it.id !in moved }
        .map { it.copy(fromId = field[it.fromId] ?: it.fromId, toId = field[it.toId] ?: it.toId) }
    val binned = theirs.trash.map { it.id }.toSet()
    return Herd(
        animals.values.toList(), theirs.events + events, theirs.bull + bull, tasks = theirs.tasks + tasks,
        pastures = pastures, stays = theirs.stays + stays,
        plots = theirs.plots + plots, moves = theirs.moves + moves, trash = theirs.trash + mine.trash.filter { it.id !in binned },
    )
}
