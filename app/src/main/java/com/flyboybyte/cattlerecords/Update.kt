package com.flyboybyte.cattlerecords

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// Self-update, the way FocusFence does it: ask GitHub when the app is opened, show a banner, and do nothing until
// he taps. Android's own install screen still asks. This is the only thing the app uses the internet for.

private const val REPO = "flyboy-byte/cattlerecords"
private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
private const val CHECK_EVERY_MS = 20 * 60_000L

data class Offer(val version: String, val url: String)

/** Is 1.10.0 newer than 1.9.0? Anything that isn't X.Y.Z never is. */
fun newer(candidate: String, installed: String): Boolean {
    fun parts(v: String) = v.split(".").map { it.toIntOrNull() ?: return null }.takeIf { it.size == 3 }
    val a = parts(candidate) ?: return false
    val b = parts(installed) ?: return false
    return (0..2).firstOrNull { a[it] != b[it] }?.let { a[it] > b[it] } ?: false
}

/** Only a full release, only a newer one, only an APK from this repo's own downloads. */
fun offerFrom(json: String, installed: String): Offer? {
    val release = JSONObject(json)
    if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
    val tag = release.optString("tag_name")
    val version = tag.removePrefix("v")
    if (!newer(version, installed)) return null
    val assets = release.optJSONArray("assets") ?: return null
    return (0 until assets.length()).map { assets.getJSONObject(it).optString("browser_download_url") }
        .firstOrNull { it.startsWith("$DOWNLOADS$tag/") && it.endsWith(".apk") }
        ?.let { Offer(version, it) }
}

object Updater {
    var offer by mutableStateOf<Offer?>(null)
        private set
    /** What the banner says while working or after a problem; blank when waiting for a tap. */
    var status by mutableStateOf("")
    @Volatile private var busy = false
    private var lastCheck = 0L

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "CattleRecords")
    }

    fun check(context: Context) {
        val now = System.currentTimeMillis()
        if (busy || now - lastCheck < CHECK_EVERY_MS) return
        thread {
            // No signal is normal here: stay quiet and try again the next time he opens the app.
            runCatching {
                val connection = open("https://api.github.com/repos/$REPO/releases/latest")
                check(connection.responseCode == 200)
                offer = offerFrom(connection.inputStream.bufferedReader().use { it.readText() }, BuildConfig.VERSION_NAME)
                lastCheck = now
            }
        }
    }

    fun install(context: Context) {
        val app = context.applicationContext
        val found = offer ?: return
        if (busy) return
        if (!app.packageManager.canRequestPackageInstalls()) {
            status = "Switch on \"Allow\", come back, and tap Update again."
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        busy = true
        status = "Downloading…"
        thread {
            val apk = File(app.cacheDir, "update.apk")
            try {
                val connection = open(found.url)
                check(connection.responseCode == 200)
                connection.inputStream.use { from -> apk.outputStream().use { from.copyTo(it) } }
                // Android refuses another signer; this catches a wrong or broken file with a clearer message.
                val got = app.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_META_DATA)
                check(got?.packageName == app.packageName)
                hand(app, apk)
                status = ""
            } catch (e: Exception) {
                status = "That didn't work. Check your signal and try again."
            } finally {
                apk.delete()
                busy = false
            }
        }
    }

    private fun hand(app: Context, apk: File) {
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(app.packageName)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Mutable: the installer adds its status and confirm screen to it.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(app, id, Intent(app, InstallResultReceiver::class.java), flags).intentSender)
        }
    }
}

/** Android's answer to the install: show its confirm screen, or say it failed. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Updater.status = "The update was not installed. Tap Update to try again."
        }
    }
}

@Composable
fun UpdateBanner() {
    val offer = Updater.offer ?: return
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().border(2.dp, Red, Square).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("A new version is ready (${offer.version})", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (Updater.status.isNotBlank()) Text(Updater.status, fontSize = 17.sp)
        BigButton("Update", primary = true) { Updater.install(context) }
    }
}
