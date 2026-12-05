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
        val herd = Herd(
            listOf(
                Animal("a", "214", "Bessie", milk = true, born = "2021-03-04", motherId = "g"), Animal("b", "118", motherId = "g"),
                Animal("g", "12", "Old Red", born = "2017-02-01"),
                Animal("c", "301", type = "Calf", sex = "Bull", motherId = "a"), Animal("d", "7", color = "Green", type = "Calf", sex = "Heifer", born = ago(3), motherId = "b"),
                Animal("e", "119"), Animal("f", "120"), Animal("h", "121", color = "Green"),
            ),
            listOf(
                Event(animalId = "a", kind = Kind.BRED, date = ago(230), sire = "Angus 7A"),
                Event(animalId = "a", kind = Kind.TREATED, date = ago(2), medicine = "Penicillin", holdDays = 10),
            ),
            listOf(BullStint(dateIn = ago(270), dateOut = ago(200))),
            listOf(Expense(date = ago(5), cents = 45000, what = "Hay")),
        )
        var screen by mutableStateOf("home")
        compose.setContent {
            AppTheme { key(screen) { Screen(screen, herd, Nav({}, {}, {}, {})) {} } }
        }
        listOf("home", "home:▸", "import", "match", "calf/b", "animal/a", "more", "add", "today", "milk", "milk:Calendar").forEach {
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
