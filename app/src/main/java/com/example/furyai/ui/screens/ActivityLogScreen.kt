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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.furyai.data.FuryLogEntry
import com.example.furyai.data.FuryRunTrace
import com.example.furyai.data.FurySkill
import com.example.furyai.ui.theme.FuryColors

@Composable
fun ActivityLogScreen(
    logs: List<FuryLogEntry>,
    lastRunTrace: FuryRunTrace?,
    savedSkills: List<FurySkill>,
    onSaveTraceAsSkill: () -> Unit,
    onRunSkill: (FurySkill) -> Unit,
    onDeleteSkill: (FurySkill) -> Unit,
    onClearLogs: () -> Unit
) {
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
                    text = "Live voice transcripts & screen actions",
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
                    OutlinedButton(onClick = onSaveTraceAsSkill) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onRunSkill(skill) }) { Text("Run") }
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
