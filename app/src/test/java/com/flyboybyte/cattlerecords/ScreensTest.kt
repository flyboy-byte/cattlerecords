package com.flyboybyte.cattlerecords

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Every screen draws with data in it, and the main taps reach the right place. Not a look check. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.now()
    private val herd = Herd(
        listOf(Animal("a", "214", milk = true), Animal("b", "", type = "Calf", motherId = "a")),
        listOf(Event(animalId = "a", kind = Kind.BRED, date = today.minusDays(230).toString(), sire = "A1")),
        listOf(BullStint(dateIn = today.minusDays(270).toString())),
        listOf(Expense(date = today.toString(), cents = 4500, what = "hay")),
    )
    private val went = mutableListOf<String>()
    private var screen by mutableStateOf("home")

    private fun show() = compose.setContent {
        val nav = Nav(go = { went.add(it); screen = it }, back = {}, replace = {}, home = {}, tab = { went.add(it) })
        AppTheme { key(screen) { Screen(screen, herd, nav) {} } }
    }

    @Test fun everyScreenDraws() {
        show()
        listOf("home", "find", "add", "add/milk", "bull", "expenses", "addmenu", "addmany", "calfof/a", "animal/a", "animal/b", "edit/a", "pick/a")
            .plus(Kind.entries.map { "log/a/${it.name}" })
            .forEach {
                screen = it
                compose.waitForIdle()
                compose.onAllNodes(isRoot()).onFirst().assertExists()
            }
    }

    @Test fun tabsLeadToTheMainPages() {
        show()
        listOf("Herd", "Add", "Money").forEach { compose.onNodeWithText(it).performClick() }
        assertEquals(listOf("find", "addmenu", "expenses"), went)
    }

    @Test fun calfRowsSayWhichCow() {
        screen = "find"
        show()
        compose.onNodeWithText("From cow 214", useUnmergedTree = true).assertExists()
    }

    @Test fun everyHerdViewDraws() {
        screen = "find"
        show()
        listOf("Tags", "Family", "Years", "List").forEach { compose.onNodeWithText(it).performClick() }
        listOf("Beef", "Milk").forEach { compose.onNodeWithText(it).performClick() }
    }

    @Test fun bornDeadHidesTheTagBox() {
        screen = "log/a/CALVED"
        show()
        compose.onNodeWithText("Calf tag number").assertExists()
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        compose.onNodeWithText("Calf tag number").assertDoesNotExist()
    }
}
