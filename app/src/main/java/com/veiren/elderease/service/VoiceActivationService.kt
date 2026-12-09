package com.veiren.elderease.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.veiren.elderease.ElderEaseMainActivity
import com.veiren.elderease.R
import com.veiren.elderease.ai.rag.BilingualTextNormalizer
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.voice.VoiceCommand
import com.veiren.elderease.voice.VoiceCommandExecutor
import com.veiren.elderease.voice.VoiceCommandRouter
import com.veiren.elderease.voice.WakeWordDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceActivationService : Service() {

    companion object {
        private const val TAG = "VoiceActivationService"
        private const val FGS_CHANNEL_ID = "wake_word_fgs_channel"
        private const val FGS_NOTIFICATION_ID = 7901
        private const val TRIGGER_CHANNEL_ID = "wake_word_trigger_channel"
        private const val TRIGGER_NOTIFICATION_ID = 7902

        const val ACTION_START = "com.veiren.elderease.voice.ACTION_START"
        const val ACTION_STOP = "com.veiren.elderease.voice.ACTION_STOP"
        const val ACTION_PAUSE_FOR_FOREGROUND_MIC = "com.veiren.elderease.voice.ACTION_PAUSE_MIC"
        const val ACTION_RESUME_AFTER_FOREGROUND_MIC = "com.veiren.elderease.voice.ACTION_RESUME_MIC"

        const val EXTRA_WAKE_WORD_LISTEN = "extra_wake_word_listen"
        const val EXTRA_WAKE_WORD_COMMAND = "extra_wake_word_command"
        const val EXTRA_WAKE_WORD_TRIGGER_SOS = "extra_wake_word_trigger_sos"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        fun start(context: Context): Boolean {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Cannot start VoiceActivationService without RECORD_AUDIO permission")
                return false
            }
            val intent = Intent(context, VoiceActivationService::class.java).apply {
                action = ACTION_START
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.w(TAG, "Failed starting foreground VoiceActivationService", e)
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, VoiceActivationService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Failed stopping VoiceActivationService", e)
            }
        }

        fun pauseForForegroundMic(context: Context) {
            if (!isServiceRunning) return
            try {
                context.startService(
                    Intent(context, VoiceActivationService::class.java).apply {
                        action = ACTION_PAUSE_FOR_FOREGROUND_MIC
                    }
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to pause wake-word mic", e)
            }
        }

        fun resumeAfterForegroundMic(context: Context) {
            if (!isServiceRunning) return
            try {
                context.startService(
                    Intent(context, VoiceActivationService::class.java).apply {
                        action = ACTION_RESUME_AFTER_FOREGROUND_MIC
                    }
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to resume wake-word mic", e)
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var textToSpeechService: TextToSpeechService
    private lateinit var commandExecutor: VoiceCommandExecutor

    private var speechRecognizer: SpeechRecognizer? = null
    private var partialWakeLock: PowerManager.WakeLock? = null

    private var isPausedForForeground = false
    private var isListening = false
    private var isSpeakingFeedback = false
    private var consecutiveErrors = 0
    private var lastTriggerMs = 0L
    private var preferredLanguageTag = "auto"

    private val restartRunnable = Runnable {
        if (!isPausedForForeground && !isSpeakingFeedback && isServiceRunning) {
            startListeningCycle()
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        prefsRepository = UserPreferencesRepository(this)
        textToSpeechService = TextToSpeechService(this)
        commandExecutor = VoiceCommandExecutor(this)

        createNotificationChannels()
        startAsForeground()
        acquirePartialWakeLock()

        serviceScope.launch {
            val settings = prefsRepository.getSettingsSnapshot()
            preferredLanguageTag = settings.voiceLanguageTag
            textToSpeechService.setSpeechRate(settings.voiceSpeed)
            textToSpeechService.setPitch(settings.voicePitch)
        }

        initializeSpeechRecognizer()
        Log.i(TAG, "VoiceActivationService created and listening")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    prefsRepository.setWakeWordEnabled(false)
                }
                WakeWordWatchdogWorker.cancel(this)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_FOR_FOREGROUND_MIC -> {
                isPausedForForeground = true
                mainHandler.removeCallbacks(restartRunnable)
                stopListeningQuietly()
            }
            ACTION_RESUME_AFTER_FOREGROUND_MIC -> {
                isPausedForForeground = false
                scheduleRestart(600L)
            }
            else -> {
                isPausedForForeground = false
                scheduleRestart(250L)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAsForeground() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, ElderEaseMainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceActivationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, FGS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ElderEase Hands-Free Active")
            .setContentText("Say \"Hey Ease\" or \"Hello Ease\" anytime")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Turn Off", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(FGS_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(FGS_NOTIFICATION_ID, notification)
        }
    }

    private fun acquirePartialWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            partialWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ElderEase:WakeWordCPU").apply {
                setReferenceCounted(false)
                acquire(12 * 60 * 60 * 1000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to acquire partial wake lock", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive) {
                val screenLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "ElderEase:WakeScreen"
                )
                screenLock.acquire(6000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to wake screen briefly", e)
        }
    }

    private fun initializeSpeechRecognizer() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    Log.w(TAG, "SpeechRecognizer is unavailable on this device")
                    return@post
                }
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            isListening = true
                        }

                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            isListening = false
                        }

                        override fun onError(error: Int) {
                            isListening = false
                            consecutiveErrors += 1
                            if (isPausedForForeground || isSpeakingFeedback) return

                            val delay = when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 900L
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                                SpeechRecognizer.ERROR_AUDIO -> 2200L
                                else -> 1500L
                            }
                            if (consecutiveErrors >= 3) {
                                consecutiveErrors = 0
                                mainHandler.postDelayed({ initializeSpeechRecognizer() }, 1200L)
                            }
                            scheduleRestart(delay)
                        }

                        override fun onResults(results: Bundle?) {
                            isListening = false
                            consecutiveErrors = 0
                            val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                .orEmpty()

                            val match = candidates.firstNotNullOfOrNull { WakeWordDetector.detect(it) }
                            val now = System.currentTimeMillis()
                            if (match != null && (now - lastTriggerMs) > 2500L) {
                                lastTriggerMs = now
                                handleWakeWordTriggered(match.commandAfterWakeWord)
                                return
                            }

                            if (!isPausedForForeground && !isSpeakingFeedback) {
                                scheduleRestart(400L)
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            // Wait for full phrase in onResults so multi-word commands like
                            // "Hey Ease, open mo nga ang YouTube Music at mag play" aren't truncated.
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed initializing SpeechRecognizer", e)
            }
        }
    }

    private fun handleWakeWordTriggered(commandAfterWakeWord: String) {
        Log.i(TAG, "Wake word detected! Command='$commandAfterWakeWord'")
        wakeScreenBriefly()

        if (commandAfterWakeWord.isBlank()) {
            // User only said "Hey Ease" / "Hello Ease" -> open Voice Companion ready to listen
            launchMainWithWakeIntent(listenImmediately = true)
            return
        }

        val parsed = VoiceCommandRouter.parse(commandAfterWakeWord)
        when (parsed) {
            is VoiceCommand.AskAssistant -> {
                launchMainWithWakeIntent(listenImmediately = false, commandQuery = parsed.query)
            }
            VoiceCommand.TriggerEmergencySos -> {
                launchMainWithWakeIntent(listenImmediately = false, triggerSos = true)
            }
            else -> {
                val result = commandExecutor.execute(parsed)
                if (result.spokenFeedback.isNotBlank()) {
                    speakAndResume(result.spokenFeedback)
                } else {
                    scheduleRestart(1000L)
                }
            }
        }
    }

    private fun speakAndResume(text: String) {
        isSpeakingFeedback = true
        mainHandler.removeCallbacks(restartRunnable)
        stopListeningQuietly()
        textToSpeechService.speak(
            text = text,
            preferredLanguage = BilingualTextNormalizer.detectLanguage(text),
            onStart = {},
            onDone = {
                mainHandler.post {
                    isSpeakingFeedback = false
                    if (!isPausedForForeground && isServiceRunning) {
                        scheduleRestart(600L)
                    }
                }
            }
        )
    }

    private fun launchMainWithWakeIntent(
        listenImmediately: Boolean,
        commandQuery: String? = null,
        triggerSos: Boolean = false
    ) {
        isPausedForForeground = listenImmediately
        mainHandler.removeCallbacks(restartRunnable)
        stopListeningQuietly()

        val intent = Intent(this, ElderEaseMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_WAKE_WORD_LISTEN, listenImmediately)
            if (!commandQuery.isNullOrBlank()) {
                putExtra(EXTRA_WAKE_WORD_COMMAND, commandQuery)
            }
            if (triggerSos) {
                putExtra(EXTRA_WAKE_WORD_TRIGGER_SOS, true)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            TRIGGER_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertNotification = NotificationCompat.Builder(this, TRIGGER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("ElderEase Activated")
            .setContentText(
                when {
                    triggerSos -> "Opening Emergency SOS..."
                    !commandQuery.isNullOrBlank() -> "Answering: $commandQuery"
                    else -> "Listening for your command..."
                }
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(this).notify(TRIGGER_NOTIFICATION_ID, alertNotification)
            startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Direct activity launch fallback via notification", e)
        }

        if (!listenImmediately) {
            scheduleRestart(2500L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun startListeningCycle() {
        if (isListening || isPausedForForeground || isSpeakingFeedback) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            val localeTag = when (preferredLanguageTag) {
                "en-US", "fil-PH", "ceb-PH" -> preferredLanguageTag
                else -> Locale.getDefault().toLanguageTag()
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra("android.speech.extra.DICTATION_MODE", true)
            }
            speechRecognizer?.startListening(intent)
            isListening = true
        } catch (e: Exception) {
            isListening = false
            Log.w(TAG, "Error starting background speech cycle", e)
            scheduleRestart(2500L)
        }
    }

    private fun stopListeningQuietly() {
        mainHandler.post {
            try {
                if (isListening) {
                    speechRecognizer?.stopListening()
                }
            } catch (_: Exception) {
            } finally {
                isListening = false
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val fgsChannel = NotificationChannel(
                FGS_CHANNEL_ID,
                "Hands-Free Hey Ease Listener",
                NotificationManager.IMPORTANCE_LOW
            )
            val triggerChannel = NotificationChannel(
                TRIGGER_CHANNEL_ID,
                "Hey Ease Wake Triggers",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(false)
            }
            nm.createNotificationChannel(fgsChannel)
            nm.createNotificationChannel(triggerChannel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        textToSpeechService.shutdown()
        try {
            if (partialWakeLock?.isHeld == true) {
                partialWakeLock?.release()
            }
        } catch (_: Exception) {
        }
        serviceScope.cancel()
        Log.i(TAG, "VoiceActivationService destroyed")
    }
}
