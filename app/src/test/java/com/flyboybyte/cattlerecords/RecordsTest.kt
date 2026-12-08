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

    @Test fun duplicateTags() {
        assertTrue(tagTaken(listOf(cow), " 12 "))
        assertFalse(tagTaken(listOf(cow), "12", exceptId = "a"))
        assertFalse(tagTaken(listOf(cow), "12", "Green"))
    }

    @Test fun numericTagOrder() =
        assertEquals(listOf("9", "10", "B1"), listOf("B1", "10", "9").map { Animal(tag = it) }.sortedWith(byTag).map { it.tag })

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

    @Test fun blankTagsNeverClash() = assertFalse(tagTaken(listOf(Animal(tag = "")), ""))

    @Test fun calfKnowsItsMotherAndSire() {
        val calf = Animal("c", "301", type = "Calf", born = "2026-10-11", motherId = "a")
        val herd = Herd(listOf(cow, calf), listOf(event(Kind.BRED, "2026-01-01").copy(sire = "A1")))
        assertEquals(cow, herd.mother(calf))
        assertEquals("A1", herd.sireOf(calf))
        assertEquals("", herd.sireOf(calf.copy(born = "2027-10-11")))
    }

    @Test fun colorsSortAndAreNamed() {
        val green = Animal("g", "1", color = "Green")
        assertEquals(listOf(cow, green), listOf(green, cow).sortedWith(byTag))
        assertEquals("12", Herd(listOf(cow)).nameOf(cow))
        assertEquals("yellow 12", Herd(listOf(cow, green)).nameOf(cow))
    }

    @Test fun remindersSpeakUpOnlyWhenAskedAndNear() {
        val herd = Herd(listOf(Animal("m", "5", milk = true)), listOf(Event(animalId = "m", kind = Kind.HEAT, date = "2026-12-01")))
        fun on(day: String, wanted: Set<String> = REMINDERS.toSet()) =
            remindersFor(herd, java.time.LocalDate.parse(day), wanted).map { it.what }
        assertEquals(emptyList<String>(), on("2026-12-20"))
        assertEquals(listOf("Watch for heat"), on("2026-12-21"))
        assertEquals(emptyList<String>(), on("2026-12-21", setOf("Calf due")))
    }

    @Test fun dictationBecomesSeparateTasks() {
        assertEquals(listOf("Check the cows", "Ride fence", "Order 2 bags"), splitTasks("1. Check the cows\n- Ride fence\n\nOrder 2 bags\n"))
    }

    @Test fun voiceHelpers() {
        val file = wav(ByteArray(3200))
        assertEquals(3244, file.size)
        assertEquals("RIFF", String(file, 0, 4))
        assertEquals("Daisy", asName(" Daisy. "))
    }

    @Test fun milkCowDates() {
        val milker = Animal("m", "5", milk = true)
        val today = java.time.LocalDate.parse("2026-12-05")
        fun dates(vararg e: Pair<Kind, String>) =
            milkDates(Herd(listOf(milker), e.map { Event(animalId = "m", kind = it.first, date = it.second) }), today)
                .map { it.what to it.date.toString() }
        assertEquals(listOf("Watch for heat" to "2026-12-22"), dates(Kind.HEAT to "2026-12-01"))
        assertEquals(
            listOf("Watch for heat" to "2026-12-22", "Preg check" to "2027-01-05", "Dry off" to "2027-07-12", "Calf due" to "2027-09-10"),
            dates(Kind.BRED to "2026-12-01"),
        )
        // Back in heat three weeks after AI: she didn't take.
        assertEquals(listOf("Watch for heat" to "2026-12-25"), dates(Kind.BRED to "2026-11-10", Kind.HEAT to "2026-12-04"))
        assertEquals(listOf("Dry off", "Calf due"), dates(Kind.BRED to "2026-11-01", Kind.PREGNANT to "2026-12-04").map { it.first })
        assertEquals(emptyList<MilkDate>(), Herd(listOf(milker)).mamas(2026))
    }

    @Test fun mamasAndThisYearsCalving() {
        val kept = Animal("k", "20", type = "Calf", sex = "Heifer", born = "2024-03-01")
        val young = Animal("y", "21", type = "Calf", sex = "Heifer", born = "2026-03-02", motherId = "a")
        val steer = Animal("s", "22", type = "Calf", sex = "Steer", born = "2024-03-01")
        val herd = Herd(listOf(cow, kept, young, steer), listOf(Event(animalId = "k", kind = Kind.CALVED, date = "2026-03-09", stillborn = true)))
        assertEquals(listOf(cow, kept), herd.mamas(2026))
        assertEquals(Calving("2026-03-02", listOf(young), 0), herd.calving(cow, 2026))
        assertEquals(1, herd.calving(kept, 2026)!!.dead)
        assertNull(herd.calving(cow, 2025))
    }

    @Test fun aPastYearKeepsCowsThatHaveSinceLeft() {
        val sold = Animal("o", "30", born = "2019-03-01", status = Status.SOLD)
        val goneBefore = Animal("g", "31", born = "2019-03-01", status = Status.DIED)
        val young = Animal("y", "32", type = "Calf", sex = "Heifer", born = "2025-03-02", motherId = "o")
        val herd = Herd(
            listOf(sold, goneBefore, young),
            listOf(Event(animalId = "o", kind = Kind.SOLD, date = "2026-10-01"), Event(animalId = "g", kind = Kind.DIED, date = "2024-01-05")),
        )
        assertEquals(listOf(sold), herd.mamasIn(2025))
        assertEquals(emptyList<Animal>(), herd.mamas(2026))
        assertEquals(2025, herd.firstCalvingYear())
    }

    @Test fun herCalvingRecordAndTheYearsCounts() {
        val mum = Animal("m", "12", born = "2018-03-01")
        val a = Animal("1", "101", type = "Calf", sex = "Heifer", born = "2024-03-10", motherId = "m")
        val b = Animal("2", "201", type = "Calf", sex = "Steer", born = "2025-03-05", motherId = "m", status = Status.SOLD)
        val herd = Herd(
            listOf(mum, a, b),
            listOf(Event(animalId = "m", kind = Kind.CALVED, date = "2026-03-01", stillborn = true), Event(animalId = "2", kind = Kind.SOLD, date = "2025-10-01")),
        )
        val births = herd.births(mum)
        assertEquals(listOf("2026-03-01" to 361L, "2025-03-05" to 360L, "2024-03-10" to null), births.map { it.date to it.sinceLast })
        assertEquals(2024, everyYearSince(births, 2026))
        assertNull(everyYearSince(births, 2028))
        assertNull(everyYearSince(births.drop(1), 2026))
        assertEquals(YearCount(born = 1, heifers = 0, steers = 1, dead = 0, kept = 0, sold = 1, died = 0), herd.yearCount(2025))
        assertEquals(1, herd.yearCount(2026).dead)
        assertEquals(2024, herd.firstYear())
    }

    @Test fun aMilkCowsTriesAndCalfCrops() {
        fun e(kind: Kind, date: String, sire: String = "") = Event(animalId = "m", kind = kind, date = date, sire = sire)
        val history = listOf(
            e(Kind.BRED, "2025-07-01", "Ace"), e(Kind.CALVED, "2026-04-10"),
            e(Kind.BRED, "2026-07-01", "Ace"), e(Kind.OPEN, "2026-08-05"), e(Kind.BRED, "2026-08-09", "Dutch"),
        )
        assertEquals(
            listOf(Cycle("2026-07-01", "Dutch", 2, "waiting"), Cycle("2025-07-01", "Ace", 1, "2026-04-10")),
            cycles(history),
        )
        val mum = Animal("a", "12", born = "2018-03-01")
        val calf = Animal("c", "101", type = "Calf", sex = "Heifer", born = "2025-03-10", motherId = "a")
        assertEquals(
            listOf(Crop(2026, 1, 0, 0, 0, 0, ""), Crop(2025, 1, 1, 0, 1, 0, "2025-03-10")),
            Herd(listOf(mum, calf)).crops(2026),
        )
    }

    @Test fun aSavedCopyReadsBackAndSpreadsheetCellsAreSafe() {
        val herd = Herd(listOf(Animal("a", "12", name = "=1+1, \"Red\"")))
        assertTrue(cowsCsv(herd).contains("\"'=1+1, \"\"Red\"\"\""))
        assertTrue(runCatching { readCopy("{\"app\":\"other\",\"rows\":[]}") }.isFailure)
        assertTrue(sheetHtml("x", listOf(listOf("<b>"))).contains("&lt;b&gt;"))
        assertTrue(inside(5 to 5, points("0,0 10,0 10,10 0,10")))
        assertTrue(!inside(15 to 5, points("0,0 10,0 10,10 0,10")))
    }

    @Test fun familyLineGoesBothWays() {
        val mum = Animal("m", "2", motherId = "a")
        val calf = Animal("c", "3", motherId = "m")
        val herd = Herd(listOf(cow, mum, calf))
        assertEquals(listOf(cow, mum), herd.ancestors(calf))
        assertEquals(listOf(cow to 0, mum to 1, calf to 2), herd.family(cow))
    }

    @Test fun loopedRecordsDoNotHang() {
        val herd = Herd(listOf(Animal("x", "1", motherId = "y"), Animal("y", "2", motherId = "x")))
        assertEquals(1, herd.ancestors(herd.animals[0]).size)
        assertEquals(2, herd.family(herd.animals[0]).size)
    }

    @Test fun tagRanges() {
        assertEquals(listOf("9", "10", "11"), tagRange("9", "11"))
        listOf("5" to "4", "1" to "400", "a" to "3", "" to "").forEach { assertTrue(tagRange(it.first, it.second).isEmpty()) }
    }

}
