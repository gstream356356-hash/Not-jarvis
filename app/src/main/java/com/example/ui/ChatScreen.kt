package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatMessage
import com.example.data.ChatSession
import com.example.service.ToolParser
import com.example.ui.theme.*
import com.example.viewmodel.ChatViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentSession by viewModel.currentSession.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val isAILoading by viewModel.isAILoading.collectAsState()
    val aiMode by viewModel.aiMode.collectAsState()
    val thinkingMode by viewModel.thinkingMode.collectAsState()
    val isContinuousModeActive by viewModel.isContinuousModeActive.collectAsState()

    val cameraActive by viewModel.cameraActive.collectAsState()
    val screenActive by viewModel.screenActive.collectAsState()
    val selectedImageUri by viewModel.selectedImageUri.collectAsState()
    val isAgentLoopActive by viewModel.isAgentLoopActive.collectAsState()
    val agentLoopGoal by viewModel.agentLoopGoal.collectAsState()

    val view = LocalView.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    fun captureScreenShotAndAttach() {
        if (com.example.service.EchoAccessibilityService.isServiceRunning) {
            com.example.service.EchoAccessibilityService.instance?.captureSystemScreenshot { bitmap ->
                if (bitmap != null) {
                    viewModel.handleCapturedImage(bitmap)
                } else {
                    val fallbackBitmap = captureInAppScreenshot(view)
                    if (fallbackBitmap != null) {
                        viewModel.handleCapturedImage(fallbackBitmap)
                    }
                }
            }
        } else {
            val fallbackBitmap = captureInAppScreenshot(view)
            if (fallbackBitmap != null) {
                viewModel.handleCapturedImage(fallbackBitmap)
            }
        }
    }

    var showSessionMenu by remember { mutableStateOf(false) }
    var userTextInput by remember { mutableStateOf("") }
    var showAgentDialog by remember { mutableStateOf(false) }
    var agentGoalInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Auto-scroll to latest message
    LaunchedEffect(messages.size, isAILoading) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SleekMidnight, SleekDeepSlate)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .statusBarsPadding()
        ) {
            // --- TOP HEADER PANEL (SLEEK IMPLEMENTATION) ---
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Sleek Gradient pulsing circle avatar from Design HTML
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(SleekLavenderAccent, SleekPurpleAccent)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // Pulsing inner ring
                            val infiniteTransition = rememberInfiniteTransition()
                            val scaleRing by infiniteTransition.animateFloat(
                                initialValue = 0.7f,
                                targetValue = 0.95f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(1500, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                )
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize(scaleRing)
                                    .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                            )
                        }

                        // App Title & Status
                        Column {
                            Text(
                                text = "ECHO",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.5.sp,
                                    color = SleekTextLight
                                )
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (aiMode == "online") SleekActiveGreen else SleekTextMuted)
                                )
                                Text(
                                    text = if (aiMode == "online") "ONLINE • GEMINI 3.5" else "ON-DEVICE • OFFLINE BRAIN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        fontSize = 9.sp,
                                        color = SleekTextMuted
                                    )
                                )
                                if (isContinuousModeActive) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(SleekActiveGreen.copy(alpha = 0.15f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "HANDS-FREE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                color = SleekActiveGreen
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                actions = {
                    // Session switch trigger
                    IconButton(
                        onClick = { showSessionMenu = true },
                        modifier = Modifier.testTag("session_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Chat Sessions",
                            tint = SleekTextLight
                        )
                    }
                    // Navigation to settings
                    IconButton(
                        onClick = onNavigateBackToSettings(onNavigateToSettings),
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = SleekTextLight
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )

            // --- SESSION SWITCHER DROPDOWN SHEET ---
            DropdownMenu(
                expanded = showSessionMenu,
                onDismissRequest = { showSessionMenu = false },
                modifier = Modifier
                    .background(SleekDeepSlate)
                    .width(220.dp)
                    .border(1.dp, SleekBorderAlpha, RoundedCornerShape(12.dp))
            ) {
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = SleekLavenderAccent)
                            Text("New Friend Session", color = SleekLavenderAccent, fontWeight = FontWeight.Bold)
                        }
                    },
                    onClick = {
                        viewModel.createNewSession("Friend Session #${sessions.size + 1}")
                        showSessionMenu = false
                    }
                )
                Divider(color = SleekBorderAlpha)
                sessions.forEach { session ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = session.title,
                                color = if (session.id == currentSession?.id) SleekLavenderAccent else SleekTextLight,
                                fontWeight = if (session.id == currentSession?.id) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            viewModel.selectSession(session)
                            showSessionMenu = false
                        }
                    )
                }
            }

            // --- MAIN CHAT FEED AREA ---
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty() && !isAILoading) {
                    // Empty chat display
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = null,
                            tint = SleekLavenderAccent.copy(alpha = 0.2f),
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Your sleek pocket confidant.",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = SleekTextLight
                            ),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Speak or type. Customize the brain behavior, ask to change phone states, or just chat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SleekTextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp)
                    ) {
                        items(messages) { message ->
                            ChatBubble(
                                message = message,
                                isCoTVisible = thinkingMode
                            )
                        }

                        if (isAILoading) {
                            item {
                                TypingIndicator()
                            }
                        }
                    }
                }
            }
        }

        // --- LIVE CAMERA FLOATING VISOR VIEWPORT HUD ---
        if (cameraActive) {
            Box(
                modifier = Modifier
                    .padding(top = 100.dp, end = 16.dp)
                    .size(width = 180.dp, height = 240.dp)
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SleekDeepSlate.copy(alpha = 0.85f))
                    .border(2.dp, SleekLavenderAccent, RoundedCornerShape(16.dp))
            ) {
                CameraPreview(
                    modifier = Modifier.fillMaxSize(),
                    onPreviewViewCreated = { previewViewRef = it }
                )
                // Visual HUD indicators
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Red.copy(alpha = 0.8f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "REC",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                // Active status light pulsing
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .align(Alignment.BottomStart)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "JARVIS EYE v3",
                        color = SleekLavenderAccent,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Close button
                IconButton(
                    onClick = { viewModel.toggleCameraActive() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Camera",
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        // --- GLOBAL SCREEN SHARING ACTIVE HUD ---
        if (screenActive) {
            Box(
                modifier = Modifier
                    .padding(top = 100.dp, start = 16.dp)
                    .align(Alignment.TopStart)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SleekLavenderAccent.copy(alpha = 0.15f))
                    .border(1.dp, SleekLavenderAccent, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(SleekActiveGreen, CircleShape)
                    )
                    Text(
                        text = "SCREEN FEED ACTIVE",
                        color = SleekTextLight,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.toggleScreenActive() },
                        modifier = Modifier.size(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Screen Vision",
                            tint = SleekTextMuted,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }
        }

        // --- FLOATING CONTROL HUB PANEL (TEXT BAR & QUICK BUTTON) ---
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, SleekMidnight.copy(alpha = 0.95f), SleekMidnight)
                    )
                )
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Image preview above the input bar
                if (selectedImageUri != null) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, SleekLavenderAccent, RoundedCornerShape(12.dp))
                    ) {
                        AsyncImage(
                            model = selectedImageUri,
                            contentDescription = "Attached image",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        IconButton(
                            onClick = { viewModel.clearSelectedImage() },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove image",
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }

                // Vision HUD Controls row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Camera toggle chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (cameraActive) SleekLavenderAccent.copy(alpha = 0.2f) else SleekSurface)
                            .border(1.dp, if (cameraActive) SleekLavenderAccent else SleekBorderAlpha, RoundedCornerShape(16.dp))
                            .clickable { viewModel.toggleCameraActive() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = null,
                                tint = if (cameraActive) SleekLavenderAccent else SleekTextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Camera Live",
                                color = if (cameraActive) SleekLavenderAccent else SleekTextLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Screen toggle chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (screenActive) SleekLavenderAccent.copy(alpha = 0.2f) else SleekSurface)
                            .border(1.dp, if (screenActive) SleekLavenderAccent else SleekBorderAlpha, RoundedCornerShape(16.dp))
                            .clickable { viewModel.toggleScreenActive() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Screenshot,
                                contentDescription = null,
                                tint = if (screenActive) SleekLavenderAccent else SleekTextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Screen Live",
                                color = if (screenActive) SleekLavenderAccent else SleekTextLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Jarvis Agent Mode Chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isAgentLoopActive) Color.Red.copy(alpha = 0.15f) else SleekSurface)
                            .border(1.dp, if (isAgentLoopActive) Color.Red else SleekBorderAlpha, RoundedCornerShape(16.dp))
                            .clickable {
                                if (isAgentLoopActive) {
                                    viewModel.stopAutonomousAgent()
                                } else {
                                    showAgentDialog = true
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (isAgentLoopActive) Color.Red else SleekTextMuted, CircleShape)
                            )
                            Text(
                                text = if (isAgentLoopActive) "Stop Jarvis" else "Jarvis Agent",
                                color = if (isAgentLoopActive) Color.Red else SleekTextLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Capture/Snap button if camera or screen is active
                    if (cameraActive || screenActive) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(SleekLavenderAccent)
                                .clickable {
                                    if (cameraActive) {
                                        previewViewRef?.bitmap?.let { bitmap ->
                                            viewModel.handleCapturedImage(bitmap)
                                        }
                                    } else if (screenActive) {
                                        captureScreenShotAndAttach()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Snap Frame",
                                    color = Color.Black,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Sleek input bar container row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(28.dp))
                            .background(SleekSurface)
                            .border(1.dp, SleekBorderAlpha, RoundedCornerShape(28.dp))
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = userTextInput,
                            onValueChange = { userTextInput = it },
                            placeholder = { Text("Type a message...", color = SleekTextMuted, fontSize = 14.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_text_input"),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                disabledContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = SleekTextLight,
                                unfocusedTextColor = SleekTextLight
                            ),
                            maxLines = 3
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        
                        if (userTextInput.trim().isNotEmpty() || selectedImageUri != null) {
                            IconButton(
                                onClick = {
                                    // Auto capture active feeds if no image was snapped manually
                                    if (cameraActive && selectedImageUri == null) {
                                        previewViewRef?.bitmap?.let { bitmap ->
                                            viewModel.sendMessage(userTextInput, overrideBitmap = bitmap)
                                        } ?: viewModel.sendMessage(userTextInput)
                                    } else if (screenActive && selectedImageUri == null) {
                                        if (com.example.service.EchoAccessibilityService.isServiceRunning) {
                                            com.example.service.EchoAccessibilityService.instance?.captureSystemScreenshot { bitmap ->
                                                if (bitmap != null) {
                                                    viewModel.sendMessage(userTextInput, overrideBitmap = bitmap)
                                                } else {
                                                    val fallback = captureInAppScreenshot(view)
                                                    viewModel.sendMessage(userTextInput, overrideBitmap = fallback)
                                                }
                                            }
                                        } else {
                                            val fallback = captureInAppScreenshot(view)
                                            viewModel.sendMessage(userTextInput, overrideBitmap = fallback)
                                        }
                                    } else {
                                        viewModel.sendMessage(userTextInput)
                                    }
                                    userTextInput = ""
                                },
                                modifier = Modifier
                                    .testTag("send_message_button")
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SleekLavenderAccent.copy(alpha = 0.15f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = "Send",
                                    tint = SleekLavenderAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // VoiceSummonButton right aligned
                    VoiceSummonButton(
                        isRecording = isRecording,
                        onStartRecording = { viewModel.startVoiceInput() },
                        onStopRecording = { viewModel.stopVoiceInput() }
                    )
                }
            }
        }
    }

    if (showAgentDialog) {
        AlertDialog(
            onDismissRequest = { showAgentDialog = false },
            title = {
                Text(
                    text = "Launch Jarvis Autonomous Agent",
                    fontWeight = FontWeight.Bold,
                    color = SleekTextLight
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Jarvis will autonomously take screenshots, decide actions, and perform screen clicks/gestures to achieve your goal.",
                        color = SleekTextMuted,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = agentGoalInput,
                        onValueChange = { agentGoalInput = it },
                        label = { Text("Task / Automation Goal", color = SleekLavenderAccent) },
                        placeholder = { Text("e.g. Open YouTube and search dynamic music", color = SleekTextMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = SleekTextLight,
                            unfocusedTextColor = SleekTextLight,
                            focusedBorderColor = SleekLavenderAccent,
                            unfocusedBorderColor = SleekBorderAlpha
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (agentGoalInput.isNotBlank()) {
                            viewModel.startAutonomousAgent(agentGoalInput)
                            showAgentDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SleekLavenderAccent,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Launch", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAgentDialog = false }
                ) {
                    Text("Cancel", color = SleekTextMuted)
                }
            },
            containerColor = SleekSurface
        )
    }
}

@Composable
fun ChatBubble(
    message: ChatMessage,
    isCoTVisible: Boolean
) {
    val isUser = message.sender == "user"
    val alignment = if (isUser) Alignment.End else Alignment.Start
    
    // Applying exact colors from HTML:
    // User bubble background: SleekPurpleAccent (#381E72), text: SleekLavenderLight (#EADDFF)
    // AI bubble background: SleekSurface (#2D2F31), text: SleekTextLight (#E2E2E6)
    val bubbleColor = if (isUser) SleekPurpleAccent else SleekSurface
    val textColor = if (isUser) SleekLavenderLight else SleekTextLight
    val borderColor = if (isUser) Color.Transparent else SleekBorderAlpha
    
    // User has top-right sharp corner, AI has top-left sharp corner
    val cornerShape = if (isUser) {
        RoundedCornerShape(18.dp, 18.dp, 2.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 2.dp)
    }

    val displayDate = remember(message.timestamp) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.timestamp))
    }

    val cleanText = remember(message.text) {
        ToolParser.cleanText(message.text)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalAlignment = alignment
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .clip(cornerShape)
                .background(bubbleColor)
                .border(1.dp, borderColor, cornerShape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Message body
                Text(
                    text = cleanText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Normal,
                        lineHeight = 20.sp,
                        color = textColor
                    )
                )

                if (message.imagePath != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    AsyncImage(
                        model = message.imagePath,
                        contentDescription = "Captured Screen or Frame",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, SleekBorderAlpha, RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                // Tool Action tag with Sleek details
                if (message.isToolCall && message.toolName != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SleekLavenderAccent.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = SleekLavenderAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "ACTION: ${message.toolName}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = SleekLavenderAccent
                            )
                        )
                    }
                }

                // Date stamp
                Text(
                    text = displayDate,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        color = if (isUser) SleekLavenderLight.copy(alpha = 0.5f) else SleekTextMuted.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }

        // --- Chain of Thought (CoT) / System Reasoning Trace ---
        if (!isUser && !message.rawThought.isNullOrEmpty() && isCoTVisible) {
            var expandedCoT by remember { mutableStateOf(false) }
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SleekDeepSlate)
                    .border(1.dp, SleekBorderAlpha, RoundedCornerShape(12.dp))
                    .clickable { expandedCoT = !expandedCoT }
                    .padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = "Internal Reasoning Trace",
                        tint = SleekLavenderAccent.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Internal Reasoning Trace",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = SleekLavenderAccent.copy(alpha = 0.8f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (expandedCoT) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = SleekLavenderAccent.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }

                AnimatedVisibility(
                    visible = expandedCoT,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = message.rawThought ?: "",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = SleekLavenderAccent.copy(alpha = 0.60f),
                                lineHeight = 14.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceSummonButton(
    isRecording: Boolean,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition()
    
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    val waveAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

    // Sleek primary accent: lavender/lilac #D0BCFF, inner mic: #381E72
    val buttonBgColor = if (isRecording) SleekPurpleAccent else SleekLavenderAccent
    val iconColor = if (isRecording) SleekLavenderAccent else SleekPurpleAccent

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .testTag("voice_summon_hub")
            .size(56.dp)
    ) {
        if (isRecording) {
            // Concentric Glowing Audio Wave circles matching the Sleek layout
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(SleekLavenderAccent.copy(alpha = waveAlpha))
            )
        }

        // Sleek 2xl rounded button as shown in design HTML footer: "rounded-2xl w-14 h-14 bg-[#D0BCFF]"
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(buttonBgColor)
                .clickable {
                    if (isRecording) onStopRecording() else onStartRecording()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isRecording) Icons.Default.Hearing else Icons.Default.Mic,
                contentDescription = if (isRecording) "Stop Listening" else "Start Talking",
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun TypingIndicator() {
    val infiniteTransition = rememberInfiniteTransition()
    val dotCount = 3
    val dotAnimators = (0 until dotCount).map { index ->
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 1000
                    0f at index * 150
                    1f at index * 150 + 300
                    0f at index * 150 + 600
                },
                repeatMode = RepeatMode.Restart
            )
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(SleekSurface)
                .border(1.dp, SleekBorderAlpha, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Thinking",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = SleekTextMuted
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    dotAnimators.forEach { animator ->
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .scale(animator.value)
                                .clip(CircleShape)
                                .background(SleekLavenderAccent)
                        )
                    }
                }
            }
        }
    }
}

fun onNavigateBackToSettings(onNavigate: () -> Unit): () -> Unit {
    return onNavigate
}

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    onPreviewViewCreated: (PreviewView) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    
    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                onPreviewViewCreated(this)
            }
        },
        modifier = modifier,
        update = { previewView ->
            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview
                    )
                } catch (e: Exception) {
                    android.util.Log.e("CameraPreview", "Camera preview binding failed", e)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    )
}

fun captureInAppScreenshot(view: android.view.View): android.graphics.Bitmap? {
    return try {
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        view.draw(canvas)
        bitmap
    } catch (e: Exception) {
        android.util.Log.e("ChatScreen", "Failed to capture in-app screenshot: ${e.message}")
        null
    }
}
