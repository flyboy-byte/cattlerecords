package com.flyboybyte.cattlerecords

import android.app.PendingIntent
import java.util.concurrent.TimeUnit
import androidx.work.WorkerParameters
import androidx.work.Worker
import androidx.work.WorkManager
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.Constraints
import android.app.NotificationManager
import android.app.NotificationChannel
import android.app.Notification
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
private const val PREFS = "update"
private const val CHANNEL = "app_updates"
private const val WORK = "update_check"
private const val NOTIFICATION = 2

data class Offer(val version: String, val url: String, val size: Long = 0, val notes: String = "")

/** The release's "- " lines, as plain "what's new" text for him. */
fun notesFrom(body: String) = body.lines().map { it.trim() }.filter { it.startsWith("- ") }
    .joinToString("\n") { "• " + it.removePrefix("- ").replace("*", "") }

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
    return (0 until assets.length()).map { assets.getJSONObject(it) }
        .firstOrNull { it.optString("browser_download_url").let { u -> u.startsWith("$DOWNLOADS$tag/") && u.endsWith(".apk") } }
        ?.let { Offer(version, it.optString("browser_download_url"), it.optLong("size"), notesFrom(release.optString("body"))) }
}

/**
 * Copied from FocusFence's behaviour: look every time the app is opened, and every 6 hours in the background; a
 * banner on the main screen and one notification per new version; nothing downloads until he taps Update. The last
 * answer is remembered, so the banner is there at once the next time, signal or not.
 */
object Updater {
    var offer by mutableStateOf<Offer?>(null)
        private set
    /** What the banner says while working or after a problem; blank when waiting for a tap. */
    var status by mutableStateOf("")
    /** What the Settings button shows after asking. */
    var checked by mutableStateOf("")
        private set
    var enabled by mutableStateOf(true)
        private set
    private var dismissed by mutableStateOf("")
    @Volatile private var checking = false
    @Volatile private var busy = false

    /** The offer to show: not one he said "Not now" to. */
    val banner get() = offer?.takeIf { enabled && it.version != dismissed }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context) {
        val p = prefs(context)
        enabled = p.getBoolean("enabled", true)
        dismissed = p.getString("dismissed", "")!!
        offer = p.getString("version", null)?.takeIf { newer(it, BuildConfig.VERSION_NAME) }
            ?.let { Offer(it, p.getString("url", "")!!, p.getLong("size", 0), p.getString("notes", "")!!) }
    }

    fun setOn(context: Context, on: Boolean) {
        enabled = on
        prefs(context).edit().putBoolean("enabled", on).apply()
        schedule(context)
    }

    fun dismiss(context: Context) {
        dismissed = offer?.version ?: return
        prefs(context).edit().putString("dismissed", dismissed).apply()
    }

    fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        if (!enabled) work.cancelUniqueWork(WORK)
        else work.enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "CattleRecords")
    }

    /** Asks GitHub and remembers the answer. Blocking; throws with no signal. */
    fun fetch(context: Context): Offer? {
        val connection = open("https://api.github.com/repos/$REPO/releases/latest")
        check(connection.responseCode == 200) { "GitHub answered ${connection.responseCode}" }
        val found = offerFrom(connection.inputStream.bufferedReader().use { it.readText() }, BuildConfig.VERSION_NAME)
        offer = found
        prefs(context).edit().putString("version", found?.version).putString("url", found?.url)
            .putLong("size", found?.size ?: 0).putString("notes", found?.notes).apply()
        return found
    }

    /** Every time the app is opened, with no waiting period. [asked] is the Settings button. */
    fun check(context: Context, asked: Boolean = false) {
        val app = context.applicationContext
        if (asked) {
            dismissed = ""
            prefs(app).edit().remove("dismissed").apply()
        }
        if (checking || (!asked && !enabled)) return
        checking = true
        if (asked) checked = "Looking…"
        thread {
            // No signal is normal here: stay quiet and look again the next time he opens the app.
            runCatching { fetch(app) }
                .onSuccess { found ->
                    if (found != null) AppLog.add("Update offered: ${found.version}")
                }
                .onSuccess { if (asked) checked = if (it == null) "You have the newest version." else "" }
                .onFailure {
                    android.util.Log.w("Update", "check failed", it)
                    AppLog.add("Update check failed. ${it.javaClass.simpleName}: ${it.message.orEmpty()}")
                    if (asked) checked = "Couldn't check. See that this app is allowed to use the network, then try again. " +
                        "(${it.javaClass.simpleName}: ${it.message.orEmpty()})"
                }
            checking = false
        }
    }

    /** One notification for each new version, so a swiped-away one doesn't keep coming back. */
    fun tell(context: Context, found: Offer) {
        val p = prefs(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (p.getString("told", "") == found.version || !manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            NOTIFICATION,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_note)
                .setContentTitle("Cow Records ${found.version} is ready").setContentText("Tap to update.")
                .setContentIntent(open).setAutoCancel(true).build(),
        )
        p.edit().putString("told", found.version).apply()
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
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: found.size
                connection.inputStream.use { from ->
                    apk.outputStream().use { to ->
                        val chunk = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = from.read(chunk)
                            if (n < 0) break
                            to.write(chunk, 0, n)
                            done += n
                            if (total > 0) status = "Downloading… ${done * 100 / total}%"
                        }
                    }
                }
                // Android refuses another signer; this catches a wrong or broken file with a clearer message.
                val got = app.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_META_DATA)
                check(got?.packageName == app.packageName)
                hand(app, apk)
                status = ""
            } catch (e: Exception) {
                AppLog.add("Update download failed. ${e.javaClass.simpleName}: ${e.message.orEmpty()}")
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
            else -> {
                AppLog.add("Install refused: " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                Updater.status = "The update was not installed. Tap Update to try again."
            }
        }
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Updater.load(applicationContext)
        if (Updater.enabled) runCatching { Updater.fetch(applicationContext) }.getOrNull()?.let { Updater.tell(applicationContext, it) }
        return Result.success()
    }
}

@Composable
fun UpdateBanner() {
    val offer = Updater.banner ?: return
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().border(2.dp, Red, Square).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val size = if (offer.size > 0) " · ${(offer.size / 1_000_000.0).let { "%.0f".format(it) }} MB" else ""
        Text("A new version is ready (${offer.version})$size", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        if (offer.notes.isNotBlank()) Text(offer.notes, fontSize = 16.sp, color = Soft)
        if (Updater.status.isNotBlank()) Text(Updater.status, fontSize = 17.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Update", Modifier.weight(2f), primary = true) { Updater.install(context) }
            BigButton("Not now", Modifier.weight(1f)) { Updater.dismiss(context.applicationContext) }
        }
    }
}
