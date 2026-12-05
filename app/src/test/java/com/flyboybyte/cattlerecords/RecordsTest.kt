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
        listOf("{}", "nonsense", """{"version":1,"animals":[{}],"events":[]}""", orphan).forEach {
            assertTrue(it, runCatching { fromBackup(it) }.isFailure)
        }
    }

    @Test fun csvEscapesQuotesAndFormulas() =
        assertTrue(toCsv(Herd(listOf(cow.copy(tag = "a\"b", name = "=1+1")))).contains("\"a\"\"b\",\"'=1+1\""))
}
