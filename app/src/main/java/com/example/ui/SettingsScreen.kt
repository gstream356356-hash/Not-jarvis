package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.viewmodel.ChatViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ChatViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val wakeWordEnabled by viewModel.wakeWordEnabled.collectAsState()
    val wakeWordText by viewModel.wakeWordText.collectAsState()
    val aiMode by viewModel.aiMode.collectAsState()
    val customTemperature by viewModel.customTemperature.collectAsState()
    val thinkingMode by viewModel.thinkingMode.collectAsState()

    // Database memory moments collected reactively
    val database = com.example.data.AppDatabase.getDatabase(context)
    val memoryMoments by database.memoryMomentDao().getAllMemoryMoments().collectAsState(initial = emptyList())
    val messages by viewModel.messages.collectAsState()

    var overlayEnabled by remember { mutableStateOf(false) }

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
            // --- TOP BAR ---
            TopAppBar(
                title = {
                    Text(
                        text = "BRAIN & SETTINGS",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp,
                            color = SleekLavenderAccent
                        )
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = SleekTextLight
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )

            // --- CONFIGURATION LIST ---
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 40.dp)
            ) {
                // SECTION 1: AI BRAIN BEHAVIOR
                item {
                    SettingsSectionTitle(title = "AI Brain Behavior")
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SleekSurface),
                        border = borderStroke(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // AI Mode selector
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Online Connection Mode", color = SleekTextLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Toggle online Gemini 3.5 vs local offline chatbot", color = SleekTextMuted, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = aiMode == "online",
                                    onCheckedChange = { isOnline ->
                                        viewModel.aiMode.value = if (isOnline) "online" else "offline"
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = SleekPurpleAccent,
                                        checkedTrackColor = SleekLavenderAccent,
                                        uncheckedThumbColor = SleekDeepSlate,
                                        uncheckedTrackColor = SleekTextMuted
                                    ),
                                    modifier = Modifier.testTag("ai_mode_switch")
                                )
                            }

                            Divider(color = SleekBorderAlpha, modifier = Modifier.padding(vertical = 12.dp))

                            // Temperature tuning
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Brain Temperature: ${String.format(Locale.US, "%.2f", customTemperature)}", color = SleekTextLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = if (customTemperature > 1.0f) "Highly Creative" else if (customTemperature > 0.6f) "Organic Friend" else "Deterministic",
                                        color = SleekLavenderAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Higher temperatures generate more human-like, witty friend banter.", color = SleekTextMuted, fontSize = 11.sp)
                                Slider(
                                    value = customTemperature,
                                    onValueChange = { viewModel.customTemperature.value = it },
                                    valueRange = 0.1f..1.5f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = SleekLavenderAccent,
                                        activeTrackColor = SleekLavenderAccent,
                                        inactiveTrackColor = SleekBorderAlpha
                                    ),
                                    modifier = Modifier.testTag("temp_slider")
                                )
                            }

                            Divider(color = SleekBorderAlpha, modifier = Modifier.padding(vertical = 12.dp))

                            // Chain of thought toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Show Brain Logic Accordion", color = SleekTextLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Displays real-time on-device thoughts inside chat bubbles", color = SleekTextMuted, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = thinkingMode,
                                    onCheckedChange = { viewModel.thinkingMode.value = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = SleekPurpleAccent,
                                        checkedTrackColor = SleekLavenderAccent,
                                        uncheckedThumbColor = SleekDeepSlate,
                                        uncheckedTrackColor = SleekTextMuted
                                    )
                                )
                            }
                        }
                    }
                }

                // SECTION 2: HANDS-FREE SUMMON CONTROLS
                item {
                    SettingsSectionTitle(title = "Hands-Free Summon")
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SleekSurface),
                        border = borderStroke(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            // Custom wake word textbox
                            Column {
                                Text("Wake Word Identifier", color = SleekTextLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                TextField(
                                    value = wakeWordText,
                                    onValueChange = { viewModel.wakeWordText.value = it },
                                    placeholder = { Text("e.g. echo", color = SleekTextMuted) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("wake_word_textbox"),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = SleekDeepSlate,
                                        unfocusedContainerColor = SleekDeepSlate,
                                        focusedTextColor = SleekTextLight,
                                        unfocusedTextColor = SleekTextLight,
                                        focusedIndicatorColor = SleekLavenderAccent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    singleLine = true
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Speak 'Hey [Wake Word]' or just '[Wake Word]' to trigger listening.", color = SleekTextMuted, fontSize = 11.sp)
                            }

                            Divider(color = SleekBorderAlpha, modifier = Modifier.padding(vertical = 12.dp))

                            // Background listener service toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Background Listening Service", color = SleekTextLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Listen for wake word in the background (Low drain foreground service)", color = SleekTextMuted, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = wakeWordEnabled,
                                    onCheckedChange = { isEnabled ->
                                        viewModel.toggleBackgroundWakeWord(isEnabled)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = SleekPurpleAccent,
                                        checkedTrackColor = SleekLavenderAccent,
                                        uncheckedThumbColor = SleekDeepSlate,
                                        uncheckedTrackColor = SleekTextMuted
                                    ),
                                    modifier = Modifier.testTag("background_listen_switch")
                                )
                            }

                            Divider(color = SleekBorderAlpha, modifier = Modifier.padding(vertical = 12.dp))

                            // Floating Chat head toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Draggable Floating Chat Head", color = SleekTextLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Overlay button sits on other apps for rapid voice calling", color = SleekTextMuted, fontSize = 11.sp)
                                }
                                Switch(
                                    checked = overlayEnabled,
                                    onCheckedChange = { isEnabled ->
                                        overlayEnabled = isEnabled
                                        viewModel.toggleFloatingOverlay(isEnabled)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = SleekPurpleAccent,
                                        checkedTrackColor = SleekLavenderAccent,
                                        uncheckedThumbColor = SleekDeepSlate,
                                        uncheckedTrackColor = SleekTextMuted
                                    ),
                                    modifier = Modifier.testTag("floating_overlay_switch")
                                )
                            }
                        }
                    }
                }

                // SECTION 3: MEMORY & STORAGE STATS
                item {
                    SettingsSectionTitle(title = "Local Conversation Core")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatCard(
                            label = "Chat Bubble Count",
                            value = "${messages.size}",
                            icon = Icons.Default.History,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            label = "Memory Moments",
                            value = "${memoryMoments.size}",
                            icon = Icons.Default.Psychology,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // SECTION 4: LONG-TERM MEMORIES VIEWER
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = SleekLavenderAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Stored Memories Database",
                            color = SleekTextLight,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (memoryMoments.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SleekSurface)
                                .border(1.dp, SleekBorderAlpha, RoundedCornerShape(12.dp))
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No personal moments or preferences stored yet. Say: 'Remember that I love matcha lattes' during chat to register!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SleekTextMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Display lists of stored memory moments with delete capability
                items(memoryMoments) { moment ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SleekSurface.copy(alpha = 0.6f)),
                        border = borderStroke(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = moment.content,
                                    color = SleekTextLight,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tone: ${moment.emotionalTone.uppercase()} • ${SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date(moment.timestamp))}",
                                    color = SleekTextMuted,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            IconButton(
                                onClick = {
                                    coroutineScope.launch(Dispatchers.IO) {
                                        database.memoryMomentDao().deleteMemoryMomentById(moment.id)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Memory",
                                    tint = SleekLavenderAccent.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // SECTION 5: MASTER RESET BUTTONS
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { viewModel.clearAllConversations() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            border = borderStroke(SleekLavenderAccent.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_chat_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, tint = SleekLavenderAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reset Conversation History", color = SleekLavenderAccent, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { viewModel.clearAllLongTermMemory() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                            border = borderStroke(SleekLavenderAccent.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wipe_memory_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = SleekLavenderAccent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Wipe Long-Term Memory DB", color = SleekLavenderAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        color = SleekLavenderAccent,
        fontWeight = FontWeight.Black,
        fontSize = 11.sp,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
fun StatCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SleekSurface),
        border = borderStroke(),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = SleekLavenderAccent, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = value, color = SleekTextLight, fontWeight = FontWeight.Black, fontSize = 24.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = label, color = SleekTextMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
        }
    }
}

fun borderStroke(color: Color = SleekBorderAlpha) = androidx.compose.foundation.BorderStroke(1.dp, color)
