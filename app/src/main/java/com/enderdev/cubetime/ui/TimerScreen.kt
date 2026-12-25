package com.enderdev.cubetime.ui

import android.content.res.Configuration
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enderdev.cubetime.R
import com.enderdev.cubetime.data.PUZZLE_TYPES
import com.enderdev.cubetime.data.Penalty
import com.enderdev.cubetime.data.SessionEntity
import com.enderdev.cubetime.data.SolveEntity
import com.enderdev.cubetime.data.UserSettings
import com.enderdev.cubetime.logic.StatsCalculator
import com.enderdev.cubetime.logic.TimeFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TimerState {
    IDLE,
    HOLDING,
    READY,
    INSPECTING,
    HOLDING_IN_INSPECT,
    READY_FROM_INSPECT,
    RUNNING,
    STOPPED_COOLING
}

@Composable
fun TimerScreen(
    session: SessionEntity?,
    solvesDesc: List<SolveEntity>,
    scramble: String,
    settings: UserSettings,
    onNewScramble: () -> Unit,
    onSaveSolve: (timeSeconds: Double, penalty: Penalty, scramble: String) -> Unit,
    onUpdatePenalty: (SolveEntity, Penalty) -> Unit,
    onDeleteSolve: (SolveEntity) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val useStackmat = isLandscape && settings.stackmatLandscape
    val scope = rememberCoroutineScope()

    var timerState by remember { mutableStateOf(TimerState.IDLE) }
    var elapsedSec by remember { mutableDoubleStateOf(0.0) }
    var inspectSec by remember { mutableDoubleStateOf(0.0) }
    var startNanos by remember { mutableStateOf(0L) }
    var inspectStartNanos by remember { mutableStateOf(0L) }
    var inspectPenalty by remember { mutableStateOf(Penalty.NONE) }
    var holdJob by remember { mutableStateOf<Job?>(null) }

    var leftHeld by remember { mutableStateOf(false) }
    var rightHeld by remember { mutableStateOf(false) }
    var alert8Played by remember { mutableStateOf(false) }
    var alert12Played by remember { mutableStateOf(false) }

    val stats = remember(solvesDesc) { StatsCalculator.computeSessionStats(solvesDesc) }
    val lastSolve = solvesDesc.firstOrNull()
    val puzzleName = PUZZLE_TYPES.getOrNull(session?.scrambleType ?: 1)?.name ?: "3x3"

    val alert8Player = remember(context) { runCatching { MediaPlayer.create(context, R.raw.alert_8sec) }.getOrNull() }
    val alert12Player = remember(context) { runCatching { MediaPlayer.create(context, R.raw.alert_12sec) }.getOrNull() }

    DisposableEffect(Unit) {
        onDispose {
            alert8Player?.release()
            alert12Player?.release()
        }
    }

    fun triggerHaptic(strong: Boolean = false) {
        if (!settings.hapticEnabled) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(VibratorManager::class.java)
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        } ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    if (strong) 45L else 20L,
                    VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(if (strong) 45L else 20L)
        }
    }

    // Live solve timer loop
    LaunchedEffect(timerState) {
        if (timerState == TimerState.RUNNING) {
            while (timerState == TimerState.RUNNING) {
                elapsedSec = (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000_000.0
                delay(16L)
            }
        } else if (timerState == TimerState.INSPECTING ||
            timerState == TimerState.HOLDING_IN_INSPECT ||
            timerState == TimerState.READY_FROM_INSPECT
        ) {
            while (timerState == TimerState.INSPECTING ||
                timerState == TimerState.HOLDING_IN_INSPECT ||
                timerState == TimerState.READY_FROM_INSPECT
            ) {
                val secs = (SystemClock.elapsedRealtimeNanos() - inspectStartNanos) / 1_000_000_000.0
                inspectSec = secs
                if (settings.inspectionAlert) {
                    if (secs >= 8.0 && !alert8Played) {
                        alert8Played = true
                        runCatching { alert8Player?.start() }
                    }
                    if (secs >= 12.0 && !alert12Played) {
                        alert12Played = true
                        runCatching { alert12Player?.start() }
                    }
                }
                inspectPenalty = when {
                    secs >= 17.0 -> Penalty.DNF
                    secs >= 15.0 -> Penalty.PLUS_TWO
                    else -> Penalty.NONE
                }
                delay(50L)
            }
        }
    }

    fun stopRunningTimer() {
        val finalSec = (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000_000.0
        elapsedSec = finalSec
        timerState = TimerState.STOPPED_COOLING
        triggerHaptic(strong = false)
        onSaveSolve(finalSec, inspectPenalty, scramble)
        inspectPenalty = Penalty.NONE
        onNewScramble()
        scope.launch {
            delay(250L)
            if (timerState == TimerState.STOPPED_COOLING && !leftHeld && !rightHeld) {
                timerState = TimerState.IDLE
            }
        }
    }

    fun beginHold(fromInspect: Boolean) {
        holdJob?.cancel()
        val delayMs = (settings.holdDownTime * 1000.0).toLong().coerceAtLeast(0L)
        if (delayMs == 0L) {
            timerState = if (fromInspect) TimerState.READY_FROM_INSPECT else TimerState.READY
            triggerHaptic(strong = true)
            return
        }
        timerState = if (fromInspect) TimerState.HOLDING_IN_INSPECT else TimerState.HOLDING
        holdJob = scope.launch {
            delay(delayMs)
            if (timerState == TimerState.HOLDING) {
                timerState = TimerState.READY
                triggerHaptic(strong = true)
            } else if (timerState == TimerState.HOLDING_IN_INSPECT) {
                timerState = TimerState.READY_FROM_INSPECT
                triggerHaptic(strong = true)
            }
        }
    }

    fun startInspection() {
        inspectStartNanos = SystemClock.elapsedRealtimeNanos()
        inspectSec = 0.0
        inspectPenalty = Penalty.NONE
        alert8Played = false
        alert12Played = false
        timerState = TimerState.INSPECTING
        triggerHaptic(strong = false)
    }

    fun startSolve() {
        holdJob?.cancel()
        startNanos = SystemClock.elapsedRealtimeNanos()
        elapsedSec = 0.0
        timerState = TimerState.RUNNING
        triggerHaptic(strong = false)
    }

    fun handleTouchChange(isDown: Boolean, bothDown: Boolean) {
        if (useStackmat) {
            when (timerState) {
                TimerState.RUNNING -> {
                    if (bothDown) {
                        stopRunningTimer()
                    }
                }
                TimerState.STOPPED_COOLING -> {
                    if (!leftHeld && !rightHeld) {
                        timerState = TimerState.IDLE
                    }
                }
                TimerState.IDLE -> {
                    if (bothDown) {
                        if (settings.inspection) {
                            beginHold(fromInspect = false) // release starts inspection
                        } else {
                            beginHold(fromInspect = false)
                        }
                    }
                }
                TimerState.HOLDING -> {
                    if (!bothDown) {
                        holdJob?.cancel()
                        timerState = TimerState.IDLE
                    }
                }
                TimerState.READY -> {
                    if (!leftHeld || !rightHeld) {
                        if (settings.inspection) {
                            startInspection()
                        } else {
                            startSolve()
                        }
                    }
                }
                TimerState.INSPECTING -> {
                    if (bothDown) {
                        beginHold(fromInspect = true)
                    }
                }
                TimerState.HOLDING_IN_INSPECT -> {
                    if (!bothDown) {
                        holdJob?.cancel()
                        timerState = TimerState.INSPECTING
                    }
                }
                TimerState.READY_FROM_INSPECT -> {
                    if (!leftHeld || !rightHeld) {
                        startSolve()
                    }
                }
            }
        } else {
            if (isDown) {
                when (timerState) {
                    TimerState.RUNNING -> stopRunningTimer()
                    TimerState.IDLE -> {
                        if (settings.inspection) {
                            timerState = TimerState.HOLDING
                        } else {
                            beginHold(fromInspect = false)
                        }
                    }
                    TimerState.INSPECTING -> beginHold(fromInspect = true)
                    else -> Unit
                }
            } else {
                when (timerState) {
                    TimerState.HOLDING -> {
                        holdJob?.cancel()
                        if (settings.inspection) {
                            startInspection()
                        } else {
                            timerState = TimerState.IDLE
                        }
                    }
                    TimerState.READY -> startSolve()
                    TimerState.HOLDING_IN_INSPECT -> {
                        holdJob?.cancel()
                        timerState = TimerState.INSPECTING
                    }
                    TimerState.READY_FROM_INSPECT -> startSolve()
                    TimerState.STOPPED_COOLING -> timerState = TimerState.IDLE
                    else -> Unit
                }
            }
        }
    }

    val displayColor by animateColorAsState(
        targetValue = when (timerState) {
            TimerState.HOLDING, TimerState.HOLDING_IN_INSPECT -> CTColors.Red
            TimerState.READY, TimerState.READY_FROM_INSPECT -> CTColors.Green
            TimerState.INSPECTING -> if (inspectPenalty == Penalty.DNF) CTColors.Red else CTColors.Orange
            else -> MaterialTheme.colorScheme.onBackground
        },
        label = "timerColor"
    )

    val displayedText = when (timerState) {
        TimerState.RUNNING -> TimeFormatter.format(elapsedSec, settings.runningDp)
        TimerState.INSPECTING, TimerState.HOLDING_IN_INSPECT, TimerState.READY_FROM_INSPECT -> {
            when {
                inspectPenalty == Penalty.DNF -> "DNF"
                inspectPenalty == Penalty.PLUS_TWO -> "+2"
                settings.inspectionCountsDown -> "${(15.0 - inspectSec).coerceAtLeast(0.0).toInt() + 1}"
                else -> "${inspectSec.toInt()}"
            }
        }
        else -> {
            if (elapsedSec > 0.0 || lastSolve == null) {
                TimeFormatter.format(elapsedSec, settings.displayDp, lastSolve?.takeIf { elapsedSec == it.time }?.penaltyEnum ?: Penalty.NONE)
            } else {
                TimeFormatter.formatSolve(lastSolve.time, lastSolve.penaltyEnum, settings.displayDp)
            }
        }
    }

    val touchModifier = Modifier.pointerInput(useStackmat, settings.inspection, settings.holdDownTime) {
        awaitEachGesture {
            val active = mutableMapOf<PointerId, Boolean>() // true = left, false = right
            while (true) {
                val event = awaitPointerEvent()
                val prevSize = active.size
                val prevBoth = active.values.any { it } && active.values.any { !it }
                val half = size.width / 2f

                event.changes.forEach { change ->
                    if (change.isConsumed) return@forEach
                    if (change.pressed) {
                        val isLeft = change.position.x < half
                        active[change.id] = isLeft
                        change.consume()
                    } else {
                        active.remove(change.id)
                    }
                }

                val hasLeft = active.values.any { it }
                val hasRight = active.values.any { !it }
                val nowBoth = hasLeft && hasRight
                leftHeld = hasLeft
                rightHeld = hasRight

                if (useStackmat) {
                    if (nowBoth && !prevBoth) {
                        handleTouchChange(isDown = true, bothDown = true)
                    } else if (!nowBoth && prevBoth) {
                        handleTouchChange(isDown = false, bothDown = false)
                    } else if (!hasLeft && !hasRight && timerState == TimerState.STOPPED_COOLING) {
                        timerState = TimerState.IDLE
                    }
                } else {
                    if (active.isNotEmpty() && prevSize == 0) {
                        handleTouchChange(isDown = true, bothDown = false)
                    } else if (active.isEmpty() && prevSize > 0) {
                        handleTouchChange(isDown = false, bothDown = false)
                    }
                }

                if (active.isEmpty()) break
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = if (isLandscape) 24.dp else 16.dp, vertical = if (isLandscape) 10.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Scramble Header (hidden while running, OUTSIDE timer touch zone)
        if (timerState != TimerState.RUNNING) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNewScramble() }
                        .padding(horizontal = 14.dp, vertical = if (isLandscape) 8.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${session?.name ?: "3x3"} • $puzzleName",
                            style = MaterialTheme.typography.labelSmall,
                            color = CTColors.Accent,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = scramble,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = MonoTimerFont,
                                fontSize = if (isLandscape) 14.sp else 16.sp,
                                lineHeight = if (isLandscape) 19.sp else 22.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (isLandscape) 2 else 4,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start
                        )
                    }
                    IconButton(onClick = onNewScramble) {
                        Icon(Icons.Default.Refresh, contentDescription = "New scramble")
                    }
                }
            }
        }

        // Dedicated Timer Touch Zone (expands to full screen while running)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(touchModifier),
            contentAlignment = Alignment.Center
        ) {
            // Stackmat L / R visual pads in Landscape (inside touch zone so they never overlap UI buttons)
            if (useStackmat) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StackmatPad(
                        label = "L",
                        active = leftHeld,
                        ready = timerState == TimerState.READY || timerState == TimerState.READY_FROM_INSPECT,
                        modifier = Modifier
                            .width(120.dp)
                            .fillMaxHeight(0.85f)
                    )
                    StackmatPad(
                        label = "R",
                        active = rightHeld,
                        ready = timerState == TimerState.READY || timerState == TimerState.READY_FROM_INSPECT,
                        modifier = Modifier
                            .width(120.dp)
                            .fillMaxHeight(0.85f)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Main Timer Display
                Text(
                    text = displayedText,
                    fontFamily = MonoTimerFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isLandscape) 88.sp else 72.sp,
                    color = displayColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )

                if (useStackmat && timerState != TimerState.RUNNING) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when (timerState) {
                            TimerState.HOLDING, TimerState.HOLDING_IN_INSPECT -> "Hold both pads..."
                            TimerState.READY, TimerState.READY_FROM_INSPECT -> "Release to start!"
                            TimerState.INSPECTING -> "Inspection — hold both pads to start"
                            else -> "Stackmat Mode: hold L & R pads to start, tap both to stop"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Bottom Stats & Penalty Bar (hidden while running, OUTSIDE timer touch zone)
        if (timerState != TimerState.RUNNING) {
            if (lastSolve != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PenaltyChip("OK", selected = lastSolve.penaltyEnum == Penalty.NONE) {
                        onUpdatePenalty(lastSolve, Penalty.NONE)
                    }
                    PenaltyChip("+2", selected = lastSolve.penaltyEnum == Penalty.PLUS_TWO, activeColor = CTColors.Orange) {
                        onUpdatePenalty(lastSolve, if (lastSolve.penaltyEnum == Penalty.PLUS_TWO) Penalty.NONE else Penalty.PLUS_TWO)
                    }
                    PenaltyChip("DNF", selected = lastSolve.penaltyEnum == Penalty.DNF, activeColor = CTColors.Red) {
                        onUpdatePenalty(lastSolve, if (lastSolve.penaltyEnum == Penalty.DNF) Penalty.NONE else Penalty.DNF)
                    }
                    IconButton(
                        onClick = { onDeleteSolve(lastSolve) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete last solve",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 10.dp))
            }

            // Quick Stats Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(if (isLandscape) 0.65f else 1f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = if (isLandscape) 8.dp else 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MiniStat("Count", stats.solveCount.toString())
                    MiniStat(
                        "Mean",
                        stats.sessionMean?.let { TimeFormatter.format(it, settings.displayDp) } ?: "—"
                    )
                    MiniStat(
                        "Ao5",
                        stats.currentAo5?.average?.let { TimeFormatter.format(it, settings.displayDp, stats.currentAo5.penalty) }
                            ?: if (stats.currentAo5?.penalty == Penalty.DNF) "DNF" else "—"
                    )
                    MiniStat(
                        "Ao12",
                        stats.currentAo12?.average?.let { TimeFormatter.format(it, settings.displayDp, stats.currentAo12.penalty) }
                            ?: if (stats.currentAo12?.penalty == Penalty.DNF) "DNF" else "—"
                    )
                }
            }
        }
    }
}

@Composable
private fun StackmatPad(
    label: String,
    active: Boolean,
    ready: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        ready -> CTColors.Green.copy(alpha = 0.25f)
        active -> CTColors.Red.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = when {
        ready -> CTColors.Green
        active -> CTColors.Red
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .border(2.dp, borderColor, RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            color = borderColor
        )
    }
}

@Composable
private fun PenaltyChip(
    label: String,
    selected: Boolean,
    activeColor: Color = CTColors.Accent,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (selected) activeColor else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoTimerFont),
            fontWeight = FontWeight.SemiBold
        )
    }
}
