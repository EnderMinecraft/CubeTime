package com.enderdev.cubetime.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enderdev.cubetime.data.Penalty
import com.enderdev.cubetime.data.SessionEntity
import com.enderdev.cubetime.data.SolveEntity
import com.enderdev.cubetime.logic.CalculatedAverage
import com.enderdev.cubetime.logic.ImportExportManager
import com.enderdev.cubetime.logic.StatsCalculator
import com.enderdev.cubetime.logic.TimeFormatter

@Composable
fun StatsScreen(
    session: SessionEntity?,
    solvesDesc: List<SolveEntity>,
    displayDp: Int,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit
) {
    val context = LocalContext.current
    val stats = remember(solvesDesc) { StatsCalculator.computeSessionStats(solvesDesc) }
    var menuExpanded by remember { mutableStateOf(false) }

    fun avgText(avg: CalculatedAverage?): String = when {
        avg == null -> "—"
        avg.penalty == Penalty.DNF -> "DNF"
        avg.average != null -> TimeFormatter.format(avg.average, displayDp, avg.penalty)
        else -> "—"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = session?.name ?: "Statistics",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.Share, contentDescription = "Export statistics")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Copy Stats Summary") },
                        onClick = {
                            menuExpanded = false
                            session?.let { s ->
                                val summary = ImportExportManager.buildTextSummary(s, solvesDesc, displayDp)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("CubeTime Stats", summary))
                                Toast.makeText(context, "Copied stats summary", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Export CubeTime JSON") },
                        onClick = {
                            menuExpanded = false
                            onExportJson()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Export CSV") },
                        onClick = {
                            menuExpanded = false
                            onExportCsv()
                        }
                    )
                }
            }
        }

        // Top Summary Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard("Solves", stats.solveCount.toString(), Modifier.weight(1f))
            StatCard("DNFs", stats.dnfCount.toString(), Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                "Session Mean",
                stats.sessionMean?.let { TimeFormatter.format(it, displayDp) } ?: "—",
                Modifier.weight(1f)
            )
            StatCard(
                "Best Single",
                stats.bestSingle?.let { TimeFormatter.formatSolve(it.time, it.penaltyEnum, displayDp) } ?: "—",
                Modifier.weight(1f)
            )
        }

        // Averages Table Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("Average", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Current", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Best", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AvgRow("Ao5", avgText(stats.currentAo5), avgText(stats.bestAo5))
                AvgRow("Ao12", avgText(stats.currentAo12), avgText(stats.bestAo12))
                AvgRow("Ao100", avgText(stats.currentAo100), avgText(stats.bestAo100))
            }
        }

        // Time Trend Graph
        val validAsc = remember(solvesDesc) {
            solvesDesc.sortedBy { it.dateEpochMillis }.filter { !it.isDnf }
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Time Trend",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (validAsc.size < 2) {
                    Text(
                        "Add at least 2 valid solves to plot trend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val values = validAsc.map { it.timeIncPen.toFloat() }
                    val minVal = values.minOrNull() ?: 0f
                    val maxVal = values.maxOrNull() ?: 1f
                    val span = (maxVal - minVal).coerceAtLeast(0.1f)
                    val lineColor = CTColors.Accent

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Max: ${TimeFormatter.format(maxVal.toDouble(), displayDp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Min: ${TimeFormatter.format(minVal.toDouble(), displayDp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CTColors.Green
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    ) {
                        val path = Path()
                        values.forEachIndexed { idx, v ->
                            val x = if (values.size == 1) 0f else (idx.toFloat() / (values.size - 1)) * size.width
                            val norm = (v - minVal) / span
                            val y = size.height - (norm * (size.height - 16f) + 8f)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            if (values.size <= 30) {
                                drawCircle(color = lineColor, radius = 4f, center = Offset(x, y))
                            }
                        }
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                value,
                fontFamily = MonoTimerFont,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        }
    }
}

@Composable
private fun AvgRow(name: String, current: String, best: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Text(current, Modifier.weight(1f), fontFamily = MonoTimerFont)
        Text(best, Modifier.weight(1f), fontFamily = MonoTimerFont, color = CTColors.Accent)
    }
}
