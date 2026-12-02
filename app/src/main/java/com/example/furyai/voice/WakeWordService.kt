package com.example.furyai.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.furyai.agent.AgentEngine
import com.example.furyai.agent.FuryPersona
import com.example.furyai.data.FuryPhase
import com.example.furyai.data.FuryPrefs
import com.example.furyai.data.FuryStateHolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class WakeWordService : Service() {

    companion object {
        const val ACTION_START = "com.example.furyai.START_FURY"
        const val ACTION_MANUAL_WAKE = "com.example.furyai.MANUAL_WAKE_FURY"
        const val ACTION_TEXT_COMMAND = "com.example.furyai.TEXT_COMMAND"
        const val ACTION_STOP = "com.example.furyai.STOP_FURY"
        const val EXTRA_COMMAND_TEXT = "command_text"
        const val EXTRA_CHAT_MESSAGE_ADDED = "chat_message_added"

        private const val TAG = "WakeWordService"
        private const val CHANNEL_ID = "furyai_voice_channel"
        private const val NOTIF_ID = 1001
        private const val STANDBY = "furyAi standing by, boss..."
    }

    /** What woke the loop: the wake word, the manual button, or a typed command. */
    private sealed interface Trigger {
        data object Wake : Trigger
        data class Text(val command: String) : Trigger
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs by lazy { FuryPrefs(this) }

    // Typed commands go through this queue so the loop is the only thing using the mic and agent.
    private val textQueue = Channel<String>(Channel.UNLIMITED)

    @Volatile
    private var listenJob: Job? = null
    private var capsuleJob: Job? = null
    private var runCapsule: RunCapsuleOverlay? = null
    private var agent: AgentEngine? = null
    private var edgeOrb: EdgeOrbOverlay? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var manualWakeRequested = false

    override fun onCreate() {
        super.onCreate()
        FuryStateHolder.initializeChatHistory(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification(STANDBY),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        )

        // The listening notification's Stop action ends everything, like disarming.
        if (intent?.action == ACTION_STOP) {
            stopFury()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_MANUAL_WAKE -> manualWakeRequested = true
            ACTION_TEXT_COMMAND -> intent?.getStringExtra(EXTRA_COMMAND_TEXT)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { command ->
                    if (intent?.getBooleanExtra(EXTRA_CHAT_MESSAGE_ADDED, false) != true) {
                        FuryStateHolder.addChatMessage(fromUser = true, text = command)
                    }
                    textQueue.trySend(command)
                }
        }

        // Start the loop on any action, so a sticky restart or a button tap works even if it was stopped.
        if (listenJob == null) {
            val engine = agent ?: AgentEngine(this, prefs).also { agent = it }
            FuryStateHolder.setArmed(true)
            edgeOrb = EdgeOrbOverlay(this) { manualWakeRequested = true }.also { it.show() }
            val capsule = RunCapsuleOverlay(this) { stopFury() }
            runCapsule = capsule
            capsuleJob = scope.launch {
                FuryStateHolder.state.collect { capsule.update(it) }
            }
            listenJob = scope.launch { runFuryLoop(engine) }
        }
        return START_STICKY
    }

    /** Returns null when the openWakeWord models are missing or unreadable. Never throws. */
    private fun createWakeDetector(): OpenWakeWordDetector? =
        OpenWakeWordDetector.create(applicationContext)

    private suspend fun runFuryLoop(engine: AgentEngine) {
        val wake = createWakeDetector()
        try {
            if (wake == null) {
                FuryStateHolder.setPhase(FuryPhase.ERROR)
                FuryStateHolder.addLog("ERROR", "Wake word offline", "Wake-word models missing; manual wake still works")
                engine.speak(
                    "Boss, I couldn't start the wake word. Use the Wake Fury button " +
                        "or a typed task instead."
                )
            }
            FuryStateHolder.setPhase(FuryPhase.LISTENING_WAKE)

            while (currentCoroutineContext().isActive) {
                val trigger = waitForTrigger(wake) ?: break
                when (trigger) {
                    Trigger.Wake -> handleWakeInteraction(engine)
                    is Trigger.Text -> {
                        FuryStateHolder.addLog("USER", "Task received")
                        runCommand(engine, trigger.command)
                    }
                }
                if (currentCoroutineContext().isActive) {
                    FuryStateHolder.setPhase(FuryPhase.LISTENING_WAKE)
                    updateNotification(STANDBY)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Wake loop stopped", e)
            FuryStateHolder.setArmed(false)
            FuryStateHolder.setPhase(FuryPhase.ERROR)
            FuryStateHolder.addLog("ERROR", "Listening stopped", e.javaClass.simpleName)
            updateNotification("furyAi stopped. Reopen the app to restart me, boss.")
        } finally {
            // Runs only after the audio loop has returned, so the detector is never used after close.
            listenJob = null
            wake?.close()
        }
    }

    /** Waits for the wake word, a manual wake, or a typed command. Returns null when cancelled. */
    private suspend fun waitForTrigger(wake: OpenWakeWordDetector?): Trigger? {
        if (wake == null) return waitWithoutWakeWord()
        return try {
            waitWithWakeWord(wake)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Keep manual wake and typed commands alive if AudioRecord cannot be opened.
            Log.e(TAG, "Wake audio failed (${e.javaClass.simpleName})", e)
            FuryStateHolder.addLog(
                "ERROR",
                "Wake word paused",
                "Mic busy (${e.javaClass.simpleName}); typed commands and Wake Fury still work"
            )
            waitWithoutWakeWord()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun waitWithWakeWord(wake: OpenWakeWordDetector): Trigger? = withContext(Dispatchers.IO) {
        val frameLength = OpenWakeWordDetector.FRAME_LENGTH
        val minBuf = AudioRecord.getMinBufferSize(
            OpenWakeWordDetector.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            OpenWakeWordDetector.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, frameLength * 2)
        )
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Microphone unavailable" }

        val pcm = ShortArray(frameLength)
        try {
            recorder.startRecording()
            while (isActive) {
                pollManualOrText()?.let { return@withContext it }
                val read = recorder.read(pcm, 0, frameLength)
                if (read == frameLength && wake.process(pcm)) return@withContext Trigger.Wake
            }
            null
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    private suspend fun waitWithoutWakeWord(): Trigger? {
        while (currentCoroutineContext().isActive) {
            pollManualOrText()?.let { return it }
            delay(100)
        }
        return null
    }

    private fun pollManualOrText(): Trigger? {
        if (manualWakeRequested) {
            manualWakeRequested = false
            return Trigger.Wake
        }
        return textQueue.tryReceive().getOrNull()?.let { Trigger.Text(it) }
    }

    private suspend fun handleWakeInteraction(engine: AgentEngine) {
        FuryStateHolder.addLog("WAKE", "Fury woke", "Wake word or manual wake")
        FuryStateHolder.setPhase(FuryPhase.AWAKE)
        wakeScreen()
        engine.speak(FuryPersona.WAKE_REPLY)

        updateListeningNotification()
        edgeOrb?.setListening(true)
        val command = listenOnce()
        edgeOrb?.setListening(false)
        if (command.isNullOrBlank()) {
            FuryStateHolder.addLog("ERROR", "Heard nothing")
            engine.speak("Sorry boss, I didn't catch that.")
            return
        }
        FuryStateHolder.addChatMessage(fromUser = true, text = command)
        FuryStateHolder.addLog("USER", "Voice request received")

        val ranTask = runCommand(engine, command)
        if (!ranTask || !prefs.followUpGratitudeWindow) return

        updateNotification("Listening for a thank you or follow-up...")
        val followUp = listenOnce()
        if (followUp.isNullOrBlank()) return
        FuryStateHolder.addChatMessage(fromUser = true, text = followUp)
        FuryStateHolder.addLog("USER", "Follow-up received")

        if (FuryPersona.isPureGratitude(followUp)) {
            engine.speak(FuryPersona.GRATITUDE_REPLY)
        } else {
            runCommand(engine, followUp)
        }
    }

    /** Runs an utterance through the agent; false means chat or gratitude, not a task. */
    private suspend fun runCommand(engine: AgentEngine, command: String): Boolean {
        FuryStateHolder.setCurrentGoal(command)
        updateNotification("Executing: $command")
        return try {
            engine.handleUtterance(command, confirmer(engine))
        } finally {
            FuryStateHolder.setCurrentGoal("")
        }
    }

    /**
     * One rule for every confirmation: silence or any "no" means cancel.
     * The spoken answer and the on-screen Allow/Deny card race; the first answer decides.
     */
    private fun confirmer(engine: AgentEngine): suspend (String) -> Boolean = { question ->
        FuryStateHolder.setPhase(FuryPhase.CONFIRMING)
        engine.speak(question)
        val cardAnswer = FuryStateHolder.pendingConfirmationAnswer()
        if (cardAnswer == null) {
            FuryPersona.isAffirmative(listenOnce())
        } else {
            coroutineScope {
                val voice = async { FuryPersona.isAffirmative(listenOnce()) }
                select {
                    voice.onAwait { it }
                    cardAnswer.onAwait { it }
                }
            }
        }
    }

    /** One speech-recognition turn. Frees the recognizer if the caller is cancelled. */
    private suspend fun listenOnce(): String? = suspendCancellableCoroutine { cont ->
        mainHandler.post {
            if (!cont.isActive) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                cont.resume(null)
                return@post
            }

            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            cont.invokeOnCancellation {
                mainHandler.post {
                    recognizer.cancel()
                    recognizer.destroy()
                }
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

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
            recognizer.startListening(intent)
        }
    }

    /** Wakes the screen for a few seconds so the orb and status can be seen. */
    @Suppress("DEPRECATION")
    private fun wakeScreen() {
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "furyai:wake"
        ).also { it.acquire(5_000L) }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "furyAi Voice Service",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Stops listening and cancels the active task, including its provider request. */
    private fun stopFury() {
        FuryStateHolder.answerConfirmation(false)
        listenJob?.cancel()
        stopSelf()
    }

    private fun buildNotification(status: String, listening: Boolean = false): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(if (listening) "Fury is listening" else "furyAi")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        builder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop listening",
            stopIntent
        )
        return builder.build()
    }

    private fun updateNotification(status: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(status))
    }

    /** Shown while a spoken command is being captured, with a Stop action. */
    private fun updateListeningNotification() {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification("Listening, boss...", listening = true))
    }

    override fun onDestroy() {
        // Cancel the loop only. The wake detector is freed in the loop's own finally block.
        listenJob?.cancel()
        FuryStateHolder.answerConfirmation(false)
        capsuleJob?.cancel()
        agent?.shutdown()
        edgeOrb?.hide()
        edgeOrb = null
        runCapsule?.hide()
        runCapsule = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        scope.cancel()
        FuryStateHolder.setArmed(false)
        super.onDestroy()
    }
}
