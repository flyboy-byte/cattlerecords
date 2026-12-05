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
    @Upsert abstract suspend fun save(expense: Expense)
    @Delete abstract suspend fun delete(stint: BullStint)
    @Delete abstract suspend fun delete(expense: Expense)
    @Query("DELETE FROM bull") protected abstract suspend fun clearBull()
    @Query("DELETE FROM expenses") protected abstract suspend fun clearExpenses()
    @Upsert abstract suspend fun save(event: Event)
    @Delete abstract suspend fun delete(animal: Animal)
    @Delete abstract suspend fun delete(event: Event)
    @Query("DELETE FROM animals") protected abstract suspend fun clear() // events cascade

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

    @Transaction
    open suspend fun replaceAll(herd: Herd) {
        clear()
        clearBull()
        clearExpenses()
        herd.bull.forEach { save(it) }
        herd.expenses.forEach { save(it) }
        herd.animals.forEach { save(it) }
        herd.events.forEach { save(it) }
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

@Database(entities = [Animal::class, Event::class, BullStint::class, Expense::class], version = 2)
abstract class HerdDatabase : RoomDatabase() {
    abstract fun dao(): HerdDao

    companion object {
        @Volatile private var instance: HerdDatabase? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HerdDatabase::class.java, "herd.db")
                .addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
