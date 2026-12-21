package com.enderdev.cubetime

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.enderdev.cubetime.data.SessionEntity
import com.enderdev.cubetime.data.SolveEntity
import com.enderdev.cubetime.data.UserSettings
import com.enderdev.cubetime.logic.ImportExportManager
import com.enderdev.cubetime.logic.ScrambleGenerator
import com.enderdev.cubetime.ui.CubeTimeTheme
import com.enderdev.cubetime.ui.SessionsScreen
import com.enderdev.cubetime.ui.SettingsScreen
import com.enderdev.cubetime.ui.SolvesScreen
import com.enderdev.cubetime.ui.StatsScreen
import com.enderdev.cubetime.ui.TimerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppTab(val label: String, val icon: ImageVector) {
    TIMER("Timer", Icons.Default.Timer),
    SOLVES("Solves", Icons.Default.History),
    STATS("Stats", Icons.Default.BarChart),
    SESSIONS("Sessions", Icons.Default.Folder),
    SETTINGS("Settings", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as CubeTimeApp
        setContent {
            CubeTimeRoot(app = app)
        }
    }
}

@Composable
private fun CubeTimeRoot(app: CubeTimeApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = app.database.dao()
    val settingsStore = app.settingsStore

    val settings by settingsStore.settingsFlow.collectAsState(initial = UserSettings())
    val sessions by dao.observeSessions().collectAsState(initial = emptyList())
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    // Ensure at least one default 3x3 session exists
    LaunchedEffect(sessions) {
        if (sessions.isEmpty()) {
            val id = dao.insertSession(SessionEntity(name = "3x3", scrambleType = 1))
            settingsStore.setCurrentSessionId(id)
        } else if (sessions.none { it.id == settings.currentSessionId }) {
            settingsStore.setCurrentSessionId(sessions.first().id)
        }
    }

    val activeSession = sessions.firstOrNull { it.id == settings.currentSessionId } ?: sessions.firstOrNull()
    val solvesFlow = remember(activeSession?.id) {
        activeSession?.let { dao.observeSolvesForSession(it.id) } ?: flowOf(emptyList())
    }
    val solvesDesc by solvesFlow.collectAsState(initial = emptyList())

    var scramble by remember { mutableStateOf(ScrambleGenerator.generate(1)) }
    LaunchedEffect(activeSession?.id, activeSession?.scrambleType) {
        activeSession?.let { scramble = ScrambleGenerator.generate(it.scrambleType) }
    }

    // SAF Export JSON launcher
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val s = activeSession ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val json = withContext(Dispatchers.Default) {
                ImportExportManager.exportCubeTimeJson(s, solvesDesc, settings.displayDp)
            }
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }
            Toast.makeText(context, "Exported JSON", Toast.LENGTH_SHORT).show()
        }
    }

    // SAF Export CSV launcher
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val csv = withContext(Dispatchers.Default) {
                ImportExportManager.exportCsv(solvesDesc)
            }
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }
            Toast.makeText(context, "Exported CSV", Toast.LENGTH_SHORT).show()
        }
    }

    // SAF Import launcher (CubeTime JSON, csTimer JSON, CSV)
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } ?: return@launch
            val bundles = withContext(Dispatchers.Default) {
                ImportExportManager.parseImport(text)
            }
            if (bundles.isEmpty()) {
                Toast.makeText(context, "No valid solves found", Toast.LENGTH_SHORT).show()
                return@launch
            }
            var totalSolves = 0
            var lastSessionId = activeSession?.id ?: -1L
            withContext(Dispatchers.IO) {
                bundles.forEach { bundle ->
                    val newId = dao.insertSession(bundle.session.copy(lastUsed = System.currentTimeMillis()))
                    val mappedSolves = bundle.solves.map { it.copy(sessionId = newId) }
                    dao.insertSolves(mappedSolves)
                    totalSolves += mappedSolves.size
                    lastSessionId = newId
                }
            }
            if (lastSessionId != -1L) settingsStore.setCurrentSessionId(lastSessionId)
            Toast.makeText(
                context,
                "Imported ${bundles.size} session(s), $totalSolves solve(s)",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    CubeTimeTheme(
        darkModeOverride = settings.darkModeOverride,
        darkModeEnabled = settings.darkModeEnabled
    ) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    AppTab.entries.forEachIndexed { idx, tab ->
                        NavigationBarItem(
                            selected = selectedTabIndex == idx,
                            onClick = { selectedTabIndex = idx },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (AppTab.entries[selectedTabIndex]) {
                    AppTab.TIMER -> TimerScreen(
                        session = activeSession,
                        solvesDesc = solvesDesc,
                        scramble = scramble,
                        settings = settings,
                        onNewScramble = {
                            scramble = ScrambleGenerator.generate(activeSession?.scrambleType ?: 1)
                        },
                        onSaveSolve = { sec, penalty, usedScramble ->
                            val s = activeSession ?: return@TimerScreen
                            scope.launch {
                                dao.insertSolve(
                                    SolveEntity(
                                        sessionId = s.id,
                                        time = sec,
                                        penalty = penalty.rawValue,
                                        scramble = usedScramble,
                                        scrambleType = s.scrambleType
                                    )
                                )
                            }
                        },
                        onUpdatePenalty = { solve, penalty ->
                            scope.launch { dao.updateSolve(solve.copy(penalty = penalty.rawValue)) }
                        },
                        onDeleteSolve = { solve ->
                            scope.launch { dao.deleteSolve(solve) }
                        }
                    )

                    AppTab.SOLVES -> SolvesScreen(
                        solvesDesc = solvesDesc,
                        displayDp = settings.displayDp,
                        onUpdateSolve = { solve -> scope.launch { dao.updateSolve(solve) } },
                        onDeleteSolve = { solve -> scope.launch { dao.deleteSolve(solve) } }
                    )

                    AppTab.STATS -> StatsScreen(
                        session = activeSession,
                        solvesDesc = solvesDesc,
                        displayDp = settings.displayDp,
                        onExportJson = {
                            val safeName = (activeSession?.name ?: "cubetime").replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            exportJsonLauncher.launch("${safeName}.json")
                        },
                        onExportCsv = {
                            val safeName = (activeSession?.name ?: "cubetime").replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            exportCsvLauncher.launch("${safeName}.csv")
                        }
                    )

                    AppTab.SESSIONS -> SessionsScreen(
                        sessions = sessions,
                        activeSessionId = activeSession?.id ?: -1L,
                        onSelectSession = { s ->
                            scope.launch {
                                dao.updateSession(s.copy(lastUsed = System.currentTimeMillis()))
                                settingsStore.setCurrentSessionId(s.id)
                                selectedTabIndex = AppTab.TIMER.ordinal
                            }
                        },
                        onCreateSession = { name, scrambleType ->
                            scope.launch {
                                val id = dao.insertSession(SessionEntity(name = name, scrambleType = scrambleType))
                                settingsStore.setCurrentSessionId(id)
                            }
                        },
                        onTogglePin = { s ->
                            scope.launch { dao.updateSession(s.copy(pinned = !s.pinned)) }
                        },
                        onDeleteSession = { s ->
                            if (sessions.size > 1) {
                                scope.launch { dao.deleteSession(s) }
                            }
                        },
                        onImportClick = {
                            importLauncher.launch(arrayOf("application/json", "text/csv", "text/plain", "*/*"))
                        },
                        onExportJsonClick = {
                            val safeName = (activeSession?.name ?: "cubetime").replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            exportJsonLauncher.launch("${safeName}.json")
                        },
                        onExportCsvClick = {
                            val safeName = (activeSession?.name ?: "cubetime").replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            exportCsvLauncher.launch("${safeName}.csv")
                        }
                    )

                    AppTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        settingsStore = settingsStore,
                        scope = scope
                    )
                }
            }
        }
    }
}
