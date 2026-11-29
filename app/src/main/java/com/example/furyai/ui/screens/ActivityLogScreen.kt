package com.example.furyai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.furyai.data.FuryLogEntry
import com.example.furyai.data.FuryRunTrace
import com.example.furyai.data.FurySkill
import com.example.furyai.data.SavedSkillStore
import com.example.furyai.ui.theme.FuryColors

@Composable
fun ActivityLogScreen(
    logs: List<FuryLogEntry>,
    lastRunTrace: FuryRunTrace?,
    savedSkills: List<FurySkill>,
    onSaveTraceAsSkill: (FuryRunTrace, String) -> Unit,
    onRunSkill: (FurySkill) -> Unit,
    onEditSkill: (FurySkill, String) -> Unit,
    onDeleteSkill: (FurySkill) -> Unit,
    onClearLogs: () -> Unit
) {
    var saveTraceDialog by remember { mutableStateOf(false) }
    var reusableGoal by remember { mutableStateOf("") }
    var editingSkill by remember { mutableStateOf<FurySkill?>(null) }
    var editedGoal by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FuryColors.Background)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Autopilot Activity",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = FuryColors.TextPrimary
                )
                Text(
                    text = "Recent task events and screen actions",
                    style = MaterialTheme.typography.bodySmall,
                    color = FuryColors.TextMuted
                )
            }
            IconButton(onClick = onClearLogs, enabled = logs.isNotEmpty()) {
                Icon(
                    Icons.Rounded.DeleteSweep,
                    contentDescription = "Clear logs",
                    tint = if (logs.isNotEmpty()) FuryColors.TextPrimary else FuryColors.TextMuted
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        if (lastRunTrace != null && lastRunTrace.steps.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = FuryColors.Surface,
                border = BorderStroke(1.dp, FuryColors.Border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "LAST RUN — ${lastRunTrace.goal}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FuryColors.Amber
                    )
                    Text(
                        text = lastRunTrace.steps.joinToString(" → "),
                        style = MaterialTheme.typography.bodySmall,
                        color = FuryColors.TextMuted
                    )
                    OutlinedButton(onClick = {
                        reusableGoal = ""
                        saveTraceDialog = true
                    }) {
                        Text("Save as reusable skill")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (savedSkills.isNotEmpty()) {
            Text(
                text = "Saved skills",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = FuryColors.TextPrimary
            )
            Spacer(Modifier.height(8.dp))
            savedSkills.forEach { skill ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = FuryColors.Surface,
                    border = BorderStroke(1.dp, FuryColors.Border)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = skill.goal,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FuryColors.TextPrimary
                        )
                        Text(
                            text = skill.steps.joinToString(" → "),
                            style = MaterialTheme.typography.bodySmall,
                            color = FuryColors.TextMuted
                        )
                        if (!SavedSkillStore.isGoalSafe(skill.goal)) {
                            Text(
                                text = "Edit this goal to remove possible credentials or codes before reuse.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FuryColors.Crimson
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onRunSkill(skill) },
                                enabled = SavedSkillStore.isGoalSafe(skill.goal)
                            ) { Text("Run") }
                            OutlinedButton(onClick = {
                                editingSkill = skill
                                editedGoal = skill.goal
                            }) { Text("Edit") }
                            OutlinedButton(onClick = { onDeleteSkill(skill) }) { Text("Delete") }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No activity yet, boss.\nCall \"Fury\" or send a command to see live steps.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FuryColors.TextMuted
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(logs, key = { it.id }) { entry ->
                    LogEntryCard(entry)
                }
            }
        }
    }

    if (saveTraceDialog && lastRunTrace != null) {
        AlertDialog(
            onDismissRequest = { saveTraceDialog = false },
            title = { Text("Review reusable task") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Write a reusable goal in your own words. The original task is not copied. Leave out passwords, codes and other private values.")
                    OutlinedTextField(
                        value = reusableGoal,
                        onValueChange = { reusableGoal = it.take(1000) },
                        label = { Text("Reusable goal") },
                        singleLine = false
                    )
                    Text("Recorded actions: ${lastRunTrace.steps.joinToString(" → ")}")
                    if (reusableGoal.isNotBlank() && !SavedSkillStore.isGoalSafe(reusableGoal)) {
                        Text("Remove possible credentials or number codes before saving.", color = FuryColors.Crimson)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = SavedSkillStore.isGoalSafe(reusableGoal),
                    onClick = {
                        onSaveTraceAsSkill(lastRunTrace, reusableGoal.trim())
                        saveTraceDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { saveTraceDialog = false }) { Text("Cancel") }
            }
        )
    }

    editingSkill?.let { skill ->
        AlertDialog(
            onDismissRequest = { editingSkill = null },
            title = { Text("Edit reusable goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Review the goal and remove private values before reusing it.")
                    OutlinedTextField(
                        value = editedGoal,
                        onValueChange = { editedGoal = it.take(1000) },
                        label = { Text("Reusable goal") },
                        singleLine = false
                    )
                    if (editedGoal.isNotBlank() && !SavedSkillStore.isGoalSafe(editedGoal)) {
                        Text("Remove possible credentials or number codes before saving.", color = FuryColors.Crimson)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = SavedSkillStore.isGoalSafe(editedGoal),
                    onClick = {
                        onEditSkill(skill, editedGoal.trim())
                        editingSkill = null
                    }
                ) { Text("Save changes") }
            },
            dismissButton = {
                TextButton(onClick = { editingSkill = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LogEntryCard(entry: FuryLogEntry) {
    val badgeColor = when (entry.category) {
        "WAKE" -> FuryColors.Amber
        "USER" -> FuryColors.Cyan
        "FURY" -> FuryColors.Crimson
        "ACTION" -> FuryColors.Emerald
        else -> FuryColors.Crimson
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FuryColors.Surface,
        border = BorderStroke(1.dp, FuryColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.category,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
                Text(
                    text = entry.timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = FuryColors.TextMuted
                )
            }
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = FuryColors.TextPrimary
            )
            if (entry.detail.isNotBlank()) {
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = FuryColors.TextMuted
                )
            }
        }
    }
}
