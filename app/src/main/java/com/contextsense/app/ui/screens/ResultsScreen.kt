package com.contextsense.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.sensor.RateGuard
import com.contextsense.app.ui.ContextSenseViewModel
import com.contextsense.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    viewModel: ContextSenseViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val summaries by viewModel.trialSummaries.collectAsState()
    val scrollState = rememberScrollState()

    val trialsLowRate = summaries.filter { RateGuard.isLowRateSlot(it.requestedRateHz) }
    val trials50Hz = summaries.filter { !RateGuard.isLowRateSlot(it.requestedRateHz) }

    val accLowRate = if (trialsLowRate.isNotEmpty()) {
        val totalWins = trialsLowRate.sumOf { it.totalWindows }
        val correctWins = trialsLowRate.sumOf { it.correctWindows }
        if (totalWins > 0) (correctWins.toFloat() / totalWins) * 100f else 0f
    } else 0f

    val acc50Hz = if (trials50Hz.isNotEmpty()) {
        val totalWins = trials50Hz.sumOf { it.totalWindows }
        val correctWins = trials50Hz.sumOf { it.correctWindows }
        if (totalWins > 0) (correctWins.toFloat() / totalWins) * 100f else 0f
    } else 0f

    val totalTrials = summaries.size
    val totalWindows = summaries.sumOf { it.totalWindows }
    val totalCorrect = summaries.sumOf { it.correctWindows }
    val overallAccuracy = if (totalWindows > 0) (totalCorrect.toFloat() / totalWindows) * 100f else 0f

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Results & CSV Export",
                        fontWeight = FontWeight.Bold,
                        color = NavyPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = NavyPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SlateBackground)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(SlateBackground)
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Overall Summary Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "OVERALL EXPERIMENT PROGRESS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted,
                        fontWeight = FontWeight.Bold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "Completed Trials:", color = SlateTextDark)
                        Text(text = "$totalTrials / 24 trials", fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "Labelled Windows:", color = SlateTextDark)
                        Text(text = "$totalWindows / 480 windows", fontWeight = FontWeight.Bold, color = NavyPrimary)
                    }
                    HorizontalDivider(color = SlateCardBorder)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "Overall Accuracy:", fontWeight = FontWeight.Bold, color = NavyPrimary)
                        Text(
                            text = "${"%.1f".format(overallAccuracy)}%",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = if (overallAccuracy >= 80f) MintBadgeText else NavyPrimary
                        )
                    }
                }
            }

            // Rate Comparison Card (6.25 Hz vs 50 Hz)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "SAMPLING RATE COMPARISON (6.25 Hz vs 50 Hz)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted,
                        fontWeight = FontWeight.Bold
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = IceBlueCard),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, IceBlueBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = "6.25 Hz Rate", fontWeight = FontWeight.Bold, color = NavyPrimary)
                                Text(text = "${trialsLowRate.size} trials", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${"%.1f".format(accLowRate)}%",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    color = NavyPrimary
                                )
                            }
                        }

                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MintSoft),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MintBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = "50 Hz Rate", fontWeight = FontWeight.Bold, color = MintBadgeText)
                                Text(text = "${trials50Hz.size} trials", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${"%.1f".format(acc50Hz)}%",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    color = MintBadgeText
                                )
                            }
                        }
                    }
                }
            }

            // Per Context Accuracy Breakdown
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PER-CONTEXT BREAKDOWN",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted,
                        fontWeight = FontWeight.Bold
                    )

                    listOf(
                        PhoneContext.DESK,
                        PhoneContext.HAND_WALKING,
                        PhoneContext.POCKET_WALKING,
                        PhoneContext.MOVING_BUS
                    ).forEach { ctx ->
                        val ctxTrials = summaries.filter { it.actualContext == ctx.displayName }
                        val ctxWins = ctxTrials.sumOf { it.totalWindows }
                        val ctxCorrect = ctxTrials.sumOf { it.correctWindows }
                        val ctxAcc = if (ctxWins > 0) (ctxCorrect.toFloat() / ctxWins) * 100f else 0f

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = ctx.displayName, style = MaterialTheme.typography.bodyMedium, color = SlateTextDark)
                            Text(
                                text = if (ctxWins > 0) "${"%.1f".format(ctxAcc)}% ($ctxWins wins)" else "No data",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ctxWins > 0) NavyPrimary else SlateTextMuted
                            )
                        }
                    }
                }
            }

            // Export Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "DATA PACKAGE EXPORT (100% OFFLINE)",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Exports three raw CSV datasets:\n• sensor_raw.csv (all timestamped readings)\n• window_results.csv (2s window features & predictions)\n• trials_summary.csv (trial metadata & accuracy)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateTextMuted
                    )

                    Button(
                        onClick = {
                            val intent = viewModel.getShareIntent()
                            if (intent != null) {
                                context.startActivity(Intent.createChooser(intent, "Export ContextSense CSVs"))
                            } else {
                                Toast.makeText(context, "No CSV data found to export. Run trials first!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Export CSV Files", fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Device Storage Path:\n${context.getExternalFilesDir(null)?.absolutePath}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextMuted
                    )
                }
            }
        }
    }
}
