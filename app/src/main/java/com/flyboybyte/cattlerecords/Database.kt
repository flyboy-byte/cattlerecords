package com.flyboybyte.cattlerecords

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

@Dao
abstract class HerdDao {
    @Query("SELECT * FROM animals") abstract fun animals(): Flow<List<Animal>>
    @Query("SELECT * FROM events") abstract fun events(): Flow<List<Event>>
    @Query("SELECT * FROM bull") abstract fun bull(): Flow<List<BullStint>>
    @Query("SELECT * FROM expenses") abstract fun expenses(): Flow<List<Expense>>
    @Query("SELECT * FROM expenses") abstract suspend fun expensesNow(): List<Expense>
    @Upsert abstract suspend fun save(animal: Animal)
    @Upsert abstract suspend fun save(stint: BullStint)
    @Delete abstract suspend fun delete(stint: BullStint)
    @Query("SELECT * FROM tasks") abstract fun tasks(): Flow<List<Task>>
    @Upsert abstract suspend fun save(task: Task)
    @Delete abstract suspend fun delete(task: Task)
    @Upsert abstract suspend fun save(event: Event)
    @Delete abstract suspend fun delete(animal: Animal)
    @Query("SELECT * FROM pastures") abstract fun pastures(): Flow<List<Pasture>>
    @Query("SELECT * FROM stays") abstract fun stays(): Flow<List<Stay>>
    @Query("SELECT * FROM plots") abstract fun plots(): Flow<List<Plot>>
    @Query("SELECT * FROM moves") abstract fun moves(): Flow<List<Move>>
    @Query("SELECT * FROM trash") abstract fun trash(): Flow<List<Trash>>
    @Upsert abstract suspend fun save(plot: Plot)
    @Upsert abstract suspend fun save(move: Move)
    @Upsert abstract suspend fun save(trash: Trash)
    @Upsert abstract suspend fun save(expense: Expense)
    @Delete abstract suspend fun delete(plot: Plot)
    @Delete abstract suspend fun delete(move: Move)
    @Delete abstract suspend fun delete(trash: Trash)
    @Query("DELETE FROM plots WHERE id = :id") abstract suspend fun dropPlot(id: String)
    @Query("DELETE FROM moves WHERE id = :id") abstract suspend fun dropMove(id: String)
    @Query("DELETE FROM trash WHERE id = :id") abstract suspend fun dropTrash(id: String)
    @Upsert abstract suspend fun save(pasture: Pasture)
    @Upsert abstract suspend fun save(stay: Stay)
    @Delete abstract suspend fun delete(pasture: Pasture)
    @Delete abstract suspend fun delete(stay: Stay)
    @Delete abstract suspend fun delete(event: Event)

    // For syncing: records removed on another phone.
    @Query("DELETE FROM animals WHERE id = :id") abstract suspend fun dropAnimal(id: String)
    @Query("DELETE FROM events WHERE id = :id") abstract suspend fun dropEvent(id: String)
    @Query("DELETE FROM bull WHERE id = :id") abstract suspend fun dropBull(id: String)
    @Query("DELETE FROM tasks WHERE id = :id") abstract suspend fun dropTask(id: String)
    @Query("DELETE FROM pastures WHERE id = :id") abstract suspend fun dropPasture(id: String)
    @Query("DELETE FROM stays WHERE id = :id") abstract suspend fun dropStay(id: String)

    /** Puts [ids] on [to], notes the move for each place they came from, and the day on any pasture left empty or filled. */
    @Transaction
    open suspend fun move(ids: Set<String>, to: Pasture, date: String) {
        val before = stays().first()
        val moving = ids.filter { id -> before.none { it.id == id && it.pastureId == to.id } }
        // How long it had stood empty, if it had.
        val rested = if (before.none { it.pastureId == to.id }) days(pastures().first().find { it.id == to.id }?.emptied.orEmpty(), date) else -1
        moving.groupBy { id -> before.find { it.id == id }?.pastureId.orEmpty() }.forEach { (from, cows) ->
            val since = before.filter { it.id in cows }.minOfOrNull { it.since }.orEmpty()
            save(Move(date = date, fromId = from, toId = to.id, head = cows.size, grazed = days(since, date), rested = rested))
        }
        moving.forEach { save(Stay(it, to.id, date)) }
        val taken = stays().first().map { it.pastureId }.toSet()
        val left = before.filter { it.id in moving }.map { it.pastureId }.toSet()
        pastures().first().forEach {
            if (it.id in taken && it.emptied.isNotEmpty()) save(it.copy(emptied = ""))
            if (it.id !in taken && it.id in left) save(it.copy(emptied = date))
        }
    }

    /** The cows on it are then in no pasture. */
    @Transaction
    open suspend fun remove(pasture: Pasture) {
        stays().first().filter { it.pastureId == pasture.id }.forEach { delete(it) }
        dropPlot(pasture.id)
        delete(pasture)
    }

    @Transaction
    open suspend fun together(work: suspend HerdDao.() -> Unit) {
        work()
    }

    /** One record plus whatever it changes, all or nothing. */
    @Transaction
    open suspend fun record(event: Event, animals: List<Animal>) {
        animals.forEach { save(it) }
        save(event)
    }

    @Transaction
    open suspend fun remove(event: Event, restored: Animal?) {
        delete(event)
        restored?.let { save(it) }
    }

    /** An edited animal together with the birth records that must follow it. */
    @Transaction
    open suspend fun fix(animal: Animal, changed: Event?, removed: Event?) {
        save(animal)
        changed?.let { save(it) }
        removed?.let { delete(it) }
    }

    @Transaction
    open suspend fun erase(animal: Animal, birth: Event?) {
        birth?.let { delete(it) }
        delete(animal)
    }

    /** Deletes an animal, keeping her and what went with her so she can be put back. */
    @Transaction
    open suspend fun bin(animal: Animal, birth: Event?, today: String) {
        val went = events().first().filter { it.animalId == animal.id || it.id == birth?.id }
        val stay = stays().first().find { it.id == animal.id }
        val data = JSONObject().put("animal", JSONObject(encode(animal)))
            .put("events", JSONArray(went.map { JSONObject(encode(it)) }))
        stay?.let { data.put("stay", JSONObject(encode(it))) }
        save(Trash(animal.id, today, data.toString()))
        erase(animal, birth)
        stay?.let { delete(it) }
    }

    @Transaction
    open suspend fun restore(trash: Trash) {
        val data = JSONObject(trash.data)
        val went = data.getJSONArray("events")
        val records = mutableListOf(decode("animals", data.getJSONObject("animal")))
        for (i in 0 until went.length()) records += decode("events", went.getJSONObject(i))
        data.optJSONObject("stay")?.let { stay ->
            val s = decode("stays", stay) as Stay
            if (pastures().first().any { it.id == s.pastureId }) records += s
        }
        // Her calving record hangs on her mother, who may be gone by now: then it is left out.
        put(records)
        delete(trash)
    }

    @Transaction
    open suspend fun addAll(animals: List<Animal>) {
        animals.forEach { save(it) }
    }
}

// Changing an entity needs a version bump AND a migration. Never use destructive migration: these are real records.
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE animals ADD COLUMN milk INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE events ADD COLUMN sire TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE events ADD COLUMN stillborn INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS `bull` (`id` TEXT NOT NULL, `dateIn` TEXT NOT NULL, `dateOut` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `expenses` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `cents` INTEGER NOT NULL, `what` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE animals ADD COLUMN color TEXT NOT NULL DEFAULT 'Yellow'")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE animals ADD COLUMN a2 TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS `tasks` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `done` INTEGER NOT NULL, `created` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `plots` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `acres` TEXT NOT NULL, `points` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `moves` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `fromId` TEXT NOT NULL, `toId` TEXT NOT NULL, `head` INTEGER NOT NULL, `grazed` INTEGER NOT NULL, `rested` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `trash` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, `data` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `pastures` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `emptied` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `stays` (`id` TEXT NOT NULL, `pastureId` TEXT NOT NULL, `since` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

@Database(entities = [Animal::class, Event::class, BullStint::class, Expense::class, Task::class, Pasture::class, Stay::class, Plot::class, Move::class, Trash::class], version = 6)
abstract class HerdDatabase : RoomDatabase() {
    abstract fun dao(): HerdDao

    companion object {
        @Volatile private var instance: HerdDatabase? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HerdDatabase::class.java, "herd.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build().also { instance = it }
        }
    }
}

/** Whole days from one date to another, or -1 if either isn't a date. */
private fun days(from: String, to: String): Int = runCatching {
    ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to)).toInt().coerceAtLeast(-1)
}.getOrDefault(-1)
