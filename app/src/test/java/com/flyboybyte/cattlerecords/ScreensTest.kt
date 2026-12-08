package com.flyboybyte.cattlerecords

import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The whole app against a real (in-memory) database, tapped the way he would. Not a look check. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), HerdDatabase::class.java)
        .allowMainThreadQueries().build()
    private val dao = db.dao()

    // Not closed on purpose: the screen is still reading it when a test ends, and it only lives in memory.

    private fun animals() = runBlocking { dao.animals().first() }
    private fun events() = runBlocking { dao.events().first() }
    private fun cow(tag: String) = animals().single { it.tag == tag }
    private fun text(t: String) = compose.onNodeWithText(t)
    private fun node(t: String) = compose.onNodeWithTag(t, useUnmergedTree = true)
    private fun until(check: () -> Boolean) = compose.waitUntil(30_000) { check() } // returns as soon as true; CI runners are slow

    private fun start() {
        compose.setContent { AppTheme { App(dao) } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Cow Records").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun importMatchAndCalve() {
        start()
        text("Add my herd").performClick()
        text("From").performTextInput("101")
        text("To").performTextInput("104")
        text("Show 4 numbers").performClick()
        node("row-102").performScrollTo().performClick() // sold long ago
        text("Add 3").performClick()
        until { animals().size == 3 }

        // Straight into matching: 101 is the mother of 104.
        node("pick-Yellow-101").performScrollTo().performClick()
        node("pick-Yellow-104").performScrollTo().performClick()
        until { cow("104").motherId == cow("101").id }
        text("Undo").performClick()
        until { cow("104").motherId == null }
        node("pick-Yellow-104").performScrollTo().performClick()
        until { cow("104").motherId == cow("101").id }
        text("Next mother").performClick()
        text("Done for now").performClick()

        // This year's calf for 103, with our own number pad.
        node("calf-Yellow-103").performScrollTo().performClick()
        listOf("5", "0", "1").forEach { node("key-$it").performClick() }
        text("Heifer").performScrollTo().performClick()
        node("key-Save").performClick()
        until { animals().size == 4 }
        val calf = cow("501")
        assertEquals(cow("103").id, calf.motherId)
        assertEquals("Heifer", calf.sex)
        assertEquals(LocalDate.now().toString(), calf.born)
        assertEquals("501", events().single().calfTag)

        // Wrong mother: un-matching takes the birth record away too.
        text("More").performClick()
        text("Match calves to mothers").performClick()
        node("pick-Yellow-103").performScrollTo().performClick()
        node("pick-Yellow-501").performScrollTo().performClick()
        until { cow("501").motherId == null && events().isEmpty() }
    }

    @Test fun theBookTurnsBackAYear() {
        val year = java.time.LocalDate.now().year
        runBlocking {
            dao.save(Animal("a", "12", born = "${year - 8}-03-01"))
            dao.save(Animal("c", "90", type = "Calf", sex = "Steer", born = "${year - 1}-03-04", motherId = "a"))
        }
        start()
        until { compose.onAllNodesWithText("$year · 0 of 1 calved").fetchSemanticsNodes().isNotEmpty() }
        node("year-back").performClick()
        text("${year - 1} · 1 of 1 calved").assertExists()
        text("+ calf").assertDoesNotExist()
        node("year-on").performClick()
        text("+ calf").assertExists()
    }

    @Test fun pregCheckDayWritesTheWholeBunch() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("b", "40"), Animal("c", "87"))) }
        start()
        node("tab-more").performClick()
        text("Preg check day").performScrollTo().performClick()
        node("yes-Yellow-12").performClick()
        node("no-Yellow-40").performClick()
        node("yes-Yellow-87").performClick()
        node("yes-Yellow-87").performClick() // taken back
        text("Save 2 checks").performClick()
        until { events().size == 2 }
        assertEquals(setOf("a" to Kind.PREGNANT, "b" to Kind.OPEN), events().map { it.animalId to it.kind }.toSet())

        // Back the same day to correct one: rewritten, not added.
        text("Preg check day").performScrollTo().performClick()
        node("yes-Yellow-40").performClick()
        text("Save 1 check").performClick()
        until { events().all { it.kind == Kind.PREGNANT } }
        assertEquals(2, events().size)
    }

    @Test fun countingAndNotingABunch() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("b", "40"))) }
        start()
        node("tab-more").performClick()
        text("Count the herd").performScrollTo().performClick()
        node("pick-Yellow-12").performClick()
        text("1 seen · 1 not yet").assertExists()
        text("Done counting").performClick()
        text("Add to the to-do list").performClick()
        until { runBlocking { dao.tasks().first() }.map { it.text } == listOf("Look for 40") }

        text("Note for several").performScrollTo().performClick()
        text("What happened").performTextInput("Wormed")
        text("Everyone · 2").performScrollTo().performClick()
        text("Save for 2").performClick()
        until { events().size == 2 }
        assertEquals(setOf("Wormed"), events().map { it.note }.toSet())
    }

    @Test fun aPastureIsDrawnByTappingItsCorners() {
        runBlocking { dao.save(Pasture("p", "North")) }
        start()
        node("tab-more").performClick()
        text("Pastures").performScrollTo().performClick()
        text("Map").performClick()
        text("North").performScrollTo().performClick()
        listOf(0.2f to 0.2f, 0.8f to 0.2f, 0.8f to 0.6f).forEach { (x, y) ->
            node("sheet").performTouchInput { click(Offset(width * x, height * y)) }
            compose.mainClock.advanceTimeBy(500)
        }
        text("Done").performClick()
        until { runBlocking { dao.plots().first() }.singleOrNull()?.let { points(it.points).size } == 3 }
    }

    @Test fun aDeletedCowIsPutBack() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("b", "13"))) }
        start()
        node("tag-Yellow-12").performClick()
        text("Delete this cow").performScrollTo().performClick()
        text("Delete").performClick()
        until { animals().size == 1 }
        node("tab-more").performClick()
        text("Sold cows").performScrollTo().performClick()
        text("Recently deleted (1)").performClick()
        text("Put 12 back").performClick()
        until { animals().size == 2 }
    }

    @Test fun colorStacksAreRememberedOnThisPhone() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.load(context)
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("b", "7", color = "Red"))) }
        start()
        node("stack-Red").performClick()
        node("tag-Red-7").assertDoesNotExist()
        node("tag-Yellow-12").assertExists()
        Settings.load(context) // what the next open does
        assertEquals(setOf("Red"), Settings.folded)
        node("stack-Red").performClick()
        node("tag-Red-7").assertExists()
        assertEquals(emptySet<String>(), Settings.folded)
    }

    @Test fun aCowCanBeDeletedFromHerPage() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("b", "13"))) }
        start()
        node("tag-Yellow-12").performClick()
        text("Delete this cow").performScrollTo().performClick()
        text("Delete").performClick()
        until { animals().map { it.tag } == listOf("13") }
    }

    @Test fun pregCheckAsksYesOrNo() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"))) }
        start()
        node("tag-Yellow-12").performClick()
        text("Preg check").performScrollTo().performClick()
        text("Save").performClick() // no answer yet
        assertEquals(0, events().size)
        text("Not pregnant").performClick()
        text("Save").performClick()
        until { events().singleOrNull()?.kind == Kind.OPEN }
    }

    @Test fun aDayIsPickedFromTheBooksOwnCalendar() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"))) }
        start()
        node("tag-Yellow-12").performClick()
        text("Note").performScrollTo().performClick()
        text("Date").performClick()
        node("back-year").performClick()
        val day = java.time.LocalDate.now().minusYears(1).withDayOfMonth(1)
        node("day-$day").performClick()
        compose.onNodeWithText(nice(day), substring = true).assertExists()
    }

    @Test fun cowsAreMovedBetweenPastures() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("b", "40"))); dao.save(Pasture("n", "North")); dao.save(Pasture("c", "Creek")) }
        start()
        text("More").performClick()
        text("Pastures").performClick()
        text("Move cows").performClick()
        text("Everyone · 2").performScrollTo().performClick()
        text("North").performScrollTo().performClick()
        text("Move 2 to North").performClick()
        until { runBlocking { dao.stays().first() }.size == 2 }
        node("pasture-North").performClick()
        text("Move these cows").performClick()
        text("Creek").performScrollTo().performClick()
        text("Move 2 to Creek").performClick()
        until { runBlocking { dao.stays().first() }.all { it.pastureId == "c" } }
        until { runBlocking { dao.pastures().first() }.single { it.id == "n" }.emptied.isNotEmpty() }
    }

    @Test fun milkCowsStayApart() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"), Animal("m", "5", milk = true))) }
        start()
        node("calf-Yellow-5").assertDoesNotExist()
        node("tab-milk").performClick()
        node("milk-5").performScrollTo().performClick()
        node("Heat-5").performScrollTo().performClick()
        text("Save").performClick()
        until { events().singleOrNull()?.kind == Kind.HEAT }
        node("AI'd-5").performScrollTo().performClick()
        text("Save").performClick()
        until { events().any { it.kind == Kind.BRED } }
        node("tab-more").performClick()
        text("Calendar").performScrollTo().performClick()
        compose.onAllNodesWithText("Watch for heat").onFirst().assertExists()
    }

    @Test fun milkCowsAreAddedByName() {
        start()
        node("tab-milk").performClick()
        node("add").performClick()
        listOf("Daisy", "Clover").forEach { name ->
            text("Her name").performTextInput(name)
            text("Add her").performClick()
            until { animals().any { it.name == name && it.milk } }
        }
        text("Done").performClick()
        node("milk-Daisy").performScrollTo().assertExists()
    }

    @Test fun todoAndSold() {
        runBlocking { dao.addAll(listOf(Animal("a", "12"))) }
        start()
        text("More").performClick()
        text("To-do list").performClick()
        text("New task").performTextInput("Fix fence")
        text("Add").performClick()
        until { runBlocking { dao.tasks().first() }.size == 1 }
        text("Fix fence").performScrollTo().performClick()
        until { runBlocking { dao.tasks().first() }.single().done }

        text("‹ Back").performClick()
        node("tab-home").performClick()
        node("tag-Yellow-12").performClick()
        text("Sold").performScrollTo().performClick()
        text("Save").performClick()
        until { cow("12").status == Status.SOLD }
        text("‹ Back").performClick()
        text("More").performClick()
        text("Sold cows").performClick()
        compose.onAllNodesWithText("Sold", substring = true).assertCountEquals(2) // the title, and her line
    }

    @Test fun popupsAfterTalking() {
        val tapped = mutableListOf<String>()
        compose.setContent {
            AppTheme {
                androidx.compose.foundation.layout.Column {
                    AddedPopup(
                        listOf(Task(text = "Check the cows"), Task(text = "Ride fence")), "check the cows and ride fence",
                        onFix = { tapped += "fix ${it.text}" }, onDrop = { tapped += "drop ${it.text}" },
                        onUndo = { tapped += "undo" }, onOk = { tapped += "ok" },
                    )
                    HeardPopup("Daisy", "Daisy.", onChange = {}, onUndo = { tapped += "no name" }, onOk = { tapped += "name" })
                }
            }
        }
        text("Added 2 items").assertExists()
        compose.onNodeWithContentDescription("Fix Ride fence").performClick()
        compose.onNodeWithContentDescription("Remove Check the cows").performClick()
        compose.onAllNodesWithText("Undo")[0].performClick()
        compose.onAllNodesWithText("OK")[0].performClick()
        compose.onAllNodesWithText("Undo")[1].performClick()
        compose.onAllNodesWithText("OK")[1].performClick()
        assertEquals(listOf("fix Ride fence", "drop Check the cows", "undo", "ok", "no name", "name"), tapped)
    }

    @Test fun everyScreenDraws() {
        val today = LocalDate.now().toString()
        runBlocking {
            dao.addAll(listOf(Animal("a", "214", milk = true), Animal("b", "214", color = "Green"), Animal("c", "", type = "Calf", motherId = "a", born = today)))
            dao.save(Event(animalId = "a", kind = Kind.TREATED, date = today, medicine = "x", holdDays = 5)) // an old record
        }
        var screen = androidx.compose.runtime.mutableStateOf("home")
        compose.setContent {
            AppTheme {
                val herd = Herd(animals(), events(), listOf(BullStint(dateIn = today)), tasks = listOf(Task(text = "Fix fence")))
                androidx.compose.runtime.key(screen.value) { Screen(screen.value, herd, Nav({}, {}, {}, {})) {} }
            }
        }
        (listOf("home", "import", "match", "more", "todo", "calendar", "past", "year", "pregday", "compare", "print", "count", "notemany", "map", "deleted", "clashes", "copy", "pastures", "settings", "feedback", "milk", "addmilk", "bull", "add", "add/milk", "calf/a", "animal/a", "animal/c", "edit/c") +
            Kind.entries.filter { it != Kind.CALVED && !it.retired }.map { "log/a/${it.name}" })
            .forEach {
                screen.value = it
                compose.waitForIdle()
                compose.onAllNodes(isRoot()).onFirst().assertExists()
            }
    }
}
