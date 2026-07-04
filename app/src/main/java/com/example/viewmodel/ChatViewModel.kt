package com.example.viewmodel

import android.app.Application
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

    // Configuration Settings
    val wakeWordEnabled = MutableStateFlow(false)
    val wakeWordText = MutableStateFlow("echo")
    val aiMode = MutableStateFlow("online") // "online" (Gemini) vs "offline" (Local Engine)
    val customTemperature = MutableStateFlow(0.85f)
    val thinkingMode = MutableStateFlow(true) // Toggle Chain-of-Thought (CoT) accordion
    val isContinuousModeActive = MutableStateFlow(false)

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    companion object {
        private const val TAG = "ChatViewModel"
    }

    init {
        loadSessions()
        initializeSpeechRecognizer()
        initializeTextToSpeech()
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
                // Customize voice slightly to sound casual/friendly
                textToSpeech?.setPitch(1.05f)
                textToSpeech?.setSpeechRate(1.0f)

                // Register utterance progress listener to chain-react in continuous mode
                textToSpeech?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d(TAG, "TTS started speaking: $utteranceId")
                    }
                    override fun onDone(utteranceId: String?) {
                        Log.d(TAG, "TTS completed speaking: $utteranceId")
                        if (utteranceId == "EchoResponseID" && isContinuousModeActive.value) {
                            viewModelScope.launch(Dispatchers.Main) {
                                delay(350) // Small natural delay before listening starts again
                                startVoiceInput()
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
    fun sendMessage(userText: String) {
        val current = _currentSession.value ?: return
        if (userText.trim().isEmpty()) return

        // Intercept stop/rest commands to deactivate continuous hands-free voice mode
        val lowercaseText = userText.lowercase(Locale.ROOT).trim()
        if (lowercaseText == "stop" || lowercaseText == "rest" || lowercaseText == "go to sleep" || lowercaseText == "sleep" || lowercaseText == "shut up" || lowercaseText == "goodbye" || lowercaseText == "bye" || lowercaseText == "rest now") {
            isContinuousModeActive.value = false
            stopSpeaking()
            viewModelScope.launch {
                val aiText = "Got it! I am going to rest and turn off continuous listening. Tap the mic or shake your phone when you want to vibe again!"
                saveAndExecuteAIResponse(current.id, aiText, "Continuous voice loop terminated by User Rest/Stop phrase.")
            }
            return
        }

        viewModelScope.launch {
            // Save user message to database
            val userMsg = ChatMessage(
                sessionId = current.id,
                sender = "user",
                text = userText,
                timestamp = System.currentTimeMillis()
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
            
            Always combine friend conversation with the tool tag seamlessly.
        """.trimIndent()

        // Get recent conversation history (max 15 messages) for contextual memory
        val history = repository.getMessagesForSessionSync(sessionId).takeLast(15)
        val contents = history.map {
            Content(
                role = if (it.sender == "user") "user" else "model",
                parts = listOf(Part(text = it.text))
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
