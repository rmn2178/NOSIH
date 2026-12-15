package com.nosih.takeover

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nosih.core.action.ConfirmChoice
import com.nosih.core.tool.HandBackOutcome
import com.nosih.ui.theme.MonoStyle
import com.nosih.ui.theme.NosihTheme
import com.nosih.ui.theme.PuIcons
import com.nosih.ui.theme.pu
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Full Jetpack Compose activity for approving sensitive actions or taking over the screen
 * during background automation, then handing control cleanly back to NOSIH.
 *
 * Native NOSIH Compose takeover & approval screen using `NosihTheme`.
 */
class NosihTakeoverActivity : ComponentActivity() {

    private val requestedIdState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedIdState.value = intent.getStringExtra(EXTRA_REQUEST_ID)

        setContent {
            NosihTheme(dark = isSystemInDarkTheme()) {
                val controller = HumanTakeoverController.activeController
                if (controller == null) {
                    LaunchedEffect(Unit) { finish() }
                    return@NosihTheme
                }

                val allPending by controller.pendingInteractions.collectAsState()
                val requestedId = requestedIdState.value
                val active = if (!requestedId.isNullOrBlank()) {
                    allPending.firstOrNull { it.requestId == requestedId }
                } else {
                    allPending.firstOrNull()
                }

                LaunchedEffect(active) {
                    if (active == null) {
                        finish()
                    }
                }

                if (active != null) {
                    BackHandler(enabled = true) {
                        when (active) {
                            is PendingInteraction.PendingApproval ->
                                controller.submitApproval(active.requestId, ConfirmChoice.Deny)
                            is PendingInteraction.PendingTakeover ->
                                controller.submitHandBack(
                                    requestId = active.requestId,
                                    userFinished = false,
                                    outcome = HandBackOutcome.aborted,
                                )
                        }
                        finish()
                    }
                    TakeoverScreen(
                        interaction = active,
                        controller = controller,
                        onOpenTargetApp = { pkg ->
                            controller.markUserOpenedTargetApp(active.requestId)
                            launchTargetApp(pkg)
                        },
                        onApprove = { choice ->
                            controller.submitApproval(active.requestId, choice)
                            finish()
                        },
                        onHandBack = { userFinished, note ->
                            controller.submitHandBack(
                                requestId = active.requestId,
                                userFinished = userFinished,
                                note = note,
                                outcome = HandBackOutcome.complete,
                            )
                            finish()
                        },
                        onAbort = {
                            controller.submitHandBack(
                                requestId = active.requestId,
                                userFinished = false,
                                outcome = HandBackOutcome.aborted,
                            )
                            finish()
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedIdState.value = intent.getStringExtra(EXTRA_REQUEST_ID)
    }

    private fun launchTargetApp(packageName: String?) {
        if (packageName.isNullOrBlank()) return
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        if (launchIntent != null) {
            runCatching { startActivity(launchIntent) }
        }
    }

    companion object {
        const val EXTRA_REQUEST_ID = "com.nosih.takeover.EXTRA_REQUEST_ID"

        fun createIntent(context: Context, requestId: String? = null): Intent =
            Intent(context, NosihTakeoverActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (!requestId.isNullOrBlank()) {
                    putExtra(EXTRA_REQUEST_ID, requestId)
                }
            }
    }
}

@Composable
private fun TakeoverScreen(
    interaction: PendingInteraction,
    controller: HumanTakeoverController,
    onOpenTargetApp: (String?) -> Unit,
    onApprove: (ConfirmChoice) -> Unit,
    onHandBack: (userFinished: Boolean, note: String?) -> Unit,
    onAbort: () -> Unit,
) {
    val colors = pu
    val accentPair = riskColors(interaction.riskCategory)
    val icon = riskIcon(interaction.riskCategory)

    var handBackNote by remember(interaction.requestId) { mutableStateOf("") }
    var elapsedSeconds by remember(interaction.requestId) { mutableStateOf(0L) }

    LaunchedEffect(interaction.requestId) {
        while (true) {
            elapsedSeconds = ((System.currentTimeMillis() - interaction.createdAtMs) / 1000L).coerceAtLeast(0L)
            delay(1_000L)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = accentPair.soft,
                        border = BorderStroke(1.dp, accentPair.border),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accentPair.fg,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = interaction.riskCategory.displayLabel,
                                color = accentPair.fg,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    Text(
                        text = formatElapsed(elapsedSeconds),
                        style = MonoStyle.copy(fontSize = 12.sp, color = colors.textSub),
                    )
                }

                Text(
                    text = when (interaction) {
                        is PendingInteraction.PendingApproval -> "Confirm Sensitive Action"
                        is PendingInteraction.PendingTakeover ->
                            if (interaction.userOpenedApp) "Hand Back to NOSIH When Ready"
                            else "Human Takeover Required"
                    },
                    color = colors.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 28.sp,
                )

                Text(
                    text = interaction.reason,
                    color = colors.text2,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                )

                // Detail Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.line),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DetailRow("Task Goal", interaction.goal)
                        DetailRow(
                            "Target App",
                            buildString {
                                append(interaction.targetAppLabel)
                                interaction.targetPackage?.let { append(" ($it)") }
                            },
                        )

                        when (interaction) {
                            is PendingInteraction.PendingApproval -> {
                                DetailRow("Requested Action", interaction.actionSummary)
                                interaction.amount?.takeIf { it.isNotBlank() }?.let {
                                    DetailRow("Amount", it, highlightColor = colors.money)
                                }
                            }
                            is PendingInteraction.PendingTakeover -> {
                                interaction.item?.takeIf { it.isNotBlank() }?.let {
                                    DetailRow("Item / Target", it)
                                }
                                interaction.amount?.takeIf { it.isNotBlank() }?.let {
                                    DetailRow("Amount", it, highlightColor = colors.money)
                                }
                                interaction.address?.takeIf { it.isNotBlank() }?.let {
                                    DetailRow("Address / Destination", it)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.sunken, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                ) {
                                    Text(
                                        text = interaction.instructions,
                                        color = colors.text,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                    )
                                }
                            }
                        }
                    }
                }

                if (interaction is PendingInteraction.PendingTakeover) {
                    OutlinedTextField(
                        value = handBackNote,
                        onValueChange = { handBackNote = it.take(240) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Optional note for NOSIH (e.g., OTP entered, paid via UPI)") },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                    )

                    val inputCount = controller.handoverCounter.currentInputCount()
                    if (interaction.userOpenedApp || inputCount > 0) {
                        Text(
                            text = "NOSIH is paused safely while you control ${interaction.targetAppLabel}.",
                            color = colors.textSub,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (interaction) {
                    is PendingInteraction.PendingApproval -> {
                        Button(
                            onClick = { onApprove(ConfirmChoice.Once) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                        ) {
                            Text("Approve Once", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }

                        if (interaction.allowTaskWide) {
                            OutlinedButton(
                                onClick = { onApprove(ConfirmChoice.Task) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.line),
                            ) {
                                Text(
                                    text = "Approve for This Task",
                                    color = colors.text,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onApprove(ConfirmChoice.Deny) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.dangerBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.dangerSoft,
                                contentColor = colors.danger,
                            ),
                        ) {
                            Text("Deny", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }
                    }

                    is PendingInteraction.PendingTakeover -> {
                        if (!interaction.targetPackage.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { onOpenTargetApp(interaction.targetPackage) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.accentBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.accentSoft,
                                    contentColor = colors.accentText,
                                ),
                            ) {
                                Text(
                                    text = "Open ${interaction.targetAppLabel} for Human Takeover",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                )
                            }
                        }

                        Button(
                            onClick = { onHandBack(false, handBackNote.takeIf { it.isNotBlank() }) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                        ) {
                            Text("Done — Resume NOSIH", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onHandBack(true, handBackNote.takeIf { it.isNotBlank() }) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.line),
                            ) {
                                Text("I Finished It", color = colors.text, fontSize = 13.sp)
                            }
                            TextButton(
                                onClick = onAbort,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Text("Stop Task", color = colors.danger, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    highlightColor: Color? = null,
) {
    val colors = pu
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label.uppercase(),
            color = colors.textSub,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
        )
        Text(
            text = value,
            color = highlightColor ?: colors.text,
            fontSize = 14.sp,
            fontWeight = if (highlightColor != null) FontWeight.Bold else FontWeight.Medium,
            lineHeight = 20.sp,
        )
    }
}

private data class RiskPalette(val fg: Color, val soft: Color, val border: Color)

@Composable
private fun riskColors(category: TakeoverRiskCategory): RiskPalette {
    val c = pu
    return when (category) {
        TakeoverRiskCategory.PAYMENT_OR_UPI -> RiskPalette(c.money, c.moneySoft, c.moneyBorder)
        TakeoverRiskCategory.IRREVERSIBLE_DELETE,
        TakeoverRiskCategory.UNTRUSTED_CONTENT,
        -> RiskPalette(c.danger, c.dangerSoft, c.dangerBorder)
        TakeoverRiskCategory.OTP_OR_LOGIN,
        TakeoverRiskCategory.PRIVACY_PROTECTED_APP,
        TakeoverRiskCategory.ACCOUNT_OR_SYSTEM,
        -> RiskPalette(c.secure, c.secureSoft, c.secureBorder)
        TakeoverRiskCategory.IRREVERSIBLE_SEND,
        TakeoverRiskCategory.GENERAL_CONFIRMATION,
        -> RiskPalette(c.accentText, c.accentSoft, c.accentBorder)
    }
}

private fun riskIcon(category: TakeoverRiskCategory): ImageVector = when (category) {
    TakeoverRiskCategory.PAYMENT_OR_UPI -> PuIcons.Card
    TakeoverRiskCategory.OTP_OR_LOGIN -> PuIcons.Lock
    TakeoverRiskCategory.IRREVERSIBLE_DELETE -> PuIcons.Trash
    TakeoverRiskCategory.IRREVERSIBLE_SEND -> PuIcons.Plane
    TakeoverRiskCategory.PRIVACY_PROTECTED_APP,
    TakeoverRiskCategory.ACCOUNT_OR_SYSTEM,
    -> PuIcons.Shield
    TakeoverRiskCategory.UNTRUSTED_CONTENT,
    TakeoverRiskCategory.GENERAL_CONFIRMATION,
    -> PuIcons.Alert
}

private fun formatElapsed(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
