package com.flyboybyte.cattlerecords

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

fun toBackup(herd: Herd): String = JSONObject()
    .put("version", 1)
    .put("animals", JSONArray(herd.animals.map { a ->
        JSONObject().put("id", a.id).put("tag", a.tag).put("name", a.name).put("type", a.type)
            .put("sex", a.sex).put("born", a.born).putOpt("motherId", a.motherId).put("status", a.status.name)
    }))
    .put("events", JSONArray(herd.events.map { e ->
        JSONObject().put("id", e.id).put("animalId", e.animalId).put("kind", e.kind.name).put("date", e.date)
            .put("medicine", e.medicine).put("holdDays", e.holdDays).put("weight", e.weight)
            .put("price", e.price).put("calfTag", e.calfTag).put("note", e.note)
    }))
    .toString()

/** Throws on anything that isn't a complete backup, so a bad file never replaces good records. */
fun fromBackup(text: String): Herd {
    val root = JSONObject(text)
    require(root.getInt("version") == 1)
    fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    val animals = root.getJSONArray("animals").objects().map { o ->
        Animal(
            o.getString("id"), o.getString("tag"), o.optString("name"), o.getString("type"), o.optString("sex"),
            o.optString("born"), if (o.has("motherId")) o.getString("motherId") else null,
            Status.valueOf(o.getString("status")),
        )
    }
    val ids = animals.map { it.id }.toSet()
    val events = root.getJSONArray("events").objects().map { o ->
        Event(
            o.getString("id"), o.getString("animalId"), Kind.valueOf(o.getString("kind")),
            o.getString("date").also { LocalDate.parse(it) }, o.optString("medicine"), o.optInt("holdDays"),
            o.optString("weight"), o.optString("price"), o.optString("calfTag"), o.optString("note"),
        )
    }
    require(events.all { it.animalId in ids })
    return Herd(animals, events)
}

fun toCsv(herd: Herd): String {
    fun cell(value: String): String {
        // A leading = + - @ would run as a formula in a spreadsheet.
        val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
    val rows = mutableListOf(listOf("Tag", "Name", "Type", "Status", "Born", "Date", "Record", "Details"))
    for (a in herd.animals.sortedWith(byTag)) {
        val base = listOf(a.tag, a.name, a.type, a.status.name.lowercase(), a.born)
        val events = herd.eventsFor(a.id)
        if (events.isEmpty()) rows.add(base + listOf("", "", ""))
        events.forEach { rows.add(base + listOf(it.date, it.kind.past, details(it))) }
    }
    return rows.joinToString("\r\n") { row -> row.joinToString(",", transform = ::cell) }
}

fun details(e: Event) = listOfNotNull(
    e.medicine.ifBlank { null },
    e.weight.ifBlank { null }?.let { "$it lb" },
    if (e.holdDays > 0) "hold ${e.holdDays} days" else null,
    e.price.ifBlank { null }?.let { "$$it" },
    e.calfTag.ifBlank { null }?.let { "calf $it" },
    e.note.ifBlank { null },
).joinToString(" · ")
