/**
 * Jetpack Compose Control tab UI for managing background VirtualDisplay tasks, human takeover approvals, Teach Mode, triggers, and backups.
 */
package com.nosih.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nosih.ui.theme.MonoStyle
import com.nosih.ui.theme.PuIcons
import com.nosih.ui.theme.pu
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AgentSafetyMode(val label: String, val subtitle: String) {
    ASK_BEFORE_SENSITIVE(
        label = "Ask Sensitive",
        subtitle = "Runs safe steps autonomously; pauses for payment, send, delete, or login.",
    ),
    AUTONOMOUS(
        label = "Autonomous",
        subtitle = "Executes approved skills end-to-end on the hidden VirtualDisplay.",
    ),
    STRICT_ASK_ALL(
        label = "Strict Ask All",
        subtitle = "Requires explicit confirmation before every external app interaction.",
    ),
}

enum class TaskRunStatus(val label: String) {
    RUNNING("RUNNING"),
    PAUSED("PAUSED"),
    STOPPED("STOPPED"),
    WAITING_APPROVAL("WAITING"),
    COMPLETED("DONE"),
    FAILED("FAILED"),
}

data class TaskRunSummary(
    val id: String,
    val title: String,
    val status: TaskRunStatus,
    val currentStepText: String,
    val appLabel: String = "",
    val stepIndex: Int = 0,
    val totalSteps: Int = 0,
    val canResume: Boolean = false,
    val updatedAtMs: Long = 0L,
)

data class TriggerSummary(
    val id: String,
    val title: String,
    val scheduleText: String,
    val enabled: Boolean,
    val category: String = "Recurring",
    val lastRunSummary: String = "",
)

data class TaughtRouteSummary(
    val id: String,
    val title: String,
    val packageName: String,
    val stepCount: Int,
    val replaySuccesses: Int = 0,
    val skillName: String? = null,
    val slotCount: Int = 0,
    val disabled: Boolean = false,
)

data class PendingTakeoverBanner(
    val requestId: String,
    val title: String,
    val reason: String,
    val targetApp: String,
    val riskLevel: String = "SENSITIVE",
)

data class BackupSummary(
    val lastBackupFileName: String? = null,
    val lastBackupAtMs: Long? = null,
    val lastBackupSizeKb: Long = 0L,
    val totalBackupsCount: Int = 0,
    val lastStatusText: String = "Local AES-256-GCM vault ready (zero cloud).",
    val busy: Boolean = false,
)

data class AgentControlUiState(
    val virtualDisplayActive: Boolean = false,
    val virtualDisplayResolution: String = "1080x2400",
    val virtualDisplayFps: Int = 30,
    val floatingPipVisible: Boolean = false,
    val pocketGuardEnabled: Boolean = true,
    val safetyMode: AgentSafetyMode = AgentSafetyMode.ASK_BEFORE_SENSITIVE,
    val pendingTakeover: PendingTakeoverBanner? = null,
    val activeTask: TaskRunSummary? = null,
    val resumableTasks: List<TaskRunSummary> = emptyList(),
    val triggers: List<TriggerSummary> = emptyList(),
    val isTeaching: Boolean = false,
    val teachingGoal: String = "",
    val teachingStepsRecorded: Int = 0,
    val taughtRoutes: List<TaughtRouteSummary> = emptyList(),
    val crystallizedSkillCount: Int = 0,
    val nightLoraTrajectoryCount: Int = 0,
    val backupSummary: BackupSummary = BackupSummary(),
)

/**
 * Decoupled UI callbacks so `NosihDashboardScreen.kt` and `NosihRuntime.kt` can bind
 * `NosihAgentControlTab` cleanly without tight cross-module coupling.
 */
interface AgentControlActions {
    fun onToggleVirtualDisplay(enabled: Boolean) {}
    fun onToggleFloatingPip(visible: Boolean) {}
    fun onTogglePocketGuard(enabled: Boolean) {}
    fun onSelectSafetyMode(mode: AgentSafetyMode) {}
    fun onApproveTakeover(requestId: String) {}
    fun onDenyTakeover(requestId: String) {}
    fun onManualTakeover(requestId: String) {}
    fun onSteerActiveTask(taskId: String, instruction: String) {}
    fun onStopActiveTask(taskId: String) {}
    fun onResumeTask(taskId: String) {}
    fun onToggleTrigger(triggerId: String, enabled: Boolean) {}
    fun onAddPresetTrigger(presetId: String) {}
    fun onStartTeachDemo(goal: String, targetPackage: String?) {}
    fun onStopAndCompileTeachDemo() {}
    fun onCancelTeachDemo() {}
    fun onReplayTaughtRoute(routeId: String) {}
    fun onExportEncryptedBackup(passphrase: String) {}
    fun onInspectLatestBackup(passphrase: String) {}
    fun onRestoreLatestBackup(passphrase: String) {}
}

/**
 * Emits all 6 Agent Control Hub cards directly into a parent `LazyColumn`
 * (such as `NosihDashboardScreen.kt`'s tab container) without nested scrolling.
 */
fun LazyListScope.nosihAgentControlTabItems(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    item(key = "agent_virtual_display") {
        VirtualDisplayAndPipCard(state = state, actions = actions)
    }
    item(key = "agent_safety_takeover") {
        SafetyModeAndTakeoverCard(state = state, actions = actions)
    }
    item(key = "agent_tasks_queue") {
        BackgroundTasksAndContinueCard(state = state, actions = actions)
    }
    item(key = "agent_triggers") {
        ScheduledTriggersCard(state = state, actions = actions)
    }
    item(key = "agent_teach_replay") {
        TeachDemoAndSkillCrystallizationCard(state = state, actions = actions)
    }
    item(key = "agent_encrypted_backup") {
        EncryptedLocalBackupCard(state = state, actions = actions)
    }
}

/**
 * Standalone non-scrolling column rendering all 6 Agent Control Hub cards.
 * Safe to place inside a single `LazyColumn` `item { ... }` or a scrollable parent.
 */
@Composable
fun NosihAgentControlTab(
    state: AgentControlUiState,
    actions: AgentControlActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VirtualDisplayAndPipCard(state = state, actions = actions)
        SafetyModeAndTakeoverCard(state = state, actions = actions)
        BackgroundTasksAndContinueCard(state = state, actions = actions)
        ScheduledTriggersCard(state = state, actions = actions)
        TeachDemoAndSkillCrystallizationCard(state = state, actions = actions)
        EncryptedLocalBackupCard(state = state, actions = actions)
    }
}

// =============================================================================
// CARD 1: Hidden VirtualDisplay & Live PiP Control
// =============================================================================

@Composable
private fun VirtualDisplayAndPipCard(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    val c = pu
    ControlCard(
        title = "Hidden VirtualDisplay & Live PiP",
        icon = PuIcons.Screen,
        badgeText = "${state.virtualDisplayResolution} · ${state.virtualDisplayFps}fps",
        badgeBg = if (state.virtualDisplayActive) c.liveBg else c.chip,
        badgeFg = if (state.virtualDisplayActive) c.liveText else c.textSub,
        badgeBorder = if (state.virtualDisplayActive) c.liveBorder else c.line,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.sunken)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (state.virtualDisplayActive) c.success else c.text2),
                )
                Column {
                    Text(
                        text = if (state.virtualDisplayActive) "Background Screen Active" else "Background Screen Standby",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.text,
                    )
                    Text(
                        text = "Agents operate off-screen while your main display stays yours.",
                        fontSize = 11.5.sp,
                        color = c.textSub,
                    )
                }
            }
            Switch(
                checked = state.virtualDisplayActive,
                onCheckedChange = actions::onToggleVirtualDisplay,
                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.accent),
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ControlActionButton(
                label = if (state.floatingPipVisible) "Hide PiP Preview" else "Show Floating PiP",
                onClick = { actions.onToggleFloatingPip(!state.floatingPipVisible) },
                modifier = Modifier.weight(1f),
                primary = state.floatingPipVisible,
            )
            ControlActionButton(
                label = if (state.virtualDisplayActive) "Stop Display" else "Start Display",
                onClick = { actions.onToggleVirtualDisplay(!state.virtualDisplayActive) },
                modifier = Modifier.weight(1f),
                primary = !state.virtualDisplayActive,
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.sunken)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Pocket Guard", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text(
                    "Auto-pauses sensitive UI automation when proximity sensor or lock screen triggers.",
                    fontSize = 11.sp,
                    color = c.textSub,
                )
            }
            Switch(
                checked = state.pocketGuardEnabled,
                onCheckedChange = actions::onTogglePocketGuard,
                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.secure),
            )
        }
    }
}

// =============================================================================
// CARD 2: Safety Mode & Pending Human Takeover Card
// =============================================================================

@Composable
private fun SafetyModeAndTakeoverCard(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    val c = pu
    ControlCard(
        title = "Safety Mode & Human Takeover",
        icon = PuIcons.Shield,
        badgeText = state.safetyMode.label,
        badgeBg = c.secureSoft,
        badgeFg = c.secure,
        badgeBorder = c.secureBorder,
    ) {
        // Segmented 3-option selector matching Dashboard palette
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.segmentBg)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            AgentSafetyMode.entries.forEach { mode ->
                val selected = state.safetyMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) c.segmentOn else Color.Transparent)
                        .then(
                            if (selected) Modifier.border(1.dp, c.line, RoundedCornerShape(9.dp))
                            else Modifier,
                        )
                        .clickable { actions.onSelectSafetyMode(mode) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) c.text else c.textSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = state.safetyMode.subtitle,
            fontSize = 11.5.sp,
            color = c.textSub,
        )

        val takeover = state.pendingTakeover
        if (takeover != null) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.dangerSoft)
                    .border(1.dp, c.dangerBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(PuIcons.Alert, contentDescription = null, tint = c.danger, modifier = Modifier.size(16.dp))
                        Text(
                            text = "TAKEOVER REQUIRED",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.danger,
                        )
                    }
                    StatusPill(
                        text = takeover.riskLevel,
                        bg = c.surface,
                        fg = c.danger,
                        border = c.dangerBorder,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = takeover.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.text,
                )
                Text(
                    text = "${takeover.targetApp} · ${takeover.reason}",
                    fontSize = 12.sp,
                    color = c.textSub,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ControlActionButton(
                        label = "Approve",
                        onClick = { actions.onApproveTakeover(takeover.requestId) },
                        modifier = Modifier.weight(1f),
                        primary = true,
                    )
                    ControlActionButton(
                        label = "Take Over",
                        onClick = { actions.onManualTakeover(takeover.requestId) },
                        modifier = Modifier.weight(1f),
                        primary = false,
                    )
                    ControlActionButton(
                        label = "Deny",
                        onClick = { actions.onDenyTakeover(takeover.requestId) },
                        modifier = Modifier.weight(1f),
                        danger = true,
                    )
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.sunken)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(PuIcons.Check, contentDescription = null, tint = c.success, modifier = Modifier.size(15.dp))
                Text(
                    text = "No pending approvals or takeover holds.",
                    fontSize = 12.sp,
                    color = c.textSub,
                )
            }
        }
    }
}

// =============================================================================
// CARD 3: Background Tasks & Interrupt/Resume ("Continue") Queue
// =============================================================================

@Composable
private fun BackgroundTasksAndContinueCard(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    val c = pu
    var steerInput by remember { mutableStateOf("") }
    val active = state.activeTask

    ControlCard(
        title = "Background Tasks & Continue Queue",
        icon = PuIcons.Bolt,
        badgeText = if (active != null) "1 Active" else "${state.resumableTasks.size} Queued",
        badgeBg = if (active != null) c.accentSoft else c.chip,
        badgeFg = if (active != null) c.accentText else c.textSub,
        badgeBorder = if (active != null) c.accentBorder else c.line,
    ) {
        if (active != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.accentSoft)
                    .border(1.dp, c.accentBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = active.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.text,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusPill(
                        text = if (active.totalSteps > 0) "${active.status.label} ${active.stepIndex}/${active.totalSteps}" else active.status.label,
                        bg = c.surface,
                        fg = c.accentText,
                        border = c.accentBorder,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = active.currentStepText,
                    fontSize = 12.sp,
                    color = c.textSub,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = steerInput,
                    onValueChange = { steerInput = it },
                    label = { Text("Live Steer (redirect mid-run)") },
                    placeholder = { Text("e.g., Choose the earliest delivery slot") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ControlActionButton(
                        label = "Send Steer",
                        onClick = {
                            val trimmed = steerInput.trim()
                            if (trimmed.isNotEmpty()) {
                                actions.onSteerActiveTask(active.id, trimmed)
                                steerInput = ""
                            }
                        },
                        modifier = Modifier.weight(1f),
                        primary = true,
                        enabled = steerInput.isNotBlank(),
                    )
                    ControlActionButton(
                        label = "Stop Task",
                        onClick = { actions.onStopActiveTask(active.id) },
                        modifier = Modifier.weight(1f),
                        danger = true,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        } else {
            Text(
                text = "No background agent currently executing.",
                fontSize = 12.sp,
                color = c.textSub,
            )
            Spacer(Modifier.height(8.dp))
        }

        if (state.resumableTasks.isNotEmpty()) {
            Text(
                text = "Paused & Stopped Tasks",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.text,
            )
            Spacer(Modifier.height(6.dp))
            state.resumableTasks.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.sunken)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = task.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${task.status.label} · ${task.currentStepText}",
                            fontSize = 11.5.sp,
                            color = c.textSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ControlActionButton(
                        label = "Continue",
                        onClick = { actions.onResumeTask(task.id) },
                        primary = true,
                        enabled = task.canResume,
                    )
                }
            }
        }
    }
}

// =============================================================================
// CARD 4: Scheduled Triggers
// =============================================================================

@Composable
private fun ScheduledTriggersCard(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    val c = pu
    val activeCount = state.triggers.count { it.enabled }

    ControlCard(
        title = "Scheduled Triggers & Automations",
        icon = PuIcons.Calendar,
        badgeText = "$activeCount Active",
        badgeBg = c.memorySoft,
        badgeFg = c.memoryText,
        badgeBorder = c.line,
    ) {
        if (state.triggers.isEmpty()) {
            Text(
                text = "No recurring or conditional triggers configured yet.",
                fontSize = 12.sp,
                color = c.textSub,
            )
        } else {
            state.triggers.forEach { trigger ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.sunken)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = trigger.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(trigger.scheduleText)
                                if (trigger.lastRunSummary.isNotBlank()) {
                                    append(" · ")
                                    append(trigger.lastRunSummary)
                                }
                            },
                            fontSize = 11.5.sp,
                            color = c.textSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = trigger.enabled,
                        onCheckedChange = { actions.onToggleTrigger(trigger.id, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.accent),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Quick-Add Local Presets",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = c.textSub,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ControlActionButton(
                label = "+ Morning Digest",
                onClick = { actions.onAddPresetTrigger("morning_digest") },
                modifier = Modifier.weight(1f),
            )
            ControlActionButton(
                label = "+ Night Evolution",
                onClick = { actions.onAddPresetTrigger("night_evolution_prep") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// =============================================================================
// CARD 5: Teach-by-Demo, Route Replay & Skill Crystallization
// =============================================================================

@Composable
private fun TeachDemoAndSkillCrystallizationCard(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    val c = pu
    var teachGoalInput by remember { mutableStateOf(state.teachingGoal) }
    var targetPkgInput by remember { mutableStateOf("") }

    ControlCard(
        title = "Teach-by-Demo & Skill Crystallization",
        icon = PuIcons.Route,
        badgeText = "${state.nightLoraTrajectoryCount} LoRA Traces",
        badgeBg = c.accentSoft,
        badgeFg = c.accentText,
        badgeBorder = c.accentBorder,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.sunken)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CompactStat(label = "Routes", value = "${state.taughtRoutes.size}")
            CompactStat(label = "SKILL.md", value = "${state.crystallizedSkillCount}")
            CompactStat(label = "Night-LoRA", value = "${state.nightLoraTrajectoryCount} ready")
        }

        Spacer(Modifier.height(10.dp))

        if (state.isTeaching) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.liveBg)
                    .border(1.dp, c.liveBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp),
            ) {
                Text(
                    text = "RECORDING DEMONSTRATION (${state.teachingStepsRecorded} steps)",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.liveText,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = state.teachingGoal.ifBlank { "Perform the task normally — passwords & OTPs are auto-redacted." },
                    fontSize = 12.5.sp,
                    color = c.text,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ControlActionButton(
                        label = "Stop & Compile Route",
                        onClick = actions::onStopAndCompileTeachDemo,
                        modifier = Modifier.weight(1f),
                        primary = true,
                    )
                    ControlActionButton(
                        label = "Cancel",
                        onClick = actions::onCancelTeachDemo,
                        danger = true,
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = teachGoalInput,
                onValueChange = { teachGoalInput = it },
                label = { Text("What should NOSIH learn?") },
                placeholder = { Text("e.g., Check order status on Swiggy") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = targetPkgInput,
                onValueChange = { targetPkgInput = it },
                label = { Text("Target App Package (optional)") },
                placeholder = { Text("e.g., in.swiggy.android") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            ControlActionButton(
                label = "Start Teach NOSIH Recording",
                onClick = {
                    val goal = teachGoalInput.trim().ifBlank { "Demonstrated app workflow" }
                    val pkg = targetPkgInput.trim().takeIf { it.isNotEmpty() }
                    actions.onStartTeachDemo(goal, pkg)
                },
                modifier = Modifier.fillMaxWidth(),
                primary = true,
            )
        }

        if (state.taughtRoutes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Learned Routes & Crystallized Skills",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.text,
            )
            Spacer(Modifier.height(6.dp))
            state.taughtRoutes.forEach { route ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.sunken)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = route.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append("${route.stepCount} steps")
                                if (route.slotCount > 0) append(" · ${route.slotCount} slots")
                                if (!route.skillName.isNullOrBlank()) append(" · ${route.skillName}")
                                if (route.replaySuccesses > 0) append(" · ${route.replaySuccesses}x ok")
                            },
                            fontSize = 11.sp,
                            color = c.textSub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ControlActionButton(
                        label = "Replay",
                        onClick = { actions.onReplayTaughtRoute(route.id) },
                        primary = !route.disabled,
                        enabled = !route.disabled,
                    )
                }
            }
        }
    }
}

// =============================================================================
// CARD 6: Encrypted Local Backup & Restore (.nosihbak)
// =============================================================================

@Composable
private fun EncryptedLocalBackupCard(
    state: AgentControlUiState,
    actions: AgentControlActions,
) {
    val c = pu
    var passphrase by remember { mutableStateOf("") }
    val summary = state.backupSummary

    ControlCard(
        title = "Encrypted Local Backup (.nosihbak)",
        icon = PuIcons.Lock,
        badgeText = "AES-256-GCM",
        badgeBg = c.secureSoft,
        badgeFg = c.secure,
        badgeBorder = c.secureBorder,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.sunken)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = summary.lastStatusText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = c.text,
            )
            val fileName = summary.lastBackupFileName
            val lastAt = summary.lastBackupAtMs
            if (fileName != null && lastAt != null) {
                Text(
                    text = "$fileName · ${summary.lastBackupSizeKb} KB · ${formatShortTimestamp(lastAt)}",
                    style = MonoStyle.copy(fontSize = 11.sp, color = c.textSub),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Includes PKG SQLite export, SKILL.md, routes, screen maps, triggers, privacy rules & LoRA metadata (${summary.totalBackupsCount} local archive(s)).",
                fontSize = 11.sp,
                color = c.textSub,
            )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text("Vault Passphrase (8+ chars, PBKDF2-SHA256)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ControlActionButton(
                label = if (summary.busy) "Working..." else "Export .nosihbak",
                onClick = { actions.onExportEncryptedBackup(passphrase) },
                modifier = Modifier.weight(1f),
                primary = true,
                enabled = !summary.busy && passphrase.length >= 8,
            )
            ControlActionButton(
                label = "Verify",
                onClick = { actions.onInspectLatestBackup(passphrase) },
                enabled = !summary.busy && passphrase.length >= 8 && summary.totalBackupsCount > 0,
            )
            ControlActionButton(
                label = "Restore",
                onClick = { actions.onRestoreLatestBackup(passphrase) },
                enabled = !summary.busy && passphrase.length >= 8 && summary.totalBackupsCount > 0,
            )
        }
    }
}

// =============================================================================
// Shared Material 3 Building Blocks (matching NosihDashboardScreen.kt tokens)
// =============================================================================

@Composable
private fun ControlCard(
    title: String,
    icon: ImageVector,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    badgeBorder: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = pu
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(icon, contentDescription = null, tint = c.accentText, modifier = Modifier.size(16.dp))
                Text(
                    text = title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(text = badgeText, bg = badgeBg, fg = badgeFg, border = badgeBorder)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun StatusPill(
    text: String,
    bg: Color,
    fg: Color,
    border: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MonoStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = fg),
            maxLines = 1,
        )
    }
}

@Composable
private fun CompactStat(label: String, value: String) {
    val c = pu
    Column(horizontalAlignment = Alignment.Start) {
        Text(text = label, fontSize = 10.5.sp, color = c.textSub)
        Text(
            text = value,
            style = MonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.text),
        )
    }
}

@Composable
private fun ControlActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
) {
    val c = pu
    val containerColor = when {
        danger -> c.dangerSoft
        primary -> c.primary
        else -> c.chip
    }
    val contentColor = when {
        danger -> c.danger
        primary -> c.onPrimary
        else -> c.text
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatShortTimestamp(epochMs: Long): String =
    SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(epochMs))
