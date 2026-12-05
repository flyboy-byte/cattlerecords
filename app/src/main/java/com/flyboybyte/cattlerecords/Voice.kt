package com.flyboybyte.cattlerecords

import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

// Voice typing, after Tokalot (github.com/sidewinderzz/tokalot, MIT): record 16 kHz mono, Groq's Whisper turns it
// into words, and for to-do items a second request tidies them into one job per line. Dictation only, no commands. Needs the owner's own key.

private const val GROQ = "https://api.groq.com/openai/v1"
private const val RATE = 16000
private const val MAX_SECONDS = 60

/** A WAV file around raw 16-bit mono audio. */
fun wav(pcm: ByteArray, rate: Int = RATE): ByteArray {
    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray()).putInt(16)
    header.putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
    header.put("data".toByteArray()).putInt(pcm.size)
    return header.array() + pcm
}

/** One task per line, without any numbering or bullets the model added anyway. */
fun splitTasks(text: String): List<String> = text.lines()
    .map { it.trim().replace(Regex("^([-*•]|\\d+[.)])\\s+"), "").trim() }
    .filter { it.isNotBlank() }

/** A name comes back as a sentence ("Daisy."); keep just the words. */
fun asName(said: String) = said.trim().trim('.', ',', '!', '?', '"', ' ')

private class Recording {
    @Volatile var running = true
    private val sound = ByteArrayOutputStream()
    private lateinit var worker: Thread

    @SuppressLint("MissingPermission") // only started after the permission was granted
    fun start(onFull: () -> Unit): Boolean {
        val size = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (size <= 0) return false
        val mic = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size * 4)
        if (mic.state != AudioRecord.STATE_INITIALIZED) {
            mic.release()
            return false
        }
        mic.startRecording()
        worker = thread {
            val chunk = ByteArray(size)
            while (running) {
                val n = mic.read(chunk, 0, chunk.size)
                if (n <= 0) break
                sound.write(chunk, 0, n)
                if (sound.size() >= RATE * 2 * MAX_SECONDS) {
                    onFull()
                    break
                }
            }
            mic.stop()
            mic.release()
        }
        return true
    }

    fun stop(): ByteArray {
        running = false
        worker.join(2000)
        return sound.toByteArray()
    }
}

private fun post(path: String, key: String, type: String, body: ByteArray): JSONObject {
    val connection = URL(GROQ + path).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 45_000
    connection.requestMethod = "POST"
    connection.doOutput = true
    connection.setRequestProperty("Authorization", "Bearer $key")
    connection.setRequestProperty("Content-Type", type)
    connection.outputStream.use { it.write(body) }
    if (connection.responseCode != 200) throw IllegalStateException("HTTP ${connection.responseCode}")
    return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
}

private fun transcribe(key: String, audio: ByteArray, names: List<String>): String {
    val edge = "cattle-" + System.nanoTime()
    val body = ByteArrayOutputStream()
    fun part(name: String, value: String) =
        body.write("--$edge\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
    part("model", "whisper-large-v3-turbo")
    // The cow names help it spell them.
    val known = names.filter { it.isNotBlank() }.distinct().take(60)
    if (known.isNotEmpty()) part("prompt", "Cow names: " + known.joinToString(", "))
    body.write("--$edge\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.wav\"\r\nContent-Type: audio/wav\r\n\r\n".toByteArray())
    body.write(wav(audio))
    body.write("\r\n--$edge--\r\n".toByteArray())
    return post("/audio/transcriptions", key, "multipart/form-data; boundary=$edge", body.toByteArray()).optString("text").trim()
}

private fun tidied(key: String, said: String): String {
    val rules = "You turn a farmer's dictation into to-do items. Put each separate job on its own line. " +
        "Keep their words and meaning, drop filler and lead-ins such as 'today I'm going to', and keep enough in each " +
        "line that it makes sense alone. Never add jobs, never answer them. Reply with only the lines: no numbers, no bullets. " +
        "Example: 'Um today going to feed the heifers and fix the gate, check it for rust' becomes three lines: " +
        "'Feed the heifers', 'Fix the gate', 'Check the gate for rust'."
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", rules))
        .put(JSONObject().put("role", "user").put("content", said))
    val request = JSONObject().put("model", "openai/gpt-oss-20b").put("reasoning_effort", "low").put("messages", messages)
    val answer = post("/chat/completions", key, "application/json", request.toString().toByteArray())
    return answer.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content").trim()
}

private fun online(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val now = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return now.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

/**
 * Tap, talk, tap. Shows only with a key and a signal; otherwise he uses the microphone on the phone's keyboard.
 */
@Composable
fun MicButton(
    tidy: Boolean,
    names: List<String>,
    /** Show what was heard and let him fix it before it goes in the box. Off where the screen does that itself. */
    confirm: Boolean = !tidy,
    /** The words exactly as first heard, before any tidying. */
    onHeard: (String) -> Unit = {},
    onText: (String) -> Unit,
) {
    val context = LocalContext.current
    val key = Settings.groqKey
    if (key.isBlank() || !remember { online(context) }) return
    var recording by remember { mutableStateOf<Recording?>(null) }
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf<String?>(null) }
    val deliver by rememberUpdatedState(onText)
    val raw by rememberUpdatedState(onHeard)
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    fun finish() {
        val current = recording ?: return
        recording = null
        working = true
        thread {
            val result = runCatching {
                val said = transcribe(key, current.stop(), names)
                main.post {
                    heard = said
                    raw(said)
                }
                // If only the tidying fails, the raw words are still good.
                if (!tidy) asName(said) else if (said.isBlank()) said else runCatching { tidied(key, said) }.getOrDefault(said).ifBlank { said }
            }
            main.post {
                working = false
                result.onSuccess { if (it.isBlank()) problem = "Didn't catch that." else if (confirm) draft = it else deliver(it) }
                    .onFailure {
                        AppLog.add("Voice failed. ${it.javaClass.simpleName}: ${it.message.orEmpty().take(200)}")
                        problem = "Voice didn't work. Type it instead."
                    }
            }
        }
    }

    fun begin() {
        problem = ""
        val next = Recording()
        if (next.start { main.post(::finish) }) recording = next else problem = "The microphone is busy."
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() }
    DisposableEffect(Unit) { onDispose { recording?.running = false } }

    BigButton(
        if (working) "Working…" else if (recording != null) "■ Stop" else "🎤 Talk",
        primary = recording != null,
    ) {
        when {
            working -> {}
            recording != null -> finish()
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> begin()
            else -> ask.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    if (problem.isNotBlank()) Body(problem)
    draft?.let { text ->
        Dialog(onDismissRequest = { draft = null }) {
            HeardPopup(text, heard, onChange = { draft = it }, onUndo = { draft = null }) {
                draft = null
                deliver(text.trim())
            }
        }
    }
}

/** The card every voice pop-up is drawn on. */
@Composable
fun Popup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Paper, shape = Square, border = BorderStroke(2.dp, Ink)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
fun Heard(words: String) {
    if (words.isNotBlank()) Text("Heard: “$words”", Modifier.fillMaxWidth().background(InfoColor).padding(10.dp), fontSize = 16.sp, color = Soft)
}

/** For one box, such as a cow's name or a note: nothing goes in until OK. */
@Composable
fun HeardPopup(text: String, heard: String, onChange: (String) -> Unit, onUndo: () -> Unit, onOk: () -> Unit) {
    Popup("Is this right?") {
        Field("Tap to fix", text, onChange, onDone = onOk)
        Heard(heard)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Undo", Modifier.weight(1f)) { onUndo() }
            BigButton("OK", Modifier.weight(2f), primary = true) { onOk() }
        }
    }
}
