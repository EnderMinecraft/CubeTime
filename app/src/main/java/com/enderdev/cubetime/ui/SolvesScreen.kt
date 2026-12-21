package com.enderdev.cubetime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.enderdev.cubetime.data.Penalty
import com.enderdev.cubetime.data.SolveEntity
import com.enderdev.cubetime.logic.TimeFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SolvesScreen(
    solvesDesc: List<SolveEntity>,
    displayDp: Int,
    onUpdateSolve: (SolveEntity) -> Unit,
    onDeleteSolve: (SolveEntity) -> Unit
) {
    var editingSolve by remember { mutableStateOf<SolveEntity?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    if (solvesDesc.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No solves yet in this session.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(solvesDesc, key = { _, solve -> solve.id }) { index, solve ->
            val solveNumber = solvesDesc.size - index
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = "#$solveNumber",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                Text(
                                    text = TimeFormatter.formatSolve(solve.time, solve.penaltyEnum, displayDp),
                                    fontFamily = MonoTimerFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 22.sp,
                                    color = when (solve.penaltyEnum) {
                                        Penalty.DNF -> CTColors.Red
                                        Penalty.PLUS_TWO -> CTColors.Orange
                                        Penalty.NONE -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            Text(
                                text = dateFmt.format(Date(solve.dateEpochMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { editingSolve = solve }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit comment")
                        }
                        IconButton(onClick = { onDeleteSolve(solve) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete solve",
                                tint = CTColors.Red
                            )
                        }
                    }

                    if (solve.scramble.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = solve.scramble,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoTimerFont),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!solve.comment.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = solve.comment,
                            style = MaterialTheme.typography.bodySmall,
                            color = CTColors.Accent
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallPenaltyButton("OK", solve.penaltyEnum == Penalty.NONE, CTColors.Accent) {
                            onUpdateSolve(solve.copy(penalty = Penalty.NONE.rawValue))
                        }
                        SmallPenaltyButton("+2", solve.penaltyEnum == Penalty.PLUS_TWO, CTColors.Orange) {
                            val next = if (solve.penaltyEnum == Penalty.PLUS_TWO) Penalty.NONE else Penalty.PLUS_TWO
                            onUpdateSolve(solve.copy(penalty = next.rawValue))
                        }
                        SmallPenaltyButton("DNF", solve.penaltyEnum == Penalty.DNF, CTColors.Red) {
                            val next = if (solve.penaltyEnum == Penalty.DNF) Penalty.NONE else Penalty.DNF
                            onUpdateSolve(solve.copy(penalty = next.rawValue))
                        }
                    }
                }
            }
        }
    }

    editingSolve?.let { target ->
        var commentText by remember(target.id) { mutableStateOf(target.comment ?: "") }
        AlertDialog(
            onDismissRequest = { editingSolve = null },
            title = { Text("Edit Comment") },
            text = {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Comment") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateSolve(target.copy(comment = commentText.trim().takeIf { it.isNotEmpty() }))
                        editingSolve = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSolve = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SmallPenaltyButton(
    label: String,
    selected: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (selected) color else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
