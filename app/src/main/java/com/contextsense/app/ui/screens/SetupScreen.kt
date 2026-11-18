package com.contextsense.app.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.ui.ContextSenseViewModel
import com.contextsense.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    viewModel: ContextSenseViewModel,
    onBack: () -> Unit,
    onStartTrial: () -> Unit
) {
    val selectedContext by viewModel.selectedContext.collectAsState()
    val selectedRateHz by viewModel.selectedRateHz.collectAsState()
    val selectedRepetition by viewModel.selectedRepetition.collectAsState()
    val status = viewModel.sensorStatus

    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "New Experiment",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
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
                actions = {
                    IconButton(onClick = { /* Help Dialog */ }) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = "Help",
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
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Section 1: Select Context
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        tint = NavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Select Context",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NavyPrimary
                        )
                        Text(
                            text = "Choose the activity or device placement for this trial.",
                            fontSize = 12.sp,
                            color = SlateTextMuted
                        )
                    }
                }

                // 2x2 Grid of Context Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ContextCard(
                        modifier = Modifier.weight(1f),
                        context = PhoneContext.DESK,
                        icon = Icons.Default.DesktopWindows,
                        isSelected = selectedContext == PhoneContext.DESK,
                        onSelect = { viewModel.selectedContext.value = PhoneContext.DESK }
                    )
                    ContextCard(
                        modifier = Modifier.weight(1f),
                        context = PhoneContext.HAND_WALKING,
                        icon = Icons.Default.DirectionsWalk,
                        isSelected = selectedContext == PhoneContext.HAND_WALKING,
                        onSelect = { viewModel.selectedContext.value = PhoneContext.HAND_WALKING }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ContextCard(
                        modifier = Modifier.weight(1f),
                        context = PhoneContext.POCKET_WALKING,
                        icon = Icons.Default.StayCurrentPortrait,
                        isSelected = selectedContext == PhoneContext.POCKET_WALKING,
                        onSelect = { viewModel.selectedContext.value = PhoneContext.POCKET_WALKING }
                    )
                    ContextCard(
                        modifier = Modifier.weight(1f),
                        context = PhoneContext.MOVING_BUS,
                        icon = Icons.Default.DirectionsBus,
                        isSelected = selectedContext == PhoneContext.MOVING_BUS,
                        onSelect = { viewModel.selectedContext.value = PhoneContext.MOVING_BUS }
                    )
                }
            }

            // Section 2: Sampling Rate
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = NavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Sampling Rate",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NavyPrimary
                        )
                        Text(
                            text = "Sensor data collection frequency.",
                            fontSize = 12.sp,
                            color = SlateTextMuted
                        )
                    }
                }

                // 2-Segmented Pill Toggle
                SegmentedPill2(
                    option1 = "5 Hz",
                    option2 = "50 Hz",
                    selectedRate = selectedRateHz,
                    onSelect = { viewModel.selectedRateHz.value = it }
                )
            }

            // Section 3: Trial Number
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        tint = NavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Trial Number",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NavyPrimary
                        )
                        Text(
                            text = "Select the trial index for this context.",
                            fontSize = 12.sp,
                            color = SlateTextMuted
                        )
                    }
                }

                // 3-Segmented Control
                SegmentedPill3(
                    selectedRepetition = selectedRepetition,
                    onSelect = { viewModel.selectedRepetition.value = it }
                )
            }

            // Section 4: Recording Duration
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = NavyPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Recording Duration",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = NavyPrimary
                        )
                        Text(
                            text = "Amount of usable sensor data to record.",
                            fontSize = 12.sp,
                            color = SlateTextMuted
                        )
                    }
                }

                // 40s duration pill card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = IceBlueCard),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, IceBlueBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = null,
                                tint = NavyPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "40 seconds usable data",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = NavyPrimary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = SlateTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Section 5: Device / Sensor Readiness
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = null,
                            tint = NavyPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Device / Sensor Readiness",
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
                        Column {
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

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(text = "Accelerometer", fontSize = 11.sp, color = SlateTextDark)
                                BadgePill(text = if (status.hasAccelerometer) "Ready" else "Missing", isActive = status.hasAccelerometer)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(text = "Light Sensor", fontSize = 11.sp, color = SlateTextDark)
                                BadgePill(text = if (status.hasLightSensor) "Ready" else "Missing", isActive = status.hasLightSensor)
                            }
                        }
                    }
                }
            }

            // Bottom Action Buttons
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        viewModel.startTrial()
                        onStartTrial()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Start Recording",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }

                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, NavyPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NavyPrimary)
                ) {
                    Text(
                        text = "Cancel",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun ContextCard(
    modifier: Modifier = Modifier,
    context: PhoneContext,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val bgColor = if (isSelected) MintSoft else Color.White
    val borderColor = if (isSelected) Color(0xFF0D9488) else SlateCardBorder

    Box(
        modifier = modifier
            .height(84.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onSelect() }
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) Color(0xFF0D9488) else NavyPrimary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = context.displayName,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = NavyPrimary
            )
        }

        // Top right checkmark badge if selected
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(NavyPrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun SegmentedPill2(
    option1: String,
    option2: String,
    selectedRate: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Option 1: 5 Hz
            val isOpt1 = selectedRate == 5
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isOpt1) NavyPrimary else Color.Transparent)
                    .clickable { onSelect(5) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option1,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (isOpt1) Color.White else NavyPrimary
                )
            }

            // Option 2: 50 Hz
            val isOpt2 = selectedRate == 50
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isOpt2) NavyPrimary else Color.Transparent)
                    .clickable { onSelect(50) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option2,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (isOpt2) Color.White else NavyPrimary
                )
            }
        }
    }
}

@Composable
fun SegmentedPill3(
    selectedRepetition: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(1.dp, SlateCardBorder)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            listOf(1, 2, 3).forEach { rep ->
                val isSelected = selectedRepetition == rep
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) NavyPrimary else Color.Transparent)
                        .clickable { onSelect(rep) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$rep",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (isSelected) Color.White else NavyPrimary
                    )
                }
            }
        }
    }
}
