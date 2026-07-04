package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import java.util.Locale

class WakeWordService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private var recognizerIntent: Intent? = null
    private var isListening = false
    private var wakeWord = "echo" // Default wake word, can be modified

    companion object {
        private const val TAG = "WakeWordService"
        private const val CHANNEL_ID = "WakeWordServiceChannel"
        private const val NOTIFICATION_ID = 101
        const val ACTION_WAKE_WORD_DETECTED = "com.example.echo.WAKE_WORD_DETECTED"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "WakeWordService created")
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Listening for 'Hey Echo'..."))
        initializeSpeechRecognizer()
    }

    private var isPaused = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand action: $action")

        val customWakeWord = intent?.getStringExtra("WAKE_WORD")
        if (!customWakeWord.isNullOrEmpty()) {
            wakeWord = customWakeWord.lowercase(Locale.ROOT).trim()
            Log.d(TAG, "Custom wake word updated to: $wakeWord")
            if (!isPaused) {
                updateNotification("Listening for '$wakeWord'...")
            }
        }

        when (action) {
            "PAUSE_LISTENING" -> {
                Log.d(TAG, "Pausing wake word listening...")
                isPaused = true
                stopListening()
                updateNotification("Hands-Free paused (Echo is active)")
            }
            "RESUME_LISTENING" -> {
                Log.d(TAG, "Resuming wake word listening...")
                isPaused = false
                updateNotification("Listening for '$wakeWord'...")
                if (!isListening) {
                    startListening()
                }
            }
            else -> {
                if (!isPaused && !isListening) {
                    startListening()
                }
            }
        }
        return START_STICKY
    }

    private fun initializeSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onError(error: Int) {
                    Log.e(TAG, "Speech recognizer error in background: $error")
                    // Restart listening after a small delay only if not paused
                    if (isListening && !isPaused) {
                        android.os.Handler(mainLooper).postDelayed({
                            if (isListening && !isPaused) startListening()
                        }, 1000)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (matches != null) {
                        for (text in matches) {
                            val cleanText = text.lowercase(Locale.ROOT)
                            Log.d(TAG, "Recognized in background: $cleanText")
                            if (cleanText.contains(wakeWord) || cleanText.contains("hey $wakeWord")) {
                                Log.i(TAG, "WAKE WORD DETECTED!")
                                notifyAppOfWakeWord()
                                break
                            }
                        }
                    }
                    // Restart listening for continuous service only if not paused
                    if (isListening && !isPaused) {
                        startListening()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
        } else {
            Log.e(TAG, "Speech recognizer not available on device")
            stopSelf()
        }
    }

    private fun startListening() {
        isListening = true
        try {
            speechRecognizer?.startListening(recognizerIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Error starting speech recognizer: ${e.message}")
        }
    }

    private fun stopListening() {
        isListening = false
        speechRecognizer?.stopListening()
    }

    private fun notifyAppOfWakeWord() {
        // BroadCast intent to trigger active speech recording in MainActivity
        val broadcastIntent = Intent(ACTION_WAKE_WORD_DETECTED).apply {
            setPackage(packageName)
        }
        sendBroadcast(broadcastIntent)

        // Also launch the MainActivity to bring the UI to foreground
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = "SUMMON"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivity(launchIntent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Echo Active Listening Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Echo AI Friend")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(text: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        stopListening()
        speechRecognizer?.destroy()
        Log.d(TAG, "WakeWordService destroyed")
        super.onDestroy()
    }
}
