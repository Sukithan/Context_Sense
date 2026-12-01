package com.contextsense.app.ui.screens

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.contextsense.app.R
import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.ui.ContextSenseViewModel
import com.contextsense.app.ui.theme.*

@Composable
fun DashboardScreen(
    viewModel: ContextSenseViewModel,
    onNavigateToSetup: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToResults: () -> Unit
) {
    DisposableEffect(Unit) {
        viewModel.startContinuousMonitoring()
        onDispose {
            viewModel.stopContinuousMonitoring()
        }
    }

    val liveSnapshot by viewModel.liveSnapshot.collectAsState()
    val livePrediction by viewModel.livePrediction.collectAsState()
    val liveVariance by viewModel.liveVariance.collectAsState()
    val liveFeatures by viewModel.liveFeatures.collectAsState()
    val trialSummaries by viewModel.trialSummaries.collectAsState()
    val status = viewModel.sensorStatus

    val scrollState = rememberScrollState()

    val totalTrials = trialSummaries.size
    val lastAccuracy = if (trialSummaries.isNotEmpty()) {
        "${"%.1f".format(trialSummaries.last().accuracyPercent)}%"
    } else {
        "--"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "ContextSense Logo",
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "ContextSense",
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = NavyPrimary
                    )
                    Text(
                        text = "Sensor-based context recognition",
                        fontSize = 13.sp,
                        color = SlateTextMuted
                    )
                }
            }

            IconButton(onClick = { /* Menu / About */ }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Options",
                    tint = SlateTextMuted
                )
            }
        }

        // Row 1: Sensor Status & Current Device Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left Card: Sensor Status
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = MintSoft),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MintBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Sensors,
                            contentDescription = null,
                            tint = Color(0xFF0D9488),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sensor Status",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = NavyPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Accelerometer", fontSize = 12.sp, color = SlateTextDark)
                        BadgePill(text = if (status.hasAccelerometer) "Active" else "Off", isActive = status.hasAccelerometer)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Light Sensor", fontSize = 12.sp, color = SlateTextDark)
                        BadgePill(text = if (status.hasLightSensor) "Active" else "Off", isActive = status.hasLightSensor)
                    }
                }
            }

            // Right Card: Current Device
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = IceBlueCard),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, IceBlueBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = null,
                            tint = NavyPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Current Device",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = NavyPrimary
                        )
                    }

                    Text(
                        text = if (Build.MODEL.contains("Galaxy", true) || Build.MODEL.contains("SM-", true)) "Samsung Galaxy A25" else Build.MODEL,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = NavyPrimary
                    )

                    Text(
                        text = "Android ${Build.VERSION.RELEASE}",
                        fontSize = 12.sp,
                        color = SlateTextMuted
                    )
                }
            }
        }

        // Row 2: Quick Stats Card (Dark Navy Gradient)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF082B4C), Color(0xFF0B3B66))
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Quick Stats",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Stat 1: Completed Trials
                        StatColumn(
                            icon = Icons.Default.Assignment,
                            value = "$totalTrials",
                            label = "Trials Completed",
                            modifier = Modifier.weight(1f)
                        )

                        Box(modifier = Modifier.width(1.dp).height(38.dp).background(Color.White.copy(alpha = 0.2f)))

                        // Stat 2: Last Accuracy
                        StatColumn(
                            icon = Icons.Default.CheckCircleOutline,
                            value = lastAccuracy,
                            label = "Last Accuracy",
                            modifier = Modifier.weight(1f)
                        )

                        Box(modifier = Modifier.width(1.dp).height(38.dp).background(Color.White.copy(alpha = 0.2f)))

                        // Stat 3: CSVs Ready
                        StatColumn(
                            icon = Icons.Default.CloudUpload,
                            value = if (totalTrials > 0) "3" else "0",
                            label = "CSVs Ready",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Live Recognition Pill / Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "LIVE RECOGNITION (2s WINDOW)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "V: ${"%.2f".format(liveVariance)} • P: ${"%.2f".format(liveFeatures?.periodicity ?: 0f)} • Cad: ${"%.1f".format(liveFeatures?.dominantFrequency ?: 0f)} Hz • ${"%.0f".format(liveSnapshot.lightLux)} lx",
                        fontSize = 12.sp,
                        color = SlateTextDark
                    )
                }

                val (badgeBg, badgeText) = when (livePrediction) {
                    PhoneContext.DESK -> MintBadgeBg to MintBadgeText
                    PhoneContext.HAND_WALKING -> IceBlueCard to BlueAccent
                    PhoneContext.POCKET_WALKING -> Color(0xFFF3E8FF) to PurpleAccent
                    PhoneContext.MOVING_BUS -> Color(0xFFFEF3C7) to AmberAccent
                    PhoneContext.UNKNOWN -> SlateBackground to SlateTextMuted
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = badgeBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, badgeText.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = livePrediction.displayName,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = badgeText
                    )
                }
            }
        }

        // Row 3: 2x2 Action Tiles
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // First Row of Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tile 1: Start New Experiment (Dark Navy Primary)
                ActionTile(
                    modifier = Modifier.weight(1f),
                    title = "Start New\nExperiment",
                    icon = Icons.Default.PlayCircle,
                    isPrimary = true,
                    onClick = onNavigateToSetup
                )

                // Tile 2: Live Monitoring (Soft Ice Blue)
                ActionTile(
                    modifier = Modifier.weight(1f),
                    title = "Live\nMonitoring",
                    icon = Icons.Default.Timeline,
                    iconTint = CyanAccent,
                    isPrimary = false,
                    onClick = onNavigateToSetup
                )
            }

            // Second Row of Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tile 3: Experiment History
                ActionTile(
                    modifier = Modifier.weight(1f),
                    title = "Experiment\nHistory",
                    icon = Icons.Default.History,
                    iconTint = BlueAccent,
                    isPrimary = false,
                    onClick = onNavigateToHistory
                )

                // Tile 4: Results & Analysis
                ActionTile(
                    modifier = Modifier.weight(1f),
                    title = "Results &\nAnalysis",
                    icon = Icons.Default.BarChart,
                    iconTint = CyanAccent,
                    isPrimary = false,
                    onClick = onNavigateToResults
                )
            }
        }

        // Row 4: Latest Activity Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = NavyPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Latest Activity",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NavyPrimary
                        )
                    }

                    Text(
                        text = "View All",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = BlueAccent,
                        modifier = Modifier.clickable { onNavigateToHistory() }
                    )
                }

                HorizontalDivider(color = SlateCardBorder.copy(alpha = 0.5f))

                if (trialSummaries.isEmpty()) {
                    Text(
                        text = "No trials completed yet. Tap 'Start New Experiment' to record your first trial.",
                        fontSize = 13.sp,
                        color = SlateTextMuted,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    val recent = trialSummaries.takeLast(2).reversed()
                    recent.forEachIndexed { index, trial ->
                        ActivityRow(
                            title = "Trial #${trial.trialId} completed",
                            subtitle = "Activity: ${trial.actualContext} • Accuracy: ${"%.1f".format(trial.accuracyPercent)}%",
                            time = "${(index + 1) * 2} min ago",
                            isUpload = false
                        )
                    }
                    ActivityRow(
                        title = "CSVs Prepared & Ready",
                        subtitle = "sensor_raw.csv & window_results.csv",
                        time = "Ready",
                        isUpload = true
                    )
                }
            }
        }
    }
}

@Composable
fun BadgePill(text: String, isActive: Boolean) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) MintBadgeBg else SlateBackground
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isActive) MintBadgeText else SlateTextMuted
        )
    }
}

@Composable
fun StatColumn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = Color.White
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.75f)
        )
    }
}

@Composable
fun ActionTile(
    modifier: Modifier = Modifier,
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color = Color.White,
    isPrimary: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = if (isPrimary) NavyPrimary else IceBlueCard
    val borderColor = if (isPrimary) NavyPrimary else IceBlueBorder
    val titleColor = if (isPrimary) Color.White else NavyPrimary

    Card(
        modifier = modifier
            .height(100.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(26.dp)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (isPrimary) Color.White.copy(alpha = 0.7f) else SlateTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = titleColor,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
fun ActivityRow(
    title: String,
    subtitle: String,
    time: String,
    isUpload: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (isUpload) Icons.Default.CloudUpload else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (isUpload) BlueAccent else MintBadgeText,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = NavyPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = SlateTextMuted
                )
            }
        }

        Text(
            text = time,
            fontSize = 11.sp,
            color = SlateTextMuted
        )
    }
}
