package com.flyboybyte.cattlerecords

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Draws screens to PNGs so layout can be looked at without a phone: SHOTS=<dir> ./gradlew testDebugUnitTest */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
class ShotsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun draw() {
        val dir = System.getenv("SHOTS")
        assumeTrue(dir != null)
        val today = LocalDate.now()
        fun ago(n: Long) = today.minusDays(n).toString()
        val year = today.year
        fun cow(tag: String, mom: String? = null) = Animal(tag, tag, born = "2019-03-10", motherId = mom)
        fun calf(tag: String, mom: String, born: String, sex: String = "Heifer") =
            Animal("c$tag", tag, color = "Green", type = "Calf", sex = sex, born = born, motherId = mom)
        val herd = Herd(
            listOf(
                cow("12"), cow("40"), cow("87", "12"), cow("103"), cow("118", "12"), cow("133"), cow("140", "40"),
                calf("301", "12", "$year-03-02"), calf("302", "40", "$year-03-04", "Steer"), calf("303", "103", "$year-03-06"),
                calf("304", "118", "$year-03-09", "Steer"),
                Animal("m1", "", "Daisy", milk = true), Animal("m2", "", "Clover", milk = true, a2 = "A1A2"),
                Animal("m3", "8", "Bell", milk = true, a2 = "A2A2"),
            ),
            listOf(
                Event(animalId = "m1", kind = Kind.BRED, date = ago(10)),
                Event(animalId = "m2", kind = Kind.HEAT, date = ago(6)),
                Event(animalId = "m3", kind = Kind.BRED, date = ago(200)),
                Event(animalId = "m3", kind = Kind.PREGNANT, date = ago(160)),
            ),
            tasks = listOf(Task(text = "Fix the north fence", created = ago(3)), Task(text = "Order mineral", created = ago(2)), Task(text = "Call the AI tech", done = true, created = ago(5))),
        )
        var screen by mutableStateOf("home")
        compose.setContent {
            AppTheme { key(screen) { Screen(screen, herd, Nav({}, {}, {}, {})) {} } }
        }
        listOf("home", "home:▸", "import", "match", "calf/133", "animal/12", "more", "addmilk", "milk", "milk:Bell", "calendar", "todo", "settings").forEach {
            screen = it.substringBefore(":")
            compose.waitForIdle()
            if (":" in it) compose.onAllNodesWithText(it.substringAfter(":")).onFirst().performClick()
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(dir, it.replace('/', '-').replace(':', '-') + ".png").outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        }
    }
}
