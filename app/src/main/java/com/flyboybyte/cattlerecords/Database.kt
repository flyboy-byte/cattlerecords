package com.flyboybyte.cattlerecords

import android.content.Context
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

@Dao
abstract class HerdDao {
    @Query("SELECT * FROM animals") abstract fun animals(): Flow<List<Animal>>
    @Query("SELECT * FROM events") abstract fun events(): Flow<List<Event>>
    @Query("SELECT * FROM bull") abstract fun bull(): Flow<List<BullStint>>
    @Query("SELECT * FROM expenses") abstract fun expenses(): Flow<List<Expense>>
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

    /** Puts [ids] on [to], and notes the day on any pasture that this leaves empty or fills. */
    @Transaction
    open suspend fun move(ids: Set<String>, to: Pasture, date: String) {
        val before = stays().first()
        ids.forEach { id -> if (before.none { it.id == id && it.pastureId == to.id }) save(Stay(id, to.id, date)) }
        val taken = stays().first().map { it.pastureId }.toSet()
        val left = before.filter { it.id in ids }.map { it.pastureId }.toSet()
        pastures().first().forEach {
            if (it.id in taken && it.emptied.isNotEmpty()) save(it.copy(emptied = ""))
            if (it.id !in taken && it.id in left) save(it.copy(emptied = date))
        }
    }

    /** The cows on it are then in no pasture. */
    @Transaction
    open suspend fun remove(pasture: Pasture) {
        stays().first().filter { it.pastureId == pasture.id }.forEach { delete(it) }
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

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `pastures` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `emptied` TEXT NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `stays` (`id` TEXT NOT NULL, `pastureId` TEXT NOT NULL, `since` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

@Database(entities = [Animal::class, Event::class, BullStint::class, Expense::class, Task::class, Pasture::class, Stay::class], version = 5)
abstract class HerdDatabase : RoomDatabase() {
    abstract fun dao(): HerdDao

    companion object {
        @Volatile private var instance: HerdDatabase? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HerdDatabase::class.java, "herd.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
        }
    }
}
