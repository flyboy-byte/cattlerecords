package com.flyboybyte.cattlerecords

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Holds the screens to docs/DESIGN.md. If this fails, use the app's own piece instead of loosening the rule. */
class DesignTest {
    private val sources = File("src/main/java/com/flyboybyte/cattlerecords").listFiles()!!.filter { it.extension == "kt" }

    /** Lines matching [rule] in every file not in [allowed], as "File.kt:12 text". */
    private fun found(rule: Regex, vararg allowed: String) = sources.filter { it.name !in allowed }.flatMap { file ->
        file.readLines().withIndex().filter { !it.value.startsWith("import ") && rule.containsMatchIn(it.value) }
            .map { "${file.name}:${it.index + 1} ${it.value.trim()}" }
    }

    private fun none(why: String, rule: Regex, vararg allowed: String) = assertEquals(why, emptyList<String>(), found(rule, *allowed))

    @Test fun noStockAndroidLook() = none(
        "Use Confirm, DatePick, TickBox, Mark, Link or BigButton (Retro.kt, Ui.kt)",
        Regex("""\b(AlertDialog|DatePickerDialog|DatePicker|TimePicker|Switch|Checkbox|RadioButton|TextButton|IconButton|OutlinedButton|FilledTonalButton|ElevatedButton|Card|ElevatedCard|Chip|FilterChip|AssistChip|DropdownMenu|ModalBottomSheet|FloatingActionButton|Snackbar|Toast|TopAppBar|NavigationBar|Slider)\b\s*[({.]"""),
    )

    @Test fun oneButtonAndOneTextBox() = none("Use BigButton or Field", Regex("""\b(Button|OutlinedTextField|TextField)\s*\("""), "Ui.kt")

    @Test fun colorsComeFromTheBook() =
        none("Add a named color to Ui.kt or the palette", Regex("""Color\(0x|Color\.(White|Black|Red|Gray|Blue|Green|Yellow)\b"""), "Ui.kt", "Settings.kt")

    @Test fun everyThemeReadsOutdoors() {
        fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Float {
            val (x, y) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (x + 0.05f) / (y + 0.05f)
        }
        val weak = PALETTES.flatMap { (name, p) ->
            listOf("ink" to p.ink, "soft" to p.soft, "accent" to p.accent, "danger" to Danger)
                .flatMap { (what, c) -> listOf(p.paper, p.info).filter { contrast(c, it) < 4.5f }.map { "$name $what ${contrast(c, it)}" } }
        }
        assertEquals(emptyList<String>(), weak)
    }

    @Test fun squareCorners() = none("Use Square", Regex("""RoundedCornerShape|CircleShape"""), "Ui.kt")

    @Test fun wordsBigEnoughToReadOutside() = none("15sp is the smallest", Regex("""fontSize = (\d|1[0-4])\.sp"""))
}
