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

// Sharing records between phones through server/cowsync.py. Newest change to a record wins.
// The database knows nothing about this: what was last synced is kept in a file, and anything
// that differs from it is a change. That includes deletes.

const val DEFAULT_SERVER = "https://list.bluequailfarmstead.com/cows"

/** [d] is the record as text, null once deleted. [dirty] means the server hasn't taken it yet. */
private data class Row(val d: String?, val ts: Long, val dirty: Boolean)

private class State(
    var url: String = "", var token: String = "", var since: Long = 0, var asking: Boolean = false, val rows: MutableMap<String, Row> = mutableMapOf(),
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

private fun animalFrom(o: JSONObject) = Animal(
    o.getString("id"), o.getString("tag"), o.optString("name"), o.optString("type", "Cow"), o.optString("sex"),
    o.optString("born"), if (o.has("motherId")) o.getString("motherId") else null, Status.valueOf(o.getString("status")),
    o.optBoolean("milk"), o.optString("color", "Yellow"), o.optString("a2"),
)

private fun eventFrom(o: JSONObject) = Event(
    o.getString("id"), o.getString("animalId"), Kind.valueOf(o.getString("kind")), o.getString("date"), o.optString("medicine"),
    o.optInt("holdDays"), o.optString("weight"), o.optString("price"), o.optString("calfTag"), o.optString("note"),
    o.optString("sire"), o.optBoolean("stillborn"),
)

private fun bullFrom(o: JSONObject) = BullStint(o.getString("id"), o.getString("dateIn"), o.optString("dateOut"))

private fun taskFrom(o: JSONObject) = Task(o.getString("id"), o.getString("text"), o.optBoolean("done"), o.optString("created"))

class SyncException(message: String, val code: Int = 0) : IOException(message)

private fun post(url: String, token: String, body: JSONObject): JSONObject {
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
        }.toMutableMap())
    }.getOrElse { State() }

    private fun write() {
        val rows = JSONObject()
        state.rows.forEach { (key, r) -> rows.put(key, JSONObject().putOpt("d", r.d).put("ts", r.ts).put("dirty", r.dirty)) }
        val next = File(file.path + ".new")
        next.writeText(JSONObject().put("url", state.url).put("token", state.token).put("since", state.since).put("asking", state.asking).put("rows", rows).toString())
        check(next.renameTo(file)) { "could not save sync state" }
    }

    private suspend fun records(): Map<String, String> = buildMap {
        dao.animals().first().forEach { put("animals/${it.id}", encode(it)) }
        dao.events().first().forEach { put("events/${it.id}", encode(it)) }
        dao.bull().first().forEach { put("bull/${it.id}", encode(it)) }
        dao.tasks().first().forEach { put("tasks/${it.id}", encode(it)) }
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

    /** Throws away this phone's records in favour of the server's. A copy is left beside the sync file. */
    suspend fun takeTheirs() = locked {
        val copy = JSONArray()
        records().values.forEach { copy.put(JSONObject(it)) }
        File(file.parentFile, "before-sync.json").writeText(copy.toString())
        dao.together {
            events().first().forEach { delete(it) }
            animals().first().forEach { delete(it) }
            bull().first().forEach { delete(it) }
            tasks().first().forEach { delete(it) }
        }
        state.rows.clear()
        state.asking = false
        write()
        AppLog.add("Sync: this phone's records replaced by the server's")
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
                    else -> taskFrom(data).let { it to encode(it) }
                }
            }.getOrNull()?.also { (record, d) ->
                if (mine?.d != d) when (record) {
                    is Animal -> animals += record
                    is Event -> events += record
                    is BullStint -> bull += record
                    is Task -> tasks += record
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
            fun ids(table: String) = gone.filter { it.startsWith("$table/") }.map { it.substringAfter('/') }
            ids("events").forEach { dropEvent(it) }
            ids("animals").forEach { dropAnimal(it) }
            ids("bull").forEach { dropBull(it) }
            ids("tasks").forEach { dropTask(it) }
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

    /** For changes made just before the app was closed. */
    fun later(context: Context) {
        if (engine?.joined != true) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            "sync", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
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
