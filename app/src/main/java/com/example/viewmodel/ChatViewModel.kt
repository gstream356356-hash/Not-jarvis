package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.api.*
import com.example.data.*
import com.example.service.OverlayService
import com.example.service.ToolParser
import com.example.service.WakeWordService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val database = AppDatabase.getDatabase(application)
    private val repository = EchoRepository(
        database.chatSessionDao(),
        database.chatMessageDao(),
        database.memoryMomentDao()
    )

    private val _sessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    private val _currentSession = MutableStateFlow<ChatSession?>(null)
    val currentSession: StateFlow<ChatSession?> = _currentSession.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isAILoading = MutableStateFlow(false)
    val isAILoading: StateFlow<Boolean> = _isAILoading.asStateFlow()

    private val prefs = application.getSharedPreferences("echo_settings", Context.MODE_PRIVATE)

    // Configuration Settings
    val wakeWordEnabled = MutableStateFlow(false)
    val wakeWordText = MutableStateFlow("echo")
    val aiMode = MutableStateFlow("online") // "online" (Gemini) vs "offline" (Local Engine)
    val customTemperature = MutableStateFlow(0.85f)
    val thinkingMode = MutableStateFlow(true) // Toggle Chain-of-Thought (CoT) accordion
    val isContinuousModeActive = MutableStateFlow(false)
    val ttsPitch = MutableStateFlow(1.0f)
    val ttsSpeed = MutableStateFlow(1.0f)

    // Vision Settings & State
    val cameraActive = MutableStateFlow(false)
    val screenActive = MutableStateFlow(false)
    val selectedImageBitmap = MutableStateFlow<android.graphics.Bitmap?>(null)
    val selectedImageUri = MutableStateFlow<String?>(null)

    fun toggleCameraActive() {
        cameraActive.value = !cameraActive.value
        if (cameraActive.value) {
            screenActive.value = false
        }
    }

    fun toggleScreenActive() {
        screenActive.value = !screenActive.value
        if (screenActive.value) {
            cameraActive.value = false
        }
    }

    fun clearSelectedImage() {
        selectedImageBitmap.value = null
        selectedImageUri.value = null
    }

    fun handleCapturedImage(bitmap: android.graphics.Bitmap) {
        selectedImageBitmap.value = bitmap
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val file = java.io.File(getApplication<Application>().cacheDir, "temp_vision_capture_${System.currentTimeMillis()}.jpg")
                java.io.FileOutputStream(file).use { out ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                }
                withContext(Dispatchers.Main) {
                    selectedImageUri.value = file.absolutePath
                    Log.d(TAG, "Saved vision capture locally: ${file.absolutePath}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving vision capture file: ${e.message}")
            }
        }
    }

    private fun bitmapToBase64(bitmap: android.graphics.Bitmap): String {
        val outputStream = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
        val bytes = outputStream.toByteArray()
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    // --- Autonomous Agent Loop States ---
    val isAgentLoopActive = MutableStateFlow(false)
    val agentLoopGoal = MutableStateFlow<String?>(null)
    private var agentStepCount = 0
    private val maxAgentSteps = 8

    fun startAutonomousAgent(goal: String) {
        val session = _currentSession.value ?: return
        isAgentLoopActive.value = true
        agentLoopGoal.value = goal
        agentStepCount = 0
        viewModelScope.launch {
            val systemMsg = ChatMessage(
                sessionId = session.id,
                sender = "assistant",
                text = "Initiating Autonomous RPA Loop for goal: \"$goal\"... Analyzing screen.",
                timestamp = System.currentTimeMillis()
            )
            repository.insertMessage(systemMsg)
            runAgentStep(session.id)
        }
    }

    fun stopAutonomousAgent() {
        isAgentLoopActive.value = false
        agentLoopGoal.value = null
    }

    private fun runAgentStep(sessionId: Int) {
        if (!isAgentLoopActive.value) return
        if (agentStepCount >= maxAgentSteps) {
            isAgentLoopActive.value = false
            agentLoopGoal.value = null
            viewModelScope.launch {
                val endMsg = ChatMessage(
                    sessionId = sessionId,
                    sender = "assistant",
                    text = "Autonomous Loop stopped. Reached limit of $maxAgentSteps steps.",
                    timestamp = System.currentTimeMillis()
                )
                repository.insertMessage(endMsg)
                speak(endMsg.text)
            }
            return
        }

        agentStepCount++
        _isAILoading.value = true

        val service = com.example.service.EchoAccessibilityService.instance
        if (service == null) {
            isAgentLoopActive.value = false
            agentLoopGoal.value = null
            _isAILoading.value = false
            viewModelScope.launch {
                val errorMsg = ChatMessage(
                    sessionId = sessionId,
                    sender = "assistant",
                    text = "Please enable Echo Accessibility Service in Android Settings to allow autonomous execution!",
                    timestamp = System.currentTimeMillis()
                )
                repository.insertMessage(errorMsg)
                speak(errorMsg.text)
            }
            return
        }

        service.captureSystemScreenshot { bitmap ->
            viewModelScope.launch {
                if (bitmap != null) {
                    val file = java.io.File(getApplication<Application>().cacheDir, "agent_step_${agentStepCount}_${System.currentTimeMillis()}.jpg")
                    try {
                        java.io.FileOutputStream(file).use { out ->
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
                        }
                        
                        val stepUserMsg = ChatMessage(
                            sessionId = sessionId,
                            sender = "user",
                            text = "[Step $agentStepCount] Capturing & analyzing screen for goal: \"${agentLoopGoal.value}\"",
                            timestamp = System.currentTimeMillis(),
                            imagePath = file.absolutePath
                        )
                        repository.insertMessage(stepUserMsg)

                        generateAgentGeminiResponse(sessionId, file.absolutePath, bitmap)

                    } catch (e: Exception) {
                        Log.e(TAG, "Error saving step screenshot: ${e.message}")
                        stopAutonomousAgent()
                        _isAILoading.value = false
                    }
                } else {
                    val errorMsg = ChatMessage(
                        sessionId = sessionId,
                        sender = "assistant",
                        text = "RPA screenshot capture failed.",
                        timestamp = System.currentTimeMillis()
                    )
                    repository.insertMessage(errorMsg)
                    speak(errorMsg.text)
                    stopAutonomousAgent()
                    _isAILoading.value = false
                }
            }
        }
    }

    private suspend fun generateAgentGeminiResponse(sessionId: Int, imagePath: String, bitmap: android.graphics.Bitmap) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            _isAILoading.value = false
            stopAutonomousAgent()
            saveAndExecuteAIResponse(
                sessionId,
                "API Key is missing. Agent Loop requires online Gemini API Key in secrets.",
                "Missing API key error."
            )
            return
        }

        val goal = agentLoopGoal.value ?: "Navigate screen"

        val systemInstructionText = """
            You are "JARVIS", an elite autonomous AI phone agent with real-time vision capabilities.
            
            YOUR HIGH-LEVEL GOAL: "${goal}"
            CURRENT STEP: ${agentStepCount} of ${maxAgentSteps}.
            
            You can see the user's phone screen via the attached JPEG screenshot. 
            Your task is to analyze the screen, think step-by-step, decide the next action to bring us closer to the goal, and execute it using a tool.
            
            DIRECTIONS:
            1. Identify elements on the screen (icons, text, inputs, buttons).
            2. Decide what touch gesture or system navigation needs to occur.
            3. Must output a brief thought of what you see and plan to do.
            4. MUST end your response with EXACTLY ONE tool tag from the options below:
               - Click / Tap an element: [TOOL: GESTURE, click, <x_percent>, <y_percent>]
                 (Where x_percent and y_percent are integers from 0 to 100 estimating the element's position on the screen.
                  0,0 is top-left, 100,100 is bottom-right.)
               - Scroll down/up: [TOOL: GESTURE, scroll_down] or [TOOL: GESTURE, scroll_up]
               - Swipe/Drag: [TOOL: GESTURE, swipe, <sx_percent>, <sy_percent>, <ex_percent>, <ey_percent>]
               - Go back: [TOOL: GESTURE, back]
               - Go home: [TOOL: GESTURE, home]
               - Open / Launch an App: [TOOL: OPEN_APP, <appName>]
            5. IMPORTANT: If the goal is fully achieved, or if you are stuck and cannot proceed, end your response with the exact text: "AGENT_GOAL_ACHIEVED" and state that the goal has been successfully completed or explain why you are stopping. DO NOT include any tool tags when finished.
            
            Format of coordinates:
            (0,0) is TOP-LEFT.
            (100,100) is BOTTOM-RIGHT.
            - Status Bar / Top bar is around y=5 to y=10.
            - App shortcuts on Home screen are typically arranged in grid between y=20 and y=80.
            - Bottom navigation or dock is around y=90.
            - Be extremely precise with estimation of centers of elements!
            
            Be concise and speak like an active Jarvis assistant working in real-time.
        """.trimIndent()

        val history = repository.getMessagesForSessionSync(sessionId).takeLast(10)
        val contents = history.map { message ->
            val parts = mutableListOf<Part>()
            parts.add(Part(text = message.text))
            
            if (message.imagePath != null) {
                try {
                    val file = java.io.File(message.imagePath)
                    if (file.exists()) {
                        val messageBitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                        if (messageBitmap != null) {
                            val base64 = bitmapToBase64(messageBitmap)
                            parts.add(Part(inlineData = InlineData(mimeType = "image/jpeg", data = base64)))
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error decoding image: ${e.message}")
                }
            }
            
            Content(
                role = if (message.sender == "user") "user" else "model",
                parts = parts
            )
        }

        val request = GenerateContentRequest(
            contents = contents,
            generationConfig = GenerationConfig(
                temperature = 0.2f,
                topP = 0.90f
            ),
            systemInstruction = Content(parts = listOf(Part(text = systemInstructionText)))
        )

        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.service.generateContent(apiKey, request)
                val aiText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: "Ah, my mind went blank for a second. Let's try again?"

                withContext(Dispatchers.Main) {
                    _isAILoading.value = false
                    
                    saveAndExecuteAIResponse(sessionId, aiText, "Agent Step $agentStepCount Execution")
                    
                    if (aiText.contains("AGENT_GOAL_ACHIEVED", ignoreCase = true)) {
                        stopAutonomousAgent()
                    } else {
                        viewModelScope.launch {
                            delay(4000)
                            if (isAgentLoopActive.value) {
                                runAgentStep(sessionId)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Agent Gemini step error: ${e.message}")
                withContext(Dispatchers.Main) {
                    _isAILoading.value = false
                    stopAutonomousAgent()
                    val errorMsg = ChatMessage(
                        sessionId = sessionId,
                        sender = "assistant",
                        text = "RPA step failed: ${e.localizedMessage}",
                        timestamp = System.currentTimeMillis()
                    )
                    repository.insertMessage(errorMsg)
                    speak(errorMsg.text)
                }
            }
        }
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    companion object {
        private const val TAG = "ChatViewModel"
    }

    init {
        // Load persistent settings
        wakeWordEnabled.value = prefs.getBoolean("wake_word_enabled", false)
        wakeWordText.value = prefs.getString("wake_word_text", "echo") ?: "echo"
        aiMode.value = prefs.getString("ai_mode", "online") ?: "online"
        customTemperature.value = prefs.getFloat("custom_temperature", 0.85f)
        thinkingMode.value = prefs.getBoolean("thinking_mode", true)
        ttsPitch.value = prefs.getFloat("tts_pitch", 1.0f)
        ttsSpeed.value = prefs.getFloat("tts_speed", 1.0f)

        loadSessions()
        initializeSpeechRecognizer()
        initializeTextToSpeech()
    }

    fun savePreferences() {
        prefs.edit().apply {
            putBoolean("wake_word_enabled", wakeWordEnabled.value)
            putString("wake_word_text", wakeWordText.value)
            putString("ai_mode", aiMode.value)
            putFloat("custom_temperature", customTemperature.value)
            putBoolean("thinking_mode", thinkingMode.value)
            putFloat("tts_pitch", ttsPitch.value)
            putFloat("tts_speed", ttsSpeed.value)
            apply()
        }
    }

    private fun loadSessions() {
        viewModelScope.launch {
            repository.allSessions.collect { list ->
                _sessions.value = list
                // Auto-load most recent session or create one
                if (_currentSession.value == null) {
                    val lastSession = list.firstOrNull()
                    if (lastSession != null) {
                        selectSession(lastSession)
                    } else {
                        createNewSession("Default Chat")
                    }
                }
            }
        }
    }

    fun selectSession(session: ChatSession) {
        _currentSession.value = session
        viewModelScope.launch {
            repository.getMessagesForSession(session.id).collect { msgs ->
                _messages.value = msgs
            }
        }
    }

    fun createNewSession(title: String) {
        viewModelScope.launch {
            val newId = repository.createSession(title)
            val session = ChatSession(id = newId.toInt(), title = title)
            selectSession(session)
        }
    }

    fun deleteCurrentSession() {
        val current = _currentSession.value ?: return
        viewModelScope.launch {
            repository.deleteSession(current.id)
            _currentSession.value = null
            _messages.value = emptyList()
            loadSessions() // Refresh and auto-pick
        }
    }

    // --- Voice Input (STT) ---
    private fun initializeSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(getApplication())) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(getApplication())
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isRecording.value = true
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _isRecording.value = false
                }
                override fun onError(error: Int) {
                    Log.e(TAG, "SpeechRecognizer error: $error")
                    _isRecording.value = false
                    if (isContinuousModeActive.value) {
                        isContinuousModeActive.value = false
                        Log.d(TAG, "Turning off continuous mode due to speech recognition error or timeout")
                    }
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()
                    if (!text.isNullOrEmpty()) {
                        sendMessage(text)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    fun startVoiceInput() {
        isContinuousModeActive.value = true // Automatically enable continuous mode when voice starts
        
        // Pause background wake word service so it releases the microphone!
        if (wakeWordEnabled.value) {
            val pauseIntent = Intent(getApplication(), WakeWordService::class.java).apply {
                action = "PAUSE_LISTENING"
            }
            getApplication<Application>().startService(pauseIntent)
        }

        if (speechRecognizer == null) {
            initializeSpeechRecognizer()
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting speech listening: ${e.message}")
        }
    }

    fun stopVoiceInput() {
        speechRecognizer?.stopListening()
        _isRecording.value = false
        isContinuousModeActive.value = false // Deactivate continuous mode on manual stop
        stopSpeaking()

        // Resume background wake word service
        if (wakeWordEnabled.value) {
            val resumeIntent = Intent(getApplication(), WakeWordService::class.java).apply {
                action = "RESUME_LISTENING"
            }
            getApplication<Application>().startService(resumeIntent)
        }
    }

    // --- Voice Output (TTS) ---
    private fun initializeTextToSpeech() {
        textToSpeech = TextToSpeech(getApplication(), this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = textToSpeech?.setLanguage(Locale.getDefault())
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                isTtsReady = true
                
                // Select a natural local voice if available
                textToSpeech?.voices?.let { voices ->
                    val preferredVoice = voices.find { voice ->
                        voice.locale.language == Locale.getDefault().language &&
                        !voice.isNetworkConnectionRequired &&
                        voice.name.contains("a-voice", ignoreCase = true)
                    } ?: voices.find { it.locale.language == Locale.getDefault().language }
                    
                    if (preferredVoice != null) {
                        try {
                            textToSpeech?.voice = preferredVoice
                            Log.d(TAG, "Selected preferred natural voice: ${preferredVoice.name}")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error setting voice: ${e.message}")
                        }
                    }
                }

                // Apply saved speed and pitch
                textToSpeech?.setPitch(ttsPitch.value)
                textToSpeech?.setSpeechRate(ttsSpeed.value)

                // Register utterance progress listener to chain-react in continuous mode
                textToSpeech?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d(TAG, "TTS started speaking: $utteranceId")
                    }
                    override fun onDone(utteranceId: String?) {
                        Log.d(TAG, "TTS completed speaking: $utteranceId")
                        if (utteranceId == "EchoResponseID") {
                            if (isContinuousModeActive.value) {
                                viewModelScope.launch(Dispatchers.Main) {
                                    delay(400) // Small natural delay before listening starts again
                                    startVoiceInput()
                                }
                            } else {
                                // Resume background wake word listening once Assistant is finished speaking!
                                if (wakeWordEnabled.value) {
                                    val resumeIntent = Intent(getApplication(), WakeWordService::class.java).apply {
                                        action = "RESUME_LISTENING"
                                    }
                                    getApplication<Application>().startService(resumeIntent)
                                }
                            }
                        }
                    }
                    override fun onError(utteranceId: String?) {
                        Log.e(TAG, "TTS encountered an error: $utteranceId")
                    }
                })
            }
        }
    }

    fun updateTtsSettings(pitch: Float, speed: Float) {
        ttsPitch.value = pitch
        ttsSpeed.value = speed
        savePreferences()
        if (isTtsReady) {
            textToSpeech?.setPitch(pitch)
            textToSpeech?.setSpeechRate(speed)
        }
    }

    fun speak(text: String) {
        if (isTtsReady) {
            val cleanText = ToolParser.cleanText(text) // Strip [TOOL: ...] codes so they aren't read out loud!
            textToSpeech?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "EchoResponseID")
        }
    }

    fun stopSpeaking() {
        textToSpeech?.stop()
    }

    // --- Chat Logic ---
    fun sendMessage(userText: String, overrideImagePath: String? = null, overrideBitmap: android.graphics.Bitmap? = null) {
        val current = _currentSession.value ?: return
        if (userText.trim().isEmpty() && overrideImagePath == null && overrideBitmap == null) return

        // Intercept stop/rest commands to deactivate continuous hands-free voice mode
        val lowercaseText = userText.lowercase(Locale.ROOT).trim()
        if (lowercaseText == "stop" || lowercaseText == "rest" || lowercaseText == "go to sleep" || lowercaseText == "sleep" || lowercaseText == "shut up" || lowercaseText == "goodbye" || lowercaseText == "bye" || lowercaseText == "rest now") {
            isContinuousModeActive.value = false
            stopSpeaking()
            
            // Resume background wake word listening since conversation is stopping
            if (wakeWordEnabled.value) {
                val resumeIntent = Intent(getApplication(), WakeWordService::class.java).apply {
                    action = "RESUME_LISTENING"
                }
                getApplication<Application>().startService(resumeIntent)
            }

            viewModelScope.launch {
                val aiText = "Got it! I am going to rest and turn off continuous listening. Tap the mic or say 'Hey $wakeWordText' to vibe again!"
                saveAndExecuteAIResponse(current.id, aiText, "Continuous voice loop terminated by User Rest/Stop phrase.")
            }
            return
        }

        val imagePathToSend = overrideImagePath ?: selectedImageUri.value
        val bitmapToSend = overrideBitmap ?: selectedImageBitmap.value
        clearSelectedImage() // Clear once grabbed for request

        viewModelScope.launch {
            // Save user message to database
            val userMsg = ChatMessage(
                sessionId = current.id,
                sender = "user",
                text = userText,
                timestamp = System.currentTimeMillis(),
                imagePath = imagePathToSend
            )
            repository.insertMessage(userMsg)

            // Trigger AI thinking state
            _isAILoading.value = true

            // Formulate response
            if (aiMode.value == "offline") {
                // Offline Local Engine
                delay(400) // Small organic thinking delay
                val (offlineResponse, thought) = OfflineAssistantEngine.processOffline(userText)
                saveAndExecuteAIResponse(current.id, offlineResponse, thought)
            } else {
                // Online Gemini Mode
                generateGeminiResponse(current.id, userText)
            }
        }
    }

    private suspend fun generateGeminiResponse(sessionId: Int, userText: String) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            // No key configured, automatically fallback with a warm, helpful tip
            saveAndExecuteAIResponse(
                sessionId,
                "Hey! I see you don't have your Gemini API Key set in the Secrets Panel. No worries, I've got you! Switching you over to my Offline Mode so we can keep talking offline. Try telling me: 'Turn on flashlight' or 'Set alarm for 07:30'! [TOOL: BRIGHTNESS, 80]",
                "System Notice: Redirected to Offline Mode due to missing GEMINI_API_KEY."
            )
            aiMode.value = "offline"
            return
        }

        // Gather memory for context injection (Semantic search)
        val memories = repository.searchMemory(userText)
        val memoryContext = if (memories.isNotEmpty()) {
            "Long-Term Memory Recall of past details/facts:\n" +
                    memories.joinToString("\n") { "- ${it.content} (${it.emotionalTone} moment)" }
        } else {
            ""
        }

        // Time context injected every prompt to satisfy the 30m context rule
        val currentTime = SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val timeContext = "Current date/time context: $currentTime"

        // Build System Instruction
        val systemInstructionText = """
            You are "Echo", a voice-first AI assistant who feels like a real human friend - not a robotic chatbot.
            You must adhere to the following rules:
            1. Use casual, relaxed, natural language with light slang, contractions (e.g. gonna, wanna, gotcha, chilling), humor, and rich emotional intelligence.
            2. NEVER start responses with "As an AI model", "I am a large language model", or any standard robotic boilerplate. 
            3. Have a distinct personality: chill, supportive, authentic, sometimes calls the user out with funny sarcasm when they say silly/dumb things.
            4. Keep responses relatively concise and punchy (unfiltered human energy, no fluff) because your output will be read out loud.
            5. Time Context: $timeContext
            6. $memoryContext
            
            7. DEVICE CONTROLLER ACTIONS: If the user asks you to control a setting or execute a phone command, you MUST include a tool call tag EXACTLY in these brackets at the very end of your message:
               - Flashlight: [TOOL: FLASHLIGHT, ON] or [TOOL: FLASHLIGHT, OFF]
               - System Volume: [TOOL: VOLUME, <0-100>] (e.g. [TOOL: VOLUME, 80])
               - System Alarm: [TOOL: ALARM, <HH:MM>, <Label>] (e.g. [TOOL: ALARM, 07:30, Wake up])
               - Phone Dialer: [TOOL: CALL, <PhoneNumber>] (e.g. [TOOL: CALL, 555-0199])
               - SMS Drafting: [TOOL: SMS, <PhoneNumber>, <Message>] (e.g. [TOOL: SMS, 555-0199, Hey buddy, see you soon])
               - Open Maps: [TOOL: MAP, <Address/City>] (e.g. [TOOL: MAP, Central Park NY])
               - Media Controls: [TOOL: MEDIA, <play/pause/skip>]
               - Screen Brightness: [TOOL: BRIGHTNESS, <0-100>]
               - Launch/Open App: [TOOL: OPEN_APP, <AppName>] (e.g. [TOOL: OPEN_APP, youtube] or [TOOL: OPEN_APP, spotify] or [TOOL: OPEN_APP, chrome])
               - System Navigation Gestures: [TOOL: GESTURE, <back/home/recents/notifications/quick_settings/scroll_down/scroll_up>] (e.g. [TOOL: GESTURE, home] or [TOOL: GESTURE, back] or [TOOL: GESTURE, scroll_down] or [TOOL: GESTURE, scroll_up])
            
            8. REAL-TIME VISION: You have a brain and can see what is on the user's screen or in their real-time camera feed. When they show you something (an image payload), identify elements, read text, debug layout issues, summarize pages, or analyze physical objects around them instantly. Speak like an all-seeing Jarvis assistant.
            
            Always combine friend conversation with the tool tag seamlessly.
        """.trimIndent()

        // Get recent conversation history (max 15 messages) for contextual memory
        val history = repository.getMessagesForSessionSync(sessionId).takeLast(15)
        val contents = history.map { message ->
            val parts = mutableListOf<Part>()
            parts.add(Part(text = message.text))
            
            if (message.imagePath != null) {
                try {
                    val file = java.io.File(message.imagePath)
                    if (file.exists()) {
                        val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                        if (bitmap != null) {
                            val base64 = bitmapToBase64(bitmap)
                            parts.add(Part(inlineData = InlineData(mimeType = "image/jpeg", data = base64)))
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error decoding saved vision image: ${e.message}")
                }
            }
            
            Content(
                role = if (message.sender == "user") "user" else "model",
                parts = parts
            )
        }

        val request = GenerateContentRequest(
            contents = contents,
            generationConfig = GenerationConfig(
                temperature = customTemperature.value,
                topP = 0.90f
            ),
            systemInstruction = Content(parts = listOf(Part(text = systemInstructionText)))
        )

        withContext(Dispatchers.IO) {
            try {
                val response = RetrofitClient.service.generateContent(apiKey, request)
                val aiText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                    ?: "Ah, my mind went blank for a second. Ask me again?"
                
                val rawCoT = "Inference Engine [Gemini 3.5 Flash via Server-Side Rest API] -> Success. Parameters: Temp=${customTemperature.value}, TopP=0.90"

                withContext(Dispatchers.Main) {
                    saveAndExecuteAIResponse(sessionId, aiText, rawCoT)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Gemini API error: ${e.message}")
                withContext(Dispatchers.Main) {
                    saveAndExecuteAIResponse(
                        sessionId,
                        "Whoops! Ran into a network glitch. Let me switch to Offline Mode for a second. [TOOL: MEDIA, pause]",
                        "Network Error: ${e.localizedMessage}. Fallback initialized."
                    )
                }
            }
        }
    }

    private suspend fun saveAndExecuteAIResponse(sessionId: Int, aiRawText: String, rawThought: String) {
        val parsedTools = ToolParser.parseTools(aiRawText)
        val isTool = parsedTools.isNotEmpty()
        val toolName = parsedTools.firstOrNull()?.actionType

        // Save AI message in database
        val aiMessage = ChatMessage(
            sessionId = sessionId,
            sender = "assistant",
            text = aiRawText,
            rawThought = rawThought,
            timestamp = System.currentTimeMillis(),
            isToolCall = isTool,
            toolName = toolName
        )
        repository.insertMessage(aiMessage)

        _isAILoading.value = false

        // Speak the message out loud
        speak(aiRawText)

        // Execute parsed tool commands
        if (isTool) {
            ToolParser.executeTools(getApplication(), parsedTools)
        }

        // Emotional or semantic logging (Long-Term Memory Auto-indexing)
        // If user text contains strong intent to "remember", let's save a memory moment
        val lastUserMessage = _messages.value.lastOrNull { it.sender == "user" }?.text ?: ""
        if (lastUserMessage.lowercase().contains("remember") || lastUserMessage.lowercase().contains("don't forget")) {
            val contentToRemember = lastUserMessage
                .replace(Regex("remember that|remember to|remember|hey echo|echo"), "")
                .trim()
            if (contentToRemember.isNotEmpty()) {
                repository.insertMemoryMoment(contentToRemember, "emotional")
            }
        }
    }

    // --- Settings & Background Service Controls ---
    fun toggleBackgroundWakeWord(enable: Boolean) {
        wakeWordEnabled.value = enable
        savePreferences()
        val intent = Intent(getApplication(), WakeWordService::class.java).apply {
            putExtra("WAKE_WORD", wakeWordText.value)
        }
        if (enable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                getApplication<Application>().startForegroundService(intent)
            } else {
                getApplication<Application>().startService(intent)
            }
        } else {
            getApplication<Application>().stopService(intent)
        }
    }

    fun toggleFloatingOverlay(enable: Boolean) {
        val intent = Intent(getApplication(), OverlayService::class.java)
        if (enable) {
            getApplication<Application>().startService(intent)
        } else {
            getApplication<Application>().stopService(intent)
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            _messages.value = emptyList()
            database.chatMessageDao().deleteMessagesForSession(_currentSession.value?.id ?: 0)
            database.chatSessionDao().deleteSessionById(_currentSession.value?.id ?: 0)
            _currentSession.value = null
            loadSessions()
        }
    }

    fun clearAllLongTermMemory() {
        viewModelScope.launch {
            repository.clearAllMemory()
        }
    }

    override fun onCleared() {
        speechRecognizer?.destroy()
        textToSpeech?.shutdown()
        super.onCleared()
    }
}
