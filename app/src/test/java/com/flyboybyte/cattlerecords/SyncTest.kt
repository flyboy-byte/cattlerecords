package com.flyboybyte.cattlerecords

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** Two phones against the real server script (needs python3). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SyncTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val script = File("../server/cowsync.py").absolutePath
    private val folder = Files.createTempDirectory("cowsync").toFile()
    private val port = java.net.ServerSocket(0).use { it.localPort }
    private val url = "http://127.0.0.1:$port"
    private lateinit var server: Process
    private val dbs = mutableListOf<HerdDatabase>()

    private fun python(command: String) = ProcessBuilder("python3", "-B", script, command)
        .apply { environment().putAll(mapOf("DATA" to File(folder, "server").path, "PORT" to "$port")) }

    @Before fun start() {
        server = python("serve").redirectErrorStream(true).redirectOutput(File(folder, "server.log")).start()
        repeat(100) {
            if (runCatching { java.net.Socket("127.0.0.1", port).close() }.isSuccess) return
            Thread.sleep(100)
        }
        error("server did not start")
    }

    @After fun stop() {
        server.destroy()
        dbs.forEach { it.close() }
        folder.deleteRecursively()
    }

    private val code get() = python("code").start().inputStream.bufferedReader().readText().trim()

    private inner class Phone(name: String) {
        val db = Room.inMemoryDatabaseBuilder(context, HerdDatabase::class.java).allowMainThreadQueries().build().also { dbs += it }
        val dao = db.dao()
        val file = File(folder, "$name.json")
        var engine = SyncEngine(dao, file)
        suspend fun join() = engine.join(url, code, "test")
        suspend fun animals() = dao.animals().first().sortedBy { it.tag }
        suspend fun cow(tag: String) = animals().single { it.tag == tag }
    }

    @Test fun twoPhonesShareAddsEditsAndDeletes() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val mom = Animal(tag = "12", color = "Green")
        a.dao.save(mom)
        a.dao.save(Event(animalId = mom.id, kind = Kind.NOTE, date = "2026-03-01", note = "limps"))
        a.dao.save(Task(text = "ride fence"))
        assertEquals(0, a.join())
        a.engine.sync()
        assertEquals(1, b.join())
        b.engine.sync()
        assertEquals(a.animals(), b.animals())
        assertEquals(a.dao.events().first(), b.dao.events().first())
        assertEquals("ride fence", b.dao.tasks().first().single().text)

        // A calf on one phone, a ticked job on the other.
        b.dao.save(Animal(tag = "13", motherId = mom.id, born = "2026-04-02", type = "Calf"))
        a.dao.save(a.dao.tasks().first().single().copy(done = true))
        a.engine.sync(); b.engine.sync(); a.engine.sync()
        assertEquals(mom.id, a.cow("13").motherId)
        assertTrue(b.dao.tasks().first().single().done)

        // Deleting a cow takes her notes with it, everywhere.
        a.dao.delete(a.cow("12"))
        a.engine.sync(); b.engine.sync(); a.engine.sync()
        assertEquals(listOf("13"), b.animals().map { it.tag })
        assertTrue(b.dao.events().first().isEmpty())
        assertEquals(listOf("13"), a.animals().map { it.tag })

        // The state survives a restart of the app.
        a.engine = SyncEngine(a.dao, a.file)
        assertTrue(a.engine.joined)
    }

    @Test fun newestChangeWinsWhicheverSyncsFirst() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val cow = Animal(tag = "5")
        a.dao.save(cow)
        a.join(); a.engine.sync(); b.join(); b.engine.sync()

        a.dao.save(cow.copy(name = "older"))
        a.engine.track()
        Thread.sleep(20)
        b.dao.save(cow.copy(name = "newer"))
        b.engine.track()
        b.engine.sync() // the newer one arrives first
        a.engine.sync()
        b.engine.sync()
        assertEquals("newer", a.cow("5").name)
        assertEquals("newer", b.cow("5").name)
    }

    @Test fun joiningWithTheSameCowsTwice() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        a.dao.save(Animal(tag = "1"))
        b.dao.save(Animal(tag = "1"))
        a.join(); a.engine.sync()
        assertEquals(1, b.join())
        b.engine.resolve(combine = false)
        b.engine.sync(); a.engine.sync()
        assertEquals(a.animals(), b.animals())
        assertEquals(1, a.animals().size)
        assertTrue(File(folder, "before-sync.json").readText().contains("\"tag\":\"1\""))
    }

    @Test fun joiningPutsTwoHerdBooksTogether() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        // The same cow typed into both, each knowing something the other doesn't.
        val mom = Animal(tag = "12")
        a.dao.save(mom)
        a.dao.save(Event(animalId = mom.id, kind = Kind.NOTE, date = "2026-03-01", note = "limps"))
        a.dao.save(Task(text = "Ride fence"))
        val same = Animal(tag = "12", born = "2019-03-01")
        b.dao.save(same)
        b.dao.save(Event(animalId = same.id, kind = Kind.NOTE, date = "2026-03-01", note = "limps"))
        b.dao.save(Event(animalId = same.id, kind = Kind.NOTE, date = "2026-04-01", note = "better"))
        b.dao.save(Task(text = "ride fence "))
        b.dao.save(Animal(tag = "13", motherId = same.id))
        b.dao.save(Animal(tag = "12", color = "Red"))
        a.join(); a.engine.sync()
        b.join()
        assertTrue(b.engine.asking)
        assertFalse(b.engine.sync()) // nothing moves until he picks
        b.engine.resolve(combine = true)
        b.engine.sync(); a.engine.sync()
        for (phone in listOf(a, b)) {
            val cows = phone.animals()
            assertEquals(3, cows.size)
            val twelve = cows.single { it.tag == "12" && it.color == "Yellow" }
            assertEquals(mom.id, twelve.id)
            assertEquals("2019-03-01", twelve.born)
            assertEquals(mom.id, cows.single { it.tag == "13" }.motherId)
            assertEquals(setOf("limps", "better"), phone.dao.events().first().map { it.note }.toSet())
            assertEquals(2, phone.dao.events().first().size)
            assertEquals(1, phone.dao.tasks().first().size)
        }
    }

    @Test fun aBadRecordFromAnotherPhoneIsLeftOut() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val cow = Animal(tag = "5")
        a.dao.save(cow)
        a.dao.save(Event(animalId = cow.id, kind = Kind.BRED, date = "someday"))
        a.dao.save(Animal(tag = "6", born = "+999999999-12-31"))
        a.join(); a.engine.sync(); b.join(); b.engine.sync()
        assertEquals(listOf("5"), b.animals().map { it.tag })
        assertTrue(b.dao.events().first().isEmpty())
    }

    @Test fun pasturesReachTheOtherPhoneEvenIfItWasOlder() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val cow = Animal(tag = "5")
        a.dao.save(cow)
        a.join(); a.engine.sync(); b.join(); b.engine.sync()
        val north = Pasture(name = "North")
        a.dao.save(north)
        a.dao.save(Stay(cow.id, north.id, "2026-12-01"))
        a.engine.sync(); b.engine.sync()
        assertEquals(listOf(north), b.dao.pastures().first())
        assertEquals(listOf(Stay(cow.id, north.id, "2026-12-01")), b.dao.stays().first())
        assertTrue(b.dao.tasks().first().isEmpty())
    }

    @Test fun drawingsHistoryAndDeletedCowsTravelAndComeBack() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val cow = Animal(tag = "5")
        a.dao.save(cow)
        a.dao.save(Event(animalId = cow.id, kind = Kind.NOTE, date = "2026-03-01", note = "limps"))
        a.join(); a.engine.sync(); b.join(); b.engine.sync()
        val north = Pasture(name = "North")
        a.dao.save(north)
        a.dao.save(Plot(north.id, acres = "40", points = "0,0 100,0 100,100"))
        a.dao.save(Stay(cow.id, north.id, "2026-12-01"))
        a.dao.save(Move(date = "2026-12-01", toId = north.id, head = 1))
        a.engine.sync(); b.engine.sync()
        assertEquals(a.dao.plots().first(), b.dao.plots().first())
        assertEquals(a.dao.moves().first(), b.dao.moves().first())

        a.dao.bin(cow, null, "2026-12-02")
        a.engine.sync(); b.engine.sync()
        assertTrue(b.animals().isEmpty())
        assertTrue(b.dao.events().first().isEmpty())
        // The other phone puts her back, and she comes back everywhere with her note and her pasture.
        b.dao.restore(b.dao.trash().first().single())
        b.engine.sync(); a.engine.sync()
        for (phone in listOf(a, b)) {
            assertEquals(listOf("5"), phone.animals().map { it.tag })
            assertEquals(listOf("limps"), phone.dao.events().first().map { it.note })
            assertEquals(north.id, phone.dao.stays().first().single().pastureId)
            assertTrue(phone.dao.trash().first().isEmpty())
        }
    }

    @Test fun theLaterPhoneIsToldWhatItWroteOverAndCanTakeItBack() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val cow = Animal(tag = "40")
        a.dao.save(cow)
        a.join(); a.engine.sync(); b.join(); b.engine.sync()
        assertTrue(b.engine.clashes.isEmpty())

        a.dao.save(cow.copy(name = "Spot"))
        a.engine.sync()
        Thread.sleep(20)
        b.dao.save(cow.copy(name = "Patches")) // without having seen Spot
        b.engine.sync()
        val clash = b.engine.clashes.single()
        assertTrue(clash.kept!!.contains("Patches") && clash.other!!.contains("Spot"))
        b.engine.settle(clash, useOther = true)
        b.engine.sync(); a.engine.sync()
        assertEquals("Spot", a.cow("40").name)
        assertEquals("Spot", b.cow("40").name)
        assertTrue(b.engine.clashes.isEmpty())

        // The other way round: the older change loses, and that phone is told too. It survives a restart.
        a.dao.save(cow.copy(name = "older"))
        a.engine.track()
        Thread.sleep(20)
        b.dao.save(cow.copy(name = "newer"))
        b.engine.sync(); a.engine.sync()
        a.engine = SyncEngine(a.dao, a.file)
        assertTrue(a.engine.clashes.single().other!!.contains("older"))
        assertEquals("newer", a.cow("40").name)
    }

    @Test fun aSavedCopyBringsEverythingBack() = runBlocking {
        val a = Phone("a")
        val b = Phone("b")
        val cow = Animal(tag = "5")
        a.dao.save(cow)
        a.dao.save(Event(animalId = cow.id, kind = Kind.NOTE, date = "2026-03-01", note = "limps"))
        a.dao.save(Expense("x", "2026-01-02", 1234, "hay"))
        val records = readCopy(a.dao.copyText())
        b.dao.together {
            put(records)
            records.filterIsInstance<Expense>().forEach { save(it) }
        }
        assertEquals(a.animals(), b.animals())
        assertEquals(a.dao.events().first(), b.dao.events().first())
        assertEquals(a.dao.expenses().first(), b.dao.expenses().first())
    }

    @Test fun feedbackNeedsNoCode() {
        sendFeedback("the calf button is small", url)
        val list = python("feedback").start().inputStream.bufferedReader().readText()
        assertTrue(list.contains("the calf button is small"))
    }

    @Test fun wrongCodeAndStopping() = runBlocking {
        val a = Phone("a")
        val wrong = runCatching { a.engine.join(url, "000", "test") }.exceptionOrNull() as SyncException
        assertEquals(403, wrong.code)
        assertFalse(a.engine.joined)
        a.join()
        a.engine.leave()
        assertFalse(a.engine.sync())
        assertFalse(a.file.exists())
    }

    @Test fun groqKeyIsStillThereAfterTheAppStartsAgain() {
        Settings.load(context)
        Settings.saveKey("gsk_test123")
        Settings.load(context) // what the first launch after an update does
        assertEquals("gsk_test123", Settings.groqKey)
        Settings.saveKey("")
    }
}
