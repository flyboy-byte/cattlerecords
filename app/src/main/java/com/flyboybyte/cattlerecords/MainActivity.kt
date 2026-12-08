package com.flyboybyte.cattlerecords

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val dao = HerdDatabase.get(this).dao()
        AppLog.load(applicationContext)
        Settings.load(applicationContext)
        Reminders.schedule(applicationContext)
        Updater.load(applicationContext)
        Updater.schedule(applicationContext)
        // Asked once, so a new version can announce itself.
        val prefs = getSharedPreferences("update", MODE_PRIVATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotify", false)) {
            prefs.edit().putBoolean("askedNotify", true).apply()
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { AppTheme { App(dao) } }
        val sync = Sync.load(applicationContext)
        AppLog.add("Opened " + BuildConfig.VERSION_NAME)
        // While on screen: a few seconds after every change, and once a minute to hear from the other phones.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    val rest = combine(dao.pastures(), dao.stays(), dao.plots(), dao.moves(), dao.trash()) { _, _, _, _, _ -> }
                    combine(dao.animals(), dao.events(), dao.bull(), dao.tasks(), rest) { _, _, _, _, _ -> }.collectLatest {
                        sync.track()
                        delay(3_000)
                        Sync.now()
                    }
                }
                while (true) {
                    delay(60_000)
                    Sync.now()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Updater.check(applicationContext)
    }

    override fun onStop() {
        super.onStop()
        Sync.later(applicationContext)
    }
}

@Composable
fun App(dao: HerdDao) {
    val herdFlow = remember(dao) {
        val herd = combine(dao.animals(), dao.events(), dao.bull(), dao.tasks()) { a, e, b, t -> Herd(a, e, b, tasks = t) }
        val placed = combine(herd, dao.pastures(), dao.stays()) { h, p, s -> h.copy(pastures = p, stays = s) }
        combine(placed, dao.plots(), dao.moves(), dao.trash()) { h, p, m, t -> h.copy(plots = p, moves = m, trash = t) }
    }
    val herd by herdFlow.collectAsState(initial = null)
    // Screens are plain strings ("animal/<id>") so the stack survives rotation.
    var stack by rememberSaveable { mutableStateOf(listOf("home")) }
    val saved = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val nav = Nav(
        go = { stack = stack + it },
        back = { if (stack.size > 1) stack = stack.dropLast(1) },
        replace = { stack = stack.dropLast(1) + it },
        home = { stack = listOf("home") },
    )
    BackHandler(enabled = stack.size > 1) { nav.back() }
    val screen = stack.last()
    herd?.let { h ->
        saved.SaveableStateProvider("${stack.size}:$screen") {
            Screen(screen, h, nav) { action -> scope.launch { dao.action() } }
        }
    }
}

class Nav(
    val go: (String) -> Unit,
    val back: () -> Unit,
    val replace: (String) -> Unit,
    val home: () -> Unit,
)

typealias Write = (suspend HerdDao.() -> Unit) -> Unit

@Composable
fun Screen(screen: String, herd: Herd, nav: Nav, write: Write) {
    CompositionLocalProvider(LocalHerd provides herd) { Route(screen, herd, nav, write) }
}

@Composable
private fun Route(screen: String, herd: Herd, nav: Nav, write: Write) {
    val parts = screen.split("/")
    val animal = parts.getOrNull(1)?.let { herd.animal(it) }
    when {
        parts[0] == "add" -> EditScreen(herd, null, nav, write, milk = parts.getOrNull(1) == "milk")
        parts[0] == "import" -> ImportScreen(herd, nav, write)
        parts[0] == "addmilk" -> AddMilkScreen(herd, nav, write)
        parts[0] == "match" -> MatchScreen(herd, nav, write)
        parts[0] == "more" -> MoreScreen(herd, nav)
        parts[0] == "todo" -> TodoScreen(herd, nav, write)
        parts[0] == "pastures" -> PasturesScreen(herd, nav, write)
        parts[0] == "pasture" -> PastureScreen(herd, parts[1], nav, write)
        parts[0] == "move" -> MoveScreen(herd, parts.getOrNull(1), nav, write)
        parts[0] == "calendar" -> CalendarScreen(herd, nav)
        parts[0] == "past" -> PastScreen(herd, nav)
        parts[0] == "year" -> YearScreen(herd, nav)
        parts[0] == "pregday" -> PregDayScreen(herd, nav, write)
        parts[0] == "compare" -> CompareScreen(herd, nav)
        parts[0] == "print" -> PrintScreen(herd, nav)
        parts[0] == "count" -> CountScreen(herd, nav, write)
        parts[0] == "notemany" -> NoteManyScreen(herd, nav, write)
        parts[0] == "map" -> MapScreen(herd, parts.getOrNull(1), nav, write)
        parts[0] == "deleted" -> DeletedScreen(herd, nav, write)
        parts[0] == "clashes" -> ClashScreen(herd, nav)
        parts[0] == "copy" -> CopyScreen(herd, nav, write)
        parts[0] == "settings" -> SettingsScreen(nav)
        parts[0] == "feedback" -> FeedbackScreen(nav)
        parts[0] == "milk" -> MilkScreen(herd, nav)
        parts[0] == "bull" -> BullScreen(herd, nav, write)
        parts[0] == "calf" && animal != null -> CalfScreen(herd, animal, nav, write)
        parts[0] == "animal" && animal != null -> AnimalScreen(herd, animal, nav, write)
        parts[0] == "edit" && animal != null -> EditScreen(herd, animal, nav, write)
        parts[0] == "log" && animal != null -> LogScreen(herd, animal, Kind.valueOf(parts[2]), nav, write)
        parts[0] == "home" -> RecordsScreen(herd, nav)
        // A just-added animal: blank for the instant before the database reports it.
    }
}
