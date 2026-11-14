package com.example.furyai.voice

import ai.picovoice.porcupine.Porcupine
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.furyai.agent.AgentEngine
import com.example.furyai.agent.FuryPersona
import kotlinx.coroutines.*
import kotlin.coroutines.resume

class WakeWordService : Service() {

    companion object {
        const val ACTION_START = "com.example.furyai.START_FURY"
        const val ACTION_MANUAL_WAKE = "com.example.furyai.MANUAL_WAKE_FURY"

        const val EXTRA_PORCUPINE_KEY = "porcupine_key"
        const val EXTRA_GEMINI_KEY = "gemini_key"
        const val FURY_PPN_ASSET = "fury_android.ppn"

        private const val CHANNEL_ID = "furyai_voice_channel"
        private const val NOTIF_ID = 1001
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var listenJob: Job? = null
    private var porcupine: Porcupine? = null
    private var agent: AgentEngine? = null

    @Volatile
    private var manualWakeRequested = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification("furyAi standing by, boss..."),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        )

        if (intent?.action == ACTION_MANUAL_WAKE) {
            manualWakeRequested = true
            return START_STICKY
        }

        val porcupineKey = intent?.getStringExtra(EXTRA_PORCUPINE_KEY).orEmpty()
        val geminiKey = intent?.getStringExtra(EXTRA_GEMINI_KEY).orEmpty()

        if (agent == null) {
            agent = AgentEngine(this, geminiKey)
        }

        if (listenJob == null) {
            listenJob = scope.launch {
                runFuryLoop(porcupineKey)
            }
        }
        return START_STICKY
    }

    private fun hasFuryAsset(): Boolean = try {
        assets.open(FURY_PPN_ASSET).use { true }
    } catch (_: Exception) {
        false
    }

    @SuppressLint("MissingPermission")
    private suspend fun runFuryLoop(porcupineKey: String) {
        val currentAgent = agent ?: return

        if (porcupineKey.isNotBlank() && hasFuryAsset()) {
            porcupine = Porcupine.Builder()
                .setAccessKey(porcupineKey)
                .setKeywordPath(FURY_PPN_ASSET)
                .setSensitivity(0.65f)
                .build(applicationContext)
        } else {
            currentAgent.speak(
                "Boss, add fury_android.ppn and your Picovoice key for hands-free wake, or tap Wake Fury Now."
            )
        }

        while (currentCoroutineContext().isActive) {
            val engine = porcupine
            if (engine != null) {
                val frameLength = engine.frameLength
                val sampleRate = engine.sampleRate
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )

                val recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf, frameLength * 2)
                )
                val pcmBuffer = ShortArray(frameLength)
                recorder.startRecording()

                var woke = false
                while (currentCoroutineContext().isActive && !woke) {
                    if (manualWakeRequested) {
                        manualWakeRequested = false
                        woke = true
                        break
                    }
                    val read = recorder.read(pcmBuffer, 0, frameLength)
                    if (read == frameLength && engine.process(pcmBuffer) >= 0) {
                        woke = true
                    }
                }

                recorder.stop()
                recorder.release()

                if (!woke) break
            } else {
                while (currentCoroutineContext().isActive && !manualWakeRequested) {
                    delay(150)
                }
                if (!currentCoroutineContext().isActive) break
                manualWakeRequested = false
            }

            handleWakeInteraction(currentAgent)
            updateNotification("furyAi standing by, boss...")
        }
    }

    private suspend fun handleWakeInteraction(currentAgent: AgentEngine) {
        updateNotification("Fury awake — listening, sir...")
        currentAgent.speak(FuryPersona.WAKE_REPLY)

        val command = listenOneUtterance()
        if (command.isNullOrBlank()) {
            currentAgent.speak("Sorry boss, I didn't catch that.")
            return
        }

        updateNotification("Executing: $command")
        val ranTask = currentAgent.handleUtterance(
            utterance = command,
            askUserConfirmation = { question ->
                currentAgent.speak(question)
                val reply = listenOneUtterance()?.lowercase().orEmpty()
                reply.contains("yes") ||
                    reply.contains("yeah") ||
                    reply.contains("sure") ||
                    reply.contains("confirm") ||
                    reply.contains("go ahead") ||
                    reply.contains("do it")
            }
        )

        if (ranTask) {
            updateNotification("Listening for thanks or follow-up...")
            val followUp = listenOneUtterance()
            if (!followUp.isNullOrBlank()) {
                if (FuryPersona.isPureGratitude(followUp)) {
                    currentAgent.speak(FuryPersona.GRATITUDE_REPLY)
                } else {
                    currentAgent.handleUtterance(
                        utterance = followUp,
                        askUserConfirmation = { question ->
                            currentAgent.speak(question)
                            val reply = listenOneUtterance()?.lowercase().orEmpty()
                            reply.contains("yes") || reply.contains("go ahead") || reply.contains("do it")
                        }
                    )
                }
            }
        }
    }

    private suspend fun listenOneUtterance(): String? = suspendCancellableCoroutine { cont ->
        Handler(Looper.getMainLooper()).post {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    recognizer.destroy()
                    if (cont.isActive) cont.resume(text)
                }

                override fun onError(error: Int) {
                    recognizer.destroy()
                    if (cont.isActive) cont.resume(null)
                }

                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            recognizer.startListening(intent)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "furyAi Voice Service",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(status: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("furyAi")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

    private fun updateNotification(status: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(status))
    }

    override fun onDestroy() {
        listenJob?.cancel()
        porcupine?.delete()
        agent?.shutdown()
        scope.cancel()
        super.onDestroy()
    }
}
