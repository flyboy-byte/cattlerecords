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
import kotlinx.coroutines.flow.Flow

@Dao
abstract class HerdDao {
    @Query("SELECT * FROM animals") abstract fun animals(): Flow<List<Animal>>
    @Query("SELECT * FROM events") abstract fun events(): Flow<List<Event>>
    @Upsert abstract suspend fun save(animal: Animal)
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
        herd.animals.forEach { save(it) }
        herd.events.forEach { save(it) }
    }
}

// Changing an entity needs a version bump AND a migration. Never use destructive migration: these are real records.
@Database(entities = [Animal::class, Event::class], version = 1)
abstract class HerdDatabase : RoomDatabase() {
    abstract fun dao(): HerdDao

    companion object {
        @Volatile private var instance: HerdDatabase? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HerdDatabase::class.java, "herd.db")
                .build().also { instance = it }
        }
    }
}
