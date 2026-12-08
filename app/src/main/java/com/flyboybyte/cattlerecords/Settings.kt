package com.flyboybyte.cattlerecords

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.SharedPreferences
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder

data class Palette(val paper: Color, val ink: Color, val soft: Color, val line: Color, val accent: Color, val info: Color)

private fun palette(paper: Long, ink: Long, soft: Long, line: Long, accent: Long, info: Long) =
    Palette(Color(paper), Color(ink), Color(soft), Color(line), Color(accent), Color(info))

/** All the record book, in a few colors. Every one is dark on light for reading outside. */
val PALETTES = linkedMapOf(
    "Paper" to palette(0xFFFBF5E6, 0xFF2A2118, 0xFF5A4C3A, 0xFFBBA77F, 0xFF8C2F1B, 0xFFEFE6CC),
    "Green" to palette(0xFFF1F4E9, 0xFF1F2E1F, 0xFF475A44, 0xFFA9B795, 0xFF7A4A12, 0xFFE0E7D2),
    "Blue" to palette(0xFFEFF3F8, 0xFF16263A, 0xFF40536B, 0xFFA5B6CC, 0xFF8C2F1B, 0xFFDEE6F0),
    "Bright" to palette(0xFFFFFFFF, 0xFF000000, 0xFF333333, 0xFF999999, 0xFFA00000, 0xFFEEEEEE),
    "Feed sack" to palette(0xFFEBDDC0, 0xFF2B1D0E, 0xFF51402A, 0xFFA68D60, 0xFF8A2A14, 0xFFDCCBA5),
    "Barn" to palette(0xFFF8EDE6, 0xFF4A140F, 0xFF6B352C, 0xFFC99C8F, 0xFF9C2515, 0xFFF0DAD0),
    "Mint" to palette(0xFFE6F2EA, 0xFF10302B, 0xFF35544D, 0xFF8FB8AA, 0xFF9A3B1E, 0xFFD1E6DA),
    "Mustard" to palette(0xFFF7E9B5, 0xFF2E2405, 0xFF55481A, 0xFFB59F4E, 0xFF8A2E0E, 0xFFEDDA92),
    "Denim" to palette(0xFFDFE5EC, 0xFF13233F, 0xFF3A4B68, 0xFF8E9DB8, 0xFF93311F, 0xFFCBD4E0),
    "Plum" to palette(0xFFF3ECF2, 0xFF34173A, 0xFF58395C, 0xFFB79DBB, 0xFF8F2450, 0xFFE6D9E6),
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
    /** Tag colors folded away on the herd screen. This phone's own choice: it is never synced. */
    var folded by mutableStateOf(setOf<String>())
        private set
    /** One of [TAG_SHAPES]: whichever the farm's tags look like. This phone's own. */
    var tagShape by mutableStateOf(TAG_SHAPES.first())
        private set
    /** The day a copy of the records was last saved from this phone. */
    var copied by mutableStateOf("")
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
        folded = p.getStringSet("folded", emptySet())!!.toSet()
        tagShape = p.getString("tagShape", TAG_SHAPES.first())!!
        copied = p.getString("copied", "")!!
    }

    fun pickShape(name: String) {
        tagShape = name
        prefs?.edit()?.putString("tagShape", name)?.apply()
    }

    fun noteCopy(date: String) {
        copied = date
        prefs?.edit()?.putString("copied", date)?.apply()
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

    fun fold(color: String) {
        folded = if (color in folded) folded - color else folded + color
        prefs?.edit()?.putStringSet("folded", folded)?.apply()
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
        Themes(Settings.theme) { Settings.pickTheme(it) }
        Check("Bigger words", Settings.bigText) { Settings.setBig(it) }

        Heading("Ear tag shape")
        TagShapes(Settings.tagShape) { Settings.pickShape(it) }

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
        SyncSection()

        Heading("Keep a copy")
        BigButton("Save, bring back, spreadsheet") { nav.go("copy") }

        Heading("Updates")
        Body("Version " + BuildConfig.VERSION_NAME)
        Check("Look for updates", Updater.enabled) { Updater.setOn(context.applicationContext, it) }
        UpdateBanner()
        BigButton("Check for update") { Updater.check(context.applicationContext, asked = true) }
        if (Updater.checked.isNotBlank()) Body(Updater.checked)

        LogSection()
    }
}

@Composable
private fun SyncSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf(DEFAULT_SERVER) }
    var otherServer by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var stopping by rememberSaveable { mutableStateOf(false) }

    fun finish(work: suspend (SyncEngine) -> Unit) {
        scope.launch {
            val engine = Sync.load(context.applicationContext)
            try {
                work(engine)
                problem = ""
            } catch (e: Exception) {
                problem = if (e is SyncException) e.message!! else "Can't reach the server. Check your signal."
                AppLog.add("Sync choice failed. ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
            }
            Sync.now()
            Sync.refresh()
        }
    }

    Heading("Share with other phones")
    if (Sync.joined) {
        Body("This phone is sharing its records.")
        if (Sync.status.isNotBlank()) Body(Sync.status)
        BigButton("Sync now") { finish {} }
        BigButton("Stop sharing", color = Danger) { stopping = true }
    } else {
        Body("Type the 10-digit code to share records between phones.")
        Field("Code", code, { code = it.filter(Char::isDigit).take(10) }, digits = true)
        if (otherServer) Field("Server address", server, { server = it })
        BigButton(if (busy) "Joining…" else "Join") {
            if (busy) return@BigButton
            if (code.length != 10) {
                problem = "The code is 10 numbers."
                return@BigButton
            }
            busy = true
            problem = ""
            scope.launch {
                val app = context.applicationContext
                val engine = Sync.load(app)
                try {
                    engine.join(server, code, Build.MODEL)
                    code = ""
                    Sync.now()
                    Sync.refresh()
                } catch (e: Exception) {
                    problem = if (e is SyncException) e.message!! else "Can't reach the server. Check your signal."
                    AppLog.add("Join failed. ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
                }
                busy = false
            }
        }
        if (problem.isNotBlank()) Body(problem)
        if (!otherServer) Link("Use another server") { otherServer = true }
    }

    // Both were typed into already, so ask what to do.
    if (Sync.asking) Dialog(onDismissRequest = {}) {
        Popup("Both have cows") {
            Body("Put them together and a cow with the same tag color and number is counted once.")
            if (problem.isNotBlank()) Body(problem)
            BigButton("Put them together", primary = true) { finish { it.resolve(combine = true) } }
            BigButton("Use only the shared records") { finish { it.resolve(combine = false) } }
            BigButton("Cancel") { finish { it.leave() } }
        }
    }
    if (stopping) Confirm("Stop sharing? The records stay on this phone.", "Stop", { stopping = false }) {
        stopping = false
        finish { it.leave() }
    }
}

@Composable
private fun LogSection() {
    val context = LocalContext.current
    var said by rememberSaveable { mutableStateOf("") }
    fun save(work: () -> String) {
        said = runCatching(work).getOrElse { "Couldn't save the log. (${it.javaClass.simpleName})" }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { to ->
        if (to != null) save { AppLog.write(context, to); "Log saved." }
    }
    Heading("Log")
    Body("If something goes wrong, save this and send it.")
    BigButton("Save log to Downloads") {
        if (Build.VERSION.SDK_INT >= 29) save { "Saved in Downloads as " + AppLog.saveToDownloads(context) }
        else pick.launch(AppLog.fileName())
    }
    if (said.isNotBlank()) Body(said)
}

/** A new GitHub issue with the version filled in. The page is public, so nothing from the records or the log goes in. */
fun issueLink(): String =
    "https://github.com/flyboy-byte/cattlerecords/issues/new?body=" + URLEncoder.encode("\n\n\n---\n" + about(), "UTF-8")

private fun about() = "Cow Records ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}"

/** What he typed plus the version and phone, to this app's own server. No account or code. Blocking. */
fun sendFeedback(text: String, server: String = DEFAULT_SERVER) {
    post("$server/feedback", "", JSONObject().put("text", text.trim()).put("about", about()))
}

@Composable
fun FeedbackScreen(nav: Nav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var said by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Page("Feedback", nav.back) {
        Body("No account needed. Only what you type is sent, with the app version and phone model.")
        Field("What's wrong, or what would help?", text, { text = it.take(2000); said = "" }, lines = 3)
        MicButton(tidy = false, names = emptyList()) { text = (text + " " + it).trim() }
        BigButton(if (busy) "Sending…" else "Send", primary = true) {
            if (busy || text.isBlank()) return@BigButton
            busy = true
            scope.launch {
                said = try {
                    withContext(Dispatchers.IO) { sendFeedback(text) }
                    text = ""
                    "Sent. Thank you."
                } catch (e: Exception) {
                    AppLog.add("Feedback failed. ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
                    if (e is SyncException) e.message!! else "Couldn't send. Check your signal."
                }
                busy = false
            }
        }
        if (said.isNotBlank()) Body(said)
        Link("Or open a GitHub issue (public, needs an account)") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(issueLink()))) }
                .onFailure { said = "No web browser found." }
        }
    }
}
