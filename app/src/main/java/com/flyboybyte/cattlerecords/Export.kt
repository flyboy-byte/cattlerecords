package com.flyboybyte.cattlerecords

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

fun toBackup(herd: Herd): String = JSONObject()
    .put("version", 2)
    .put("animals", JSONArray(herd.animals.map { a ->
        JSONObject().put("id", a.id).put("tag", a.tag).put("name", a.name).put("type", a.type)
            .put("sex", a.sex).put("born", a.born).putOpt("motherId", a.motherId).put("status", a.status.name).put("milk", a.milk)
    }))
    .put("events", JSONArray(herd.events.map { e ->
        JSONObject().put("id", e.id).put("animalId", e.animalId).put("kind", e.kind.name).put("date", e.date)
            .put("medicine", e.medicine).put("holdDays", e.holdDays).put("weight", e.weight)
            .put("price", e.price).put("calfTag", e.calfTag).put("note", e.note)
            .put("sire", e.sire).put("stillborn", e.stillborn)
    }))
    .put("bull", JSONArray(herd.bull.map { JSONObject().put("id", it.id).put("dateIn", it.dateIn).put("dateOut", it.dateOut) }))
    .put("expenses", JSONArray(herd.expenses.map {
        JSONObject().put("id", it.id).put("date", it.date).put("cents", it.cents).put("what", it.what)
    }))
    .toString()

/** Throws on anything that isn't a complete backup, so a bad file never replaces good records. */
fun fromBackup(text: String): Herd {
    val root = JSONObject(text)
    val version = root.getInt("version")
    require(version == 1 || version == 2)
    fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    val animals = root.getJSONArray("animals").objects().map { o ->
        Animal(
            o.getString("id"), o.getString("tag"), o.optString("name"), o.getString("type"), o.optString("sex"),
            o.optString("born"), if (o.has("motherId")) o.getString("motherId") else null,
            Status.valueOf(o.getString("status")), o.optBoolean("milk"),
        )
    }
    val ids = animals.map { it.id }.toSet()
    val events = root.getJSONArray("events").objects().map { o ->
        Event(
            o.getString("id"), o.getString("animalId"), Kind.valueOf(o.getString("kind")),
            o.getString("date").also { LocalDate.parse(it) }, o.optString("medicine"), o.optInt("holdDays"),
            o.optString("weight"), o.optString("price"), o.optString("calfTag"), o.optString("note"), o.optString("sire"), o.optBoolean("stillborn"),
        )
    }
    require(events.all { it.animalId in ids })
    fun date(text: String) = text.also { LocalDate.parse(it) }
    // Version 1 backups predate these two lists; version 2 must have them.
    val bull = if (version == 1) emptyList() else root.getJSONArray("bull").objects().map { o ->
        BullStint(o.getString("id"), date(o.getString("dateIn")), o.getString("dateOut").let { if (it.isEmpty()) it else date(it) })
    }
    val expenses = if (version == 1) emptyList() else root.getJSONArray("expenses").objects().map { o ->
        Expense(o.getString("id"), date(o.getString("date")), o.getLong("cents"), o.getString("what"))
    }
    return Herd(animals, events, bull, expenses)
}

private fun csv(rows: List<List<String>>) = rows.joinToString("\r\n") { row ->
    row.joinToString(",") { value ->
        // A leading = + - @ would run as a formula in a spreadsheet.
        val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        "\"" + safe.replace("\"", "\"\"") + "\""
    }
}

fun expensesCsv(herd: Herd) = csv(
    listOf(listOf("Date", "Amount", "What for")) +
        herd.expenses.sortedBy { it.date }.map { listOf(it.date, money(it.cents).removePrefix("$"), it.what) },
)

fun toCsv(herd: Herd): String {
    val rows = mutableListOf(listOf("Tag", "Name", "Type", "Status", "Born", "Mother", "Bull/straw", "Date", "Record", "Details"))
    for (a in herd.animals.sortedWith(byTag)) {
        val base = listOf(a.tag, a.name, a.type, a.status.name.lowercase(), a.born, herd.mother(a)?.asMother.orEmpty(), herd.sireOf(a))
        val events = herd.eventsFor(a.id)
        if (events.isEmpty()) rows.add(base + listOf("", "", ""))
        events.forEach { rows.add(base + listOf(it.date, it.kind.past, details(it))) }
    }
    return csv(rows)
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
