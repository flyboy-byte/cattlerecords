package com.flyboybyte.cattlerecords

import android.content.Context
import androidx.compose.runtime.*
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

// Sharing records between phones through server/cowsync.py. Newest change to a record wins.
// The database knows nothing about this: what was last synced is kept in a file, and anything
// that differs from it is a change. That includes deletes.

const val DEFAULT_SERVER = "https://list.bluequailfarmstead.com/cows"

/** [d] is the record as text, null once deleted. [dirty] means the server hasn't taken it yet. */
private data class Row(val d: String?, val ts: Long, val dirty: Boolean)

private class State(
    var url: String = "", var token: String = "", var since: Long = 0, var asking: Boolean = false, val rows: MutableMap<String, Row> = mutableMapOf(),
    var kinds: Int = KINDS,
)

private fun encode(a: Animal) = JSONObject()
    .put("id", a.id).put("tag", a.tag).put("name", a.name).put("type", a.type).put("sex", a.sex).put("born", a.born)
    .putOpt("motherId", a.motherId).put("status", a.status.name).put("milk", a.milk).put("color", a.color).put("a2", a.a2)
    .toString()

private fun encode(e: Event) = JSONObject()
    .put("id", e.id).put("animalId", e.animalId).put("kind", e.kind.name).put("date", e.date).put("medicine", e.medicine)
    .put("holdDays", e.holdDays).put("weight", e.weight).put("price", e.price).put("calfTag", e.calfTag).put("note", e.note)
    .put("sire", e.sire).put("stillborn", e.stillborn)
    .toString()

private fun encode(b: BullStint) = JSONObject().put("id", b.id).put("dateIn", b.dateIn).put("dateOut", b.dateOut).toString()

private fun encode(t: Task) =
    JSONObject().put("id", t.id).put("text", t.text).put("done", t.done).put("created", t.created).toString()

private fun encode(p: Pasture) = JSONObject().put("id", p.id).put("name", p.name).put("emptied", p.emptied).toString()

private fun encode(s: Stay) = JSONObject().put("id", s.id).put("pastureId", s.pastureId).put("since", s.since).toString()

/** Raised when a new kind of record is added: a phone that skipped them while older then asks for everything again. */
private const val KINDS = 2

// What another phone sends is checked before it goes in: an unreadable date or a strange id would crash the
// screen that shows it, on every phone. A record that fails is left alone.
private val ID = Regex("[A-Za-z0-9-]{1,64}")
private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}")

private fun JSONObject.id(name: String = "id") = getString(name).also { require(ID.matches(it)) { "bad id" } }

private fun JSONObject.words(name: String) = optString(name).also { require(it.length <= 4000) { "too long" } }

private fun JSONObject.date(name: String, blankOk: Boolean = false) = optString(name).also {
    if (!(blankOk && it.isEmpty())) {
        require(DATE.matches(it)) { "bad date" }
        java.time.LocalDate.parse(it)
    }
}

private fun animalFrom(o: JSONObject) = Animal(
    o.id(), o.words("tag"), o.words("name"), o.optString("type", "Cow"), o.words("sex"),
    o.date("born", blankOk = true), if (o.has("motherId")) o.id("motherId") else null, Status.valueOf(o.getString("status")),
    o.optBoolean("milk"), o.optString("color", "Yellow"), o.words("a2"),
)

private fun eventFrom(o: JSONObject) = Event(
    o.id(), o.id("animalId"), Kind.valueOf(o.getString("kind")), o.date("date"), o.words("medicine"),
    o.optInt("holdDays").coerceIn(0, 3650), o.words("weight"), o.words("price"), o.words("calfTag"), o.words("note"),
    o.words("sire"), o.optBoolean("stillborn"),
)

private fun bullFrom(o: JSONObject) = BullStint(o.id(), o.date("dateIn"), o.date("dateOut", blankOk = true))

private fun taskFrom(o: JSONObject): Task {
    o.getString("text") // required, so another kind of record is never read as a job
    return Task(o.id(), o.words("text"), o.optBoolean("done"), o.words("created"))
}

private fun pastureFrom(o: JSONObject): Pasture {
    o.getString("name")
    return Pasture(o.id(), o.words("name"), o.date("emptied", blankOk = true))
}

private fun stayFrom(o: JSONObject) = Stay(o.id(), o.id("pastureId"), o.date("since"))

class SyncException(message: String, val code: Int = 0) : IOException(message)

internal fun post(url: String, token: String, body: JSONObject): JSONObject {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = false
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("User-Agent", "CattleRecords")
        if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        if (code == 200) return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val said = runCatching { JSONObject(connection.errorStream.bufferedReader().use { it.readText() }).getString("error") }
        throw SyncException(said.getOrDefault("The server answered $code."), code)
    } finally {
        connection.disconnect()
    }
}

/** One phone's half of syncing. [file] holds the token, so it stays out of backups. */
class SyncEngine(private val dao: HerdDao, private val file: File) {
    private val lock = Mutex()
    private var state = read()

    val joined get() = state.token.isNotBlank()

    /** Both sides had cows when this phone joined: nothing moves until he picks. */
    val asking get() = state.asking

    private fun read(): State = runCatching {
        val o = JSONObject(file.readText())
        val rows = o.getJSONObject("rows")
        State(o.getString("url"), o.getString("token"), o.getLong("since"), o.optBoolean("asking"), rows.keys().asSequence().associateWith { key ->
            val r = rows.getJSONObject(key)
            Row(if (r.has("d")) r.getString("d") else null, r.getLong("ts"), r.optBoolean("dirty"))
        }.toMutableMap(), o.optInt("kinds", 1)).also {
            if (it.kinds < KINDS) {
                it.since = 0
                it.kinds = KINDS
            }
        }
    }.getOrElse { State() }

    private fun write() {
        val rows = JSONObject()
        state.rows.forEach { (key, r) -> rows.put(key, JSONObject().putOpt("d", r.d).put("ts", r.ts).put("dirty", r.dirty)) }
        val next = File(file.path + ".new")
        next.writeText(JSONObject().put("url", state.url).put("token", state.token).put("since", state.since).put("asking", state.asking).put("kinds", state.kinds).put("rows", rows).toString())
        check(next.renameTo(file)) { "could not save sync state" }
    }

    private suspend fun records(): Map<String, String> = buildMap {
        dao.animals().first().forEach { put("animals/${it.id}", encode(it)) }
        dao.events().first().forEach { put("events/${it.id}", encode(it)) }
        dao.bull().first().forEach { put("bull/${it.id}", encode(it)) }
        dao.tasks().first().forEach { put("tasks/${it.id}", encode(it)) }
        dao.pastures().first().forEach { put("pastures/${it.id}", encode(it)) }
        dao.stays().first().forEach { put("stays/${it.id}", encode(it)) }
    }

    /** Notes what changed since last look, stamped [at]. A later stamp is a newer change. */
    private suspend fun look(at: Long = System.currentTimeMillis()) {
        val now = records()
        var changed = false
        fun mark(key: String, d: String?) {
            val old = state.rows[key]
            // Always past the old stamp, so an edit still counts on a phone with a slow clock.
            state.rows[key] = Row(d, maxOf(at, (old?.ts ?: 0) + 1), dirty = true)
            changed = true
        }
        now.forEach { (key, d) -> if (state.rows[key]?.d != d) mark(key, d) }
        state.rows.filter { it.value.d != null && it.key !in now }.keys.toList().forEach { mark(it, null) }
        if (changed) write()
    }

    /** Call when the records change, so the change is stamped when it was made, signal or not. */
    suspend fun track() = locked { if (joined) look() }

    private suspend fun <T> locked(work: suspend () -> T): T =
        withContext(Dispatchers.IO + NonCancellable) { lock.withLock { work() } }

    /** Returns how many animals the server already has. Nothing is sent until [sync]. */
    suspend fun join(url: String, code: String, phone: String): Int = locked {
        val base = url.trim().trimEnd('/').let { if ("://" in it) it else "https://$it" }
        val answer = post("$base/join", "", JSONObject().put("code", code.filter(Char::isDigit)).put("name", phone))
        state = State(base, answer.getString("token"))
        // Everything already here is stamped oldest, so records the server also has come from the server.
        look(at = 1)
        val there = answer.getInt("animals")
        state.asking = there > 0 && dao.animals().first().isNotEmpty()
        write()
        AppLog.add("Sync: joined")
        there
    }

    suspend fun keepBoth() = locked {
        state.asking = false
        write()
    }

    /**
     * Answers the question asked when both sides had cows: put them together ([combine]), or keep only the shared
     * ones. A copy of what this phone had is left beside the sync file either way. Nothing changes without signal.
     */
    suspend fun resolve(combine: Boolean) = locked {
        val answer = post(state.url + "/sync", state.token, JSONObject().put("since", 0).put("changes", JSONArray()))
        val animals = mutableListOf<Animal>()
        val events = mutableListOf<Event>()
        val bull = mutableListOf<BullStint>()
        val tasks = mutableListOf<Task>()
        val pastures = mutableListOf<Pasture>()
        val stays = mutableListOf<Stay>()
        val known = mutableMapOf<String, Row>()
        val rows = answer.getJSONArray("rows")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val table = row.getString("t")
            val key = table + "/" + row.getString("id")
            val data = if (row.isNull("d")) null else row.getJSONObject("d")
            val read = data?.let {
                runCatching {
                    when (table) {
                        "animals" -> encode(animalFrom(it).also { a -> animals += a })
                        "events" -> encode(eventFrom(it).also { e -> events += e })
                        "bull" -> encode(bullFrom(it).also { b -> bull += b })
                        "tasks" -> encode(taskFrom(it).also { t -> tasks += t })
                        "pastures" -> encode(pastureFrom(it).also { p -> pastures += p })
                        "stays" -> encode(stayFrom(it).also { s -> stays += s })
                        else -> error("a newer kind of record")
                    }
                }
            }
            // A record this version can't read is left alone.
            if (read?.isFailure == true) continue
            known[key] = Row(read?.getOrNull(), row.getLong("ts"), dirty = false)
        }
        val ids = animals.map { it.id }.toSet()
        events.filter { it.animalId !in ids }.forEach { known.remove("events/${it.id}") }
        events.removeAll { it.animalId !in ids }
        val theirs = Herd(animals, events, bull, tasks = tasks, pastures = pastures, stays = stays)
        val mine = Herd(
            dao.animals().first(), dao.events().first(), dao.bull().first(), tasks = dao.tasks().first(),
            pastures = dao.pastures().first(), stays = dao.stays().first(),
        )

        val copy = JSONArray()
        records().values.forEach { copy.put(JSONObject(it)) }
        File(file.parentFile, "before-sync.json").writeText(copy.toString())
        val result = if (combine) merge(mine, theirs) else theirs
        dao.together {
            mine.events.forEach { delete(it) }
            mine.animals.forEach { delete(it) }
            mine.bull.forEach { delete(it) }
            mine.tasks.forEach { delete(it) }
            mine.pastures.forEach { delete(it) }
            mine.stays.forEach { delete(it) }
            result.pastures.forEach { save(it) }
            result.stays.forEach { save(it) }
            result.animals.forEach { save(it) }
            result.events.forEach { save(it) }
            result.bull.forEach { save(it) }
            result.tasks.forEach { save(it) }
        }
        // What the server has is the starting point; anything the merge added or filled in is a change to send.
        state.rows.clear()
        state.rows.putAll(known)
        state.since = answer.getLong("seq")
        state.asking = false
        look()
        write()
        AppLog.add(if (combine) "Sync: merged this phone's records with the server's" else "Sync: replaced with the server's")
    }

    suspend fun leave() = locked {
        runCatching { post(state.url + "/leave", state.token, JSONObject()) }
        forget()
        AppLog.add("Sync: stopped")
    }

    private fun forget() {
        state = State()
        file.delete()
    }

    /** Sends what changed here and takes what changed elsewhere. Returns false if not joined. */
    suspend fun sync(): Boolean = locked {
        if (!joined || asking) return@locked false
        look()
        val sent = state.rows.filterValues { it.dirty }
        val changes = JSONArray()
        sent.forEach { (key, r) ->
            val (table, id) = key.split("/", limit = 2)
            changes.put(JSONObject().put("t", table).put("id", id).put("ts", r.ts).put("d", r.d?.let(::JSONObject) ?: JSONObject.NULL))
        }
        val answer = try {
            post(state.url + "/sync", state.token, JSONObject().put("since", state.since).put("changes", changes))
        } catch (e: SyncException) {
            if (e.code == 401) forget()
            throw e
        }
        // Something may have been edited while we were talking.
        look()
        sent.forEach { (key, r) -> if (state.rows[key] == r) state.rows[key] = r.copy(dirty = false) }
        val rows = answer.getJSONArray("rows")
        take((0 until rows.length()).map { rows.getJSONObject(it) }, sent)
        state.since = answer.getLong("seq")
        write()
        if (sent.isNotEmpty() || rows.length() > 0) AppLog.add("Sync: sent ${sent.size}, got ${rows.length()}")
        true
    }

    private suspend fun take(rows: List<JSONObject>, sent: Map<String, Row>) {
        val animals = mutableListOf<Animal>()
        val events = mutableListOf<Event>()
        val bull = mutableListOf<BullStint>()
        val tasks = mutableListOf<Task>()
        val pastures = mutableListOf<Pasture>()
        val stays = mutableListOf<Stay>()
        val gone = mutableListOf<String>()
        val taken = mutableMapOf<String, Row>()
        for (row in rows) {
            val table = row.getString("t")
            val key = table + "/" + row.getString("id")
            val ts = row.getLong("ts")
            val mine = state.rows[key]
            if (mine != null && mine.dirty && ts < mine.ts) continue
            val data = if (row.isNull("d")) null else row.getJSONObject("d")
            // A record this version can't read (from a newer app) is left alone.
            val text = if (data == null) null else runCatching {
                when (table) {
                    "animals" -> animalFrom(data).let { it to encode(it) }
                    "events" -> eventFrom(data).let { it to encode(it) }
                    "bull" -> bullFrom(data).let { it to encode(it) }
                    "tasks" -> taskFrom(data).let { it to encode(it) }
                    "pastures" -> pastureFrom(data).let { it to encode(it) }
                    "stays" -> stayFrom(data).let { it to encode(it) }
                    else -> error("a newer kind of record")
                }
            }.getOrNull()?.also { (record, d) ->
                if (mine?.d != d) when (record) {
                    is Animal -> animals += record
                    is Event -> events += record
                    is BullStint -> bull += record
                    is Task -> tasks += record
                    is Pasture -> pastures += record
                    is Stay -> stays += record
                }
            }?.second ?: continue
            if (data == null && mine?.d != null) gone += key
            val lost = sent[key]
            if (lost != null && lost.d != text) AppLog.add("Sync: newer change from another phone won. Was ${lost.d}, now $text")
            if (data != null || mine != null) taken[key] = Row(text, ts, dirty = false)
        }
        dao.together {
            animals.forEach { save(it) }
            val known = animals().first().map { it.id }.toSet()
            events.forEach {
                // Its cow was deleted on another phone: there is nothing to hang it on.
                if (it.animalId in known) save(it) else taken.remove("events/${it.id}")
            }
            bull.forEach { save(it) }
            tasks.forEach { save(it) }
            pastures.forEach { save(it) }
            stays.forEach { save(it) }
            fun ids(table: String) = gone.filter { it.startsWith("$table/") }.map { it.substringAfter('/') }
            ids("events").forEach { dropEvent(it) }
            ids("animals").forEach { dropAnimal(it) }
            ids("bull").forEach { dropBull(it) }
            ids("tasks").forEach { dropTask(it) }
            ids("pastures").forEach { dropPasture(it) }
            ids("stays").forEach { dropStay(it) }
        }
        state.rows.putAll(taken)
    }
}

/** The engine for this phone, and what Settings shows about it. */
object Sync {
    var engine: SyncEngine? = null
        private set
    var joined by mutableStateOf(false)
        private set
    var status by mutableStateOf("")
        private set
    var asking by mutableStateOf(false)
        private set
    private var failed = ""

    @Synchronized
    fun load(context: Context): SyncEngine = engine ?: SyncEngine(
        HerdDatabase.get(context).dao(), File(context.noBackupFilesDir, "sync.json"),
    ).also {
        engine = it
        joined = it.joined
        asking = it.asking
    }

    suspend fun now() {
        val e = engine ?: return
        try {
            if (e.sync()) status = "Synced at " + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
            failed = ""
        } catch (x: Exception) {
            status = if (x is SyncException) x.message!! else "Can't reach the server. It will try again."
            val why = "${x.javaClass.simpleName}: ${x.message.orEmpty()}"
            // Once per kind of failure: no signal for a day shouldn't fill the log.
            if (why != failed) AppLog.add("Sync failed. $why")
            failed = why
        }
        refresh()
    }

    fun refresh() {
        joined = engine?.joined == true
        asking = engine?.asking == true
        if (!joined) status = ""
    }

    /**
     * On closing the app: send what was just changed, and look in every hour so a phone left in a pocket still has
     * the others' changes (and its reminders are right).
     */
    fun later(context: Context) {
        if (engine?.joined != true) return
        val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val work = WorkManager.getInstance(context)
        work.enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(online).build())
        work.enqueueUniquePeriodicWork(
            "sync-hourly", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).setConstraints(online).build(),
        )
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AppLog.load(applicationContext)
        Sync.load(applicationContext)
        Sync.now()
        return Result.success()
    }
}
