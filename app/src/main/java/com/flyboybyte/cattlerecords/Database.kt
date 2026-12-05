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
    @Delete abstract suspend fun delete(event: Event)

    // For syncing: records removed on another phone.
    @Query("DELETE FROM animals WHERE id = :id") abstract suspend fun dropAnimal(id: String)
    @Query("DELETE FROM events WHERE id = :id") abstract suspend fun dropEvent(id: String)
    @Query("DELETE FROM bull WHERE id = :id") abstract suspend fun dropBull(id: String)
    @Query("DELETE FROM tasks WHERE id = :id") abstract suspend fun dropTask(id: String)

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

@Database(entities = [Animal::class, Event::class, BullStint::class, Expense::class, Task::class], version = 4)
abstract class HerdDatabase : RoomDatabase() {
    abstract fun dao(): HerdDao

    companion object {
        @Volatile private var instance: HerdDatabase? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HerdDatabase::class.java, "herd.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
        }
    }
}
