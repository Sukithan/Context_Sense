package com.contextsense.app.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.contextsense.app.data.model.WindowResult
import com.contextsense.app.sensor.RateGuard
import com.contextsense.app.ui.ContextSenseViewModel
import com.contextsense.app.ui.TrialPhase
import com.contextsense.app.ui.theme.*

@Composable
fun LiveTrialScreen(
    viewModel: ContextSenseViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToResults: () -> Unit
) {
    val phase by viewModel.trialPhase.collectAsState()
    val countdownSec by viewModel.countdownSec.collectAsState()
    val recordedWindows by viewModel.recordedWindows.collectAsState()
    val lastTrial by viewModel.lastCompletedTrial.collectAsState()
    val liveSnapshot by viewModel.liveSnapshot.collectAsState()
    val liveVariance by viewModel.liveVariance.collectAsState()
    val actualContext by viewModel.selectedContext.collectAsState()
    val rateHz by viewModel.selectedRateHz.collectAsState()
    val rateLabel = RateGuard.formatRate(rateHz)

    // Keep screen awake during 5s countdown + 40s recording so Samsung's 30s screen timeout never freezes sensors
    val view = LocalView.current
    DisposableEffect(phase) {
        val active = (phase == TrialPhase.COUNTDOWN || phase == TrialPhase.RECORDING)
        view.keepScreenOn = active
        val window = (view.context as? Activity)?.window
        if (active) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            view.keepScreenOn = false
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (phase) {
            TrialPhase.COUNTDOWN -> {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "PREPARE PHONE",
                    style = MaterialTheme.typography.titleMedium,
                    color = SlateTextMuted,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .clip(CircleShape)
                        .background(NavyPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$countdownSec",
                        fontSize = 72.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Target: ${actualContext.displayName} ($rateLabel Hz)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Place the device into its designated position now.\nTransition movement is excluded from data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextMuted,
                    modifier = Modifier.padding(horizontal = 24.dp),
                    lineHeight = 22.sp
                )
                Spacer(modifier = Modifier.weight(1f))

                OutlinedButton(
                    onClick = {
                        viewModel.cancelTrial()
                        onNavigateBack()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, NavyPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NavyPrimary)
                ) {
                    Text("Cancel", fontWeight = FontWeight.Bold)
                }
            }

            TrialPhase.RECORDING -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "RECORDING TRIAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = RedAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${actualContext.displayName} ($rateLabel Hz)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                    }
                    Text(
                        text = "Window ${recordedWindows.size} / 20",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { recordedWindows.size / 20f },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = NavyPrimary,
                    trackColor = IceBlueCard
                )

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("2s Variance", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                            Text("${"%.3f".format(liveVariance)}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Light", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                            Text("${"%.1f".format(liveSnapshot.lightLux)} lx", fontWeight = FontWeight.Bold, color = NavyPrimary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Actual Rate", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                            Text("${"%.2f".format(liveSnapshot.actualRateHz)} Hz", fontWeight = FontWeight.Bold, color = BlueAccent)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "COMPLETED 2-SECOND WINDOWS",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(recordedWindows.reversed()) { win ->
                        WindowResultRow(win)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.cancelTrial()
                        onNavigateBack()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, RedAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAccent)
                ) {
                    Text("Abort Trial", fontWeight = FontWeight.Bold)
                }
            }

            TrialPhase.COMPLETED, TrialPhase.IDLE -> {
                Spacer(modifier = Modifier.height(16.dp))
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MintBadgeText,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(MintBadgeBg)
                        .padding(16.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Trial Completed!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )

                lastTrial?.let { summary ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = summary.trialId,
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Ground Truth Context:", color = SlateTextMuted)
                                Text("${summary.actualContext} (R${summary.repetition})", fontWeight = FontWeight.Bold, color = NavyPrimary)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Req / Del / Proc Rate:", color = SlateTextMuted)
                                Text("${summary.formattedRateHz} / ${"%.2f".format(summary.deliveredRateHz)} / ${"%.2f".format(summary.processedRateHz)} Hz", fontWeight = FontWeight.Bold, color = NavyPrimary)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Windows Processed:", color = SlateTextMuted)
                                Text("${summary.correctWindows} / ${summary.totalWindows} correct", fontWeight = FontWeight.Bold, color = NavyPrimary)
                            }
                            HorizontalDivider(color = SlateCardBorder)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Trial Accuracy:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = NavyPrimary)
                                Text(
                                    "${"%.1f".format(summary.accuracyPercent)}%",
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (summary.accuracyPercent >= 80f) MintBadgeText else AmberAccent
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Button(
                    onClick = {
                        viewModel.resetTrialToIdle()
                        onNavigateBack()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) {
                    Text("Record Next Trial", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = {
                        viewModel.resetTrialToIdle()
                        onNavigateToResults()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, NavyPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NavyPrimary)
                ) {
                    Text("View Experiment Results & Export", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun WindowResultRow(result: WindowResult) {
    val bgColor = if (result.isCorrect) MintSoft else Color(0xFFFEF2F2)
    val borderColor = if (result.isCorrect) MintBorder else Color(0xFFFECACA)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = result.windowId,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NavyPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[${"%.1f".format(result.startSec)}s - ${"%.1f".format(result.endSec)}s]",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                }
                Text(
                    text = "V: ${"%.2f".format(result.motionVariance)} | S: ${"%.3f".format(result.orientationStability)} | ${"%.1f".format(result.dominantFrequency)}Hz | ${result.meanLux?.let { "%.0f".format(it) } ?: "--"} lx",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = result.predictedContext,
                    fontWeight = FontWeight.Bold,
                    color = if (result.isCorrect) MintBadgeText else RedAccent,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (result.isCorrect) {
                    Icon(Icons.Default.Check, contentDescription = "Correct", tint = MintBadgeText)
                } else {
                    Icon(Icons.Default.Close, contentDescription = "Wrong", tint = RedAccent)
                }
            }
        }
    }
}
