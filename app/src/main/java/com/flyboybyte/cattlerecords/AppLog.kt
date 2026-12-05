package com.flyboybyte.cattlerecords

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * A short diary of what the app did, kept on the phone until he saves it to Downloads.
 * Never write keys, codes, tokens or what was said into it.
 */
object AppLog {
    private const val MAX = 200_000
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private var file: File? = null
    private var crashes = false

    @Synchronized
    fun load(context: Context) {
        file = File(context.filesDir, "log.txt")
        if (!crashes) {
            crashes = true
            val next = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                add("CRASH " + error.stackTraceToString().take(4000))
                next?.uncaughtException(thread, error)
            }
        }
    }

    @Synchronized
    fun add(what: String) {
        val f = file ?: return
        runCatching {
            // Full: drop the older half.
            if (f.length() > MAX) f.writeText(f.readText().takeLast(MAX / 2).substringAfter('\n'))
            f.appendText(LocalDateTime.now().format(stamp) + "  " + what + "\n")
        }
    }

    @Synchronized
    fun text() = "Cow Records ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MODEL}\n" +
        (file?.takeIf { it.exists() }?.readText() ?: "")

    fun fileName() = "cow-records-log-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".txt"

    fun write(context: Context, to: Uri) =
        context.contentResolver.openOutputStream(to)!!.use { it.write(text().toByteArray()) }

    /** Straight into Downloads. Android 10 and up; older phones are asked where to put it. */
    @androidx.annotation.RequiresApi(29)
    fun saveToDownloads(context: Context): String {
        val name = fileName()
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        write(context, context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!)
        return name
    }
}
