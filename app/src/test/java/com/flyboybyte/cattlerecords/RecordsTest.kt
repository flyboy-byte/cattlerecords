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
