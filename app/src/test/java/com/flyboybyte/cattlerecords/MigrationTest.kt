package com.flyboybyte.cattlerecords

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A beta 1 database with records in it must open in this version with nothing lost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    // Copied from schemas/1.json.
    private val version1 = listOf(
        "CREATE TABLE IF NOT EXISTS `animals` (`id` TEXT NOT NULL, `tag` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `sex` TEXT NOT NULL, `born` TEXT NOT NULL, `motherId` TEXT, `status` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `events` (`id` TEXT NOT NULL, `animalId` TEXT NOT NULL, `kind` TEXT NOT NULL, `date` TEXT NOT NULL, `medicine` TEXT NOT NULL, `holdDays` INTEGER NOT NULL, `weight` TEXT NOT NULL, `price` TEXT NOT NULL, `calfTag` TEXT NOT NULL, `note` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`animalId`) REFERENCES `animals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_events_animalId` ON `events` (`animalId`)",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '1b96a2cd6b71266bab18b453138cdd06')",
    )

    @Test fun betaOneRecordsSurvive() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.openOrCreateDatabase("herd.db", Context.MODE_PRIVATE, null).use { db ->
            version1.forEach(db::execSQL)
            db.execSQL("INSERT INTO animals VALUES ('a','214','Bessie','Cow','','',NULL,'HERE')")
            db.execSQL("INSERT INTO events VALUES ('e','a','BRED','2026-01-01','',0,'','','','')")
            db.version = 1
        }
        val room = Room.databaseBuilder(context, HerdDatabase::class.java, "herd.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build()
        runBlocking {
            assertEquals(listOf(Animal("a", "214", "Bessie")), room.dao().animals().first())
            assertEquals(listOf(Event("e", "a", Kind.BRED, "2026-01-01")), room.dao().events().first())
            assertEquals(emptyList<Expense>(), room.dao().expenses().first())
            assertEquals(emptyList<Pasture>(), room.dao().pastures().first())
            assertEquals(emptyList<Stay>(), room.dao().stays().first())
            assertEquals(emptyList<Plot>(), room.dao().plots().first())
            assertEquals(emptyList<Move>(), room.dao().moves().first())
            assertEquals(emptyList<Trash>(), room.dao().trash().first())
        }
        room.close()
    }
}
