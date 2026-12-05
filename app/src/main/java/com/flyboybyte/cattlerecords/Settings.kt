package com.flyboybyte.cattlerecords

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

data class Palette(val paper: Color, val ink: Color, val soft: Color, val line: Color, val accent: Color, val info: Color)

private fun palette(paper: Long, ink: Long, soft: Long, line: Long, accent: Long, info: Long) =
    Palette(Color(paper), Color(ink), Color(soft), Color(line), Color(accent), Color(info))

/** All the record book, in a few colors. Every one is dark on light for reading outside. */
val PALETTES = linkedMapOf(
    "Paper" to palette(0xFFFBF5E6, 0xFF2A2118, 0xFF5A4C3A, 0xFFBBA77F, 0xFF8C2F1B, 0xFFEFE6CC),
    "Green" to palette(0xFFF1F4E9, 0xFF1F2E1F, 0xFF475A44, 0xFFA9B795, 0xFF7A4A12, 0xFFE0E7D2),
    "Blue" to palette(0xFFEFF3F8, 0xFF16263A, 0xFF40536B, 0xFFA5B6CC, 0xFF8C2F1B, 0xFFDEE6F0),
    "Bright" to palette(0xFFFFFFFF, 0xFF000000, 0xFF333333, 0xFF999999, 0xFFA00000, 0xFFEEEEEE),
)

/** Which date reminders can be switched on, by the name milkDates uses. */
val REMINDERS = listOf("Watch for heat", "Preg check", "Dry off", "Calf due")

object Settings {
    var theme by mutableStateOf("Paper")
        private set
    var bigText by mutableStateOf(false)
        private set
    var reminders by mutableStateOf(setOf<String>())
        private set
    var groqKey by mutableStateOf("")
        private set
    val palette get() = PALETTES[theme] ?: PALETTES.getValue("Paper")

    private var prefs: SharedPreferences? = null
    private var secret: SharedPreferences? = null

    fun load(context: Context) {
        val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        // Its own file so it can be left out of phone backups.
        val s = context.getSharedPreferences("secret", Context.MODE_PRIVATE)
        prefs = p
        secret = s
        theme = p.getString("theme", "Paper")!!
        bigText = p.getBoolean("bigText", false)
        reminders = p.getStringSet("reminders", emptySet())!!.toSet()
        groqKey = s.getString("groq", "")!!
    }

    fun pickTheme(name: String) {
        theme = name
        prefs?.edit()?.putString("theme", name)?.apply()
    }

    fun setBig(on: Boolean) {
        bigText = on
        prefs?.edit()?.putBoolean("bigText", on)?.apply()
    }

    fun setReminder(what: String, on: Boolean) {
        reminders = if (on) reminders + what else reminders - what
        prefs?.edit()?.putStringSet("reminders", reminders)?.apply()
    }

    fun saveKey(key: String) {
        // Copied keys pick up spaces, quotes and invisible characters.
        groqKey = key.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        secret?.edit()?.putString("groq", groqKey)?.apply()
    }
}

@Composable
fun SettingsScreen(nav: Nav) {
    val context = LocalContext.current
    var key by rememberSaveable { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Page("Settings", nav.back) {
        Heading("Colors")
        Choices(PALETTES.keys.toList(), Settings.theme) { Settings.pickTheme(it) }
        Check("Bigger words", Settings.bigText) { Settings.setBig(it) }

        Heading("Remind me about milk cows")
        REMINDERS.forEach { what ->
            Check(what, what in Settings.reminders) { on ->
                Settings.setReminder(what, on)
                if (on && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                Reminders.schedule(context.applicationContext)
            }
        }

        Heading("Voice typing")
        if (Settings.groqKey.isBlank()) {
            Body("Paste a Groq key to get a microphone button. Make one at console.groq.com/keys.")
            Field("Groq key", key, { key = it })
            BigButton("Save key") {
                Settings.saveKey(key)
                key = ""
            }
        } else {
            Body("Key saved, ending " + Settings.groqKey.takeLast(4) + ". What you say is sent to Groq to turn into words.")
            BigButton("Remove key", color = Danger) { Settings.saveKey("") }
        }
        Heading("Updates")
        Body("Version " + BuildConfig.VERSION_NAME)
        Check("Look for updates", Updater.enabled) { Updater.setOn(context.applicationContext, it) }
        UpdateBanner()
        BigButton("Check for update") { Updater.check(context.applicationContext, asked = true) }
        if (Updater.checked.isNotBlank()) Body(Updater.checked)
    }
}
