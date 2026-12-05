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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val dao = HerdDatabase.get(this).dao()
        val herdFlow = combine(dao.animals(), dao.events(), dao.bull(), dao.expenses(), ::Herd)
        setContent {
            AppTheme {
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
                    // Back from any tab returns to Home.
                    tab = { stack = if (it == "home") listOf("home") else listOf("home", it) },
                )
                BackHandler(enabled = stack.size > 1) { nav.back() }
                val screen = stack.last()
                herd?.let { h ->
                    saved.SaveableStateProvider("${stack.size}:$screen") {
                        Screen(screen, h, nav) { action -> scope.launch { dao.action() } }
                    }
                }
            }
        }
    }
}

class Nav(
    val go: (String) -> Unit,
    val back: () -> Unit,
    val replace: (String) -> Unit,
    val home: () -> Unit,
    val tab: (String) -> Unit = {},
)

typealias Write = (suspend HerdDao.() -> Unit) -> Unit

@Composable
fun Screen(screen: String, herd: Herd, nav: Nav, write: Write) {
    CompositionLocalProvider(LocalHerd provides herd, LocalTab provides nav.tab) { Route(screen, herd, nav, write) }
}

@Composable
private fun Route(screen: String, herd: Herd, nav: Nav, write: Write) {
    val parts = screen.split("/")
    val animal = parts.getOrNull(1)?.let { herd.animal(it) }
    when {
        parts[0] == "find" -> FindScreen(herd, nav)
        parts[0] == "add" -> EditScreen(herd, null, nav, write, milk = parts.getOrNull(1) == "milk")
        parts[0] == "bull" -> BullScreen(herd, nav, write)
        parts[0] == "expenses" -> ExpensesScreen(herd, nav, write)
        parts[0] == "addmenu" -> AddMenuScreen(nav)
        parts[0] == "addmany" -> AddManyScreen(herd, nav, write)
        parts[0] == "calfof" && animal != null -> EditScreen(herd, null, nav, write, calfOf = animal)
        parts[0] == "animal" && animal != null -> AnimalScreen(herd, animal, nav, write)
        parts[0] == "edit" && animal != null -> EditScreen(herd, animal, nav, write)
        parts[0] == "pick" && animal != null -> PickScreen(animal, nav)
        parts[0] == "log" && animal != null -> LogScreen(herd, animal, Kind.valueOf(parts[2]), nav, write)
        parts[0] == "home" -> HomeScreen(herd, nav)
        // A just-added animal: blank for the instant before the database reports it.
    }
}
