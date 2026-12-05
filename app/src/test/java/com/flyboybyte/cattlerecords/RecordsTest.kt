package com.flyboybyte.cattlerecords

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class RecordsTest {
    private val cow = Animal("a", "12")
    private fun event(kind: Kind, date: String, hold: Int = 0) = Event(animalId = "a", kind = kind, date = date, holdDays = hold)

    @Test fun dueIs283DaysAfterBreeding() =
        assertEquals(LocalDate.parse("2026-10-11"), dueDate(listOf(event(Kind.BRED, "2026-01-01"))))

    @Test fun calvingOrOpenClearsDue() = listOf(Kind.CALVED, Kind.OPEN).forEach {
        assertNull(dueDate(listOf(event(Kind.BRED, "2026-01-01"), event(it, "2026-03-01"))))
    }

    @Test fun holdRunsThroughItsLastDay() {
        val events = listOf(event(Kind.TREATED, "2026-01-01", 10))
        assertEquals(LocalDate.parse("2026-01-11"), holdUntil(events, LocalDate.parse("2026-01-11")))
        assertNull(holdUntil(events, LocalDate.parse("2026-01-12")))
    }

    @Test fun duplicateTags() {
        assertTrue(tagTaken(listOf(cow), " 12 "))
        assertFalse(tagTaken(listOf(cow), "12", "a"))
    }

    @Test fun numericTagOrder() =
        assertEquals(listOf("9", "10", "B1"), listOf("B1", "10", "9").map { Animal(tag = it) }.sortedWith(byTag).map { it.tag })

    @Test fun backupRoundTrips() {
        val herd = Herd(listOf(cow, Animal("b", "13", motherId = "a", status = Status.SOLD)), listOf(event(Kind.TREATED, "2026-01-01", 5)))
        assertEquals(herd, fromBackup(toBackup(herd)))
    }

    @Test fun badBackupsAreRefused() {
        val orphan = toBackup(Herd(emptyList(), listOf(event(Kind.NOTE, "2026-01-01"))))
        listOf("{}", "nonsense", """{"version":1,"animals":[{}],"events":[]}""", """{"version":2,"animals":[],"events":[]}""", orphan).forEach {
            assertTrue(it, runCatching { fromBackup(it) }.isFailure)
        }
    }

    @Test fun csvEscapesQuotesAndFormulas() =
        assertTrue(toCsv(Herd(listOf(cow.copy(tag = "a\"b", name = "=1+1")))).contains("\"a\"\"b\",\"'=1+1\""))

    private fun day(text: String) = LocalDate.parse(text)

    @Test fun dryOffIs60DaysBeforeDueForMilkCowsOnly() {
        val bred = listOf(event(Kind.BRED, "2026-01-01"))
        assertEquals(day("2026-08-12"), dryOffDate(cow.copy(milk = true), bred))
        assertNull(dryOffDate(cow, bred))
        assertNull(dryOffDate(cow.copy(milk = true), bred + event(Kind.DRY, "2026-08-01")))
        assertTrue(isDry(bred + event(Kind.DRY, "2026-08-01")))
        assertFalse(isDry(listOf(event(Kind.DRY, "2026-08-01"), event(Kind.CALVED, "2026-10-11"))))
    }

    @Test fun bullWindow() {
        val stints = listOf(BullStint(dateIn = "2026-05-01", dateOut = "2026-07-01"))
        val today = day("2026-08-01")
        assertEquals(Window(day("2027-02-08"), day("2027-04-10")), bullWindow(cow, emptyList(), stints, today))
        assertNull(bullWindow(cow.copy(milk = true), emptyList(), stints, today))
        assertNull(bullWindow(cow, listOf(event(Kind.OPEN, "2026-07-20")), stints, today))
        assertNull(bullWindow(cow, listOf(event(Kind.CALVED, "2027-02-15")), stints, day("2027-03-01")))
        assertNull(bullWindow(cow, emptyList(), stints, day("2027-05-01")))
        assertNull(window(BullStint(dateIn = "2026-05-01")).last)
    }

    @Test fun amounts() {
        assertEquals(120000L, parseCents("$1,200"))
        assertEquals(1250L, parseCents("12.5"))
        listOf("", "0", "-3", "12.345", "abc").forEach { assertNull(it, parseCents(it)) }
        assertEquals("$1,200.05", money(120005))
    }

    @Test fun blankTagsNeverClash() = assertFalse(tagTaken(listOf(Animal(tag = "")), ""))

    @Test fun newThingsSurviveBackup() {
        val herd = Herd(
            listOf(cow.copy(milk = true)),
            listOf(event(Kind.BRED, "2026-01-01").copy(sire = "A1"), event(Kind.CALVED, "2026-02-01").copy(stillborn = true)),
            listOf(BullStint(dateIn = "2026-05-01")),
            listOf(Expense(date = "2026-03-01", cents = 4500, what = "hay")),
        )
        assertEquals(herd, fromBackup(toBackup(herd)))
        assertTrue(expensesCsv(herd).contains("\"45.00\",\"hay\""))
    }

    @Test fun betaOneBackupStillLoads() {
        val old = """{"version":1,"animals":[{"id":"a","tag":"12","type":"Cow","status":"HERE"}],"events":[]}"""
        assertEquals(listOf(cow), fromBackup(old).animals)
    }

    @Test fun calfKnowsItsMotherAndSire() {
        val calf = Animal("c", "301", type = "Calf", born = "2026-10-11", motherId = "a")
        val herd = Herd(listOf(cow, calf), listOf(event(Kind.BRED, "2026-01-01").copy(sire = "A1")))
        assertEquals(cow, herd.mother(calf))
        assertEquals("A1", herd.sireOf(calf))
        assertEquals("", herd.sireOf(calf.copy(born = "2027-10-11")))
        assertEquals(cow, herd.cowTagged(" 12 "))
        assertNull(herd.cowTagged("301"))
        assertTrue(toCsv(herd).contains("\"12\",\"A1\""))
    }
}
