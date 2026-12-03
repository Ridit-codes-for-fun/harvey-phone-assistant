package com.harvey.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.harvey.assistant.R
import com.harvey.assistant.actions.OfflineCommandRouter
import com.harvey.assistant.ai.GeminiClient
import com.harvey.assistant.speech.SpeechToText
import com.harvey.assistant.speech.TextToSpeechEngine
import com.harvey.assistant.ui.MainActivity
import com.harvey.assistant.wakeword.HarveyKwsEngine
import com.harvey.assistant.wakeword.WakeWordConfig
import com.harvey.assistant.wakeword.WakeWordEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The glue service: runs the wake-word engine continuously; on detection, pauses it, runs one
 * speech-recognition turn, routes the transcript through offline commands first and Gemini
 * second, speaks the result via TTS, then resumes wake-word listening.
 *
 * This matches the listening behaviour sequence in the project brief (§2) exactly.
 */
class HarveyForegroundService : Service() {

    private lateinit var kws: HarveyKwsEngine
    private lateinit var stt: SpeechToText
    private lateinit var tts: TextToSpeechEngine
    private lateinit var router: OfflineCommandRouter
    private val gemini by lazy { GeminiClient() }
    private val serviceScope = CoroutineScope(Dispatchers.Default)

    private var state = State.IDLE

    enum class State { IDLE, LISTENING_FOR_WAKE, CAPTURING_COMMAND, THINKING, SPEAKING }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        router = OfflineCommandRouter(this)
        stt = SpeechToText(this)
        tts = TextToSpeechEngine(this)
        kws = HarveyKwsEngine(this, WakeWordConfig())
        kws.onEvent = { event -> handleWakeWordEvent(event) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Listening for wake word…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (state == State.IDLE) {
            if (kws.initialize()) {
                state = State.LISTENING_FOR_WAKE
                kws.start()
            } else {
                updateNotification("Wake-word model missing — open Harvey to fix setup")
            }
        }
        return START_STICKY
    }

    private fun handleWakeWordEvent(event: WakeWordEvent) {
        when (event) {
            is WakeWordEvent.Detected -> onWakeWordDetected()
            is WakeWordEvent.Error -> updateNotification("Error: ${event.message}")
            WakeWordEvent.Listening -> updateNotification("Listening for wake word…")
            WakeWordEvent.Stopped -> {}
        }
    }

    private fun onWakeWordDetected() {
        state = State.CAPTURING_COMMAND
        kws.stop()
        updateNotification("Yes? Listening…")
        tts.speak("Yes?") {
            stt.listenOnce(
                onResult = { transcript -> handleCommand(transcript) },
                onError = { err ->
                    updateNotification("Didn't catch that")
                    resumeWakeWordListening()
                },
            )
        }
    }

    private fun handleCommand(transcript: String) {
        state = State.THINKING
        updateNotification("Thinking: \"$transcript\"")

        when (val outcome = router.route(transcript)) {
            is OfflineCommandRouter.Outcome.Handled -> speakThenResume(outcome.spokenReply)
            OfflineCommandRouter.Outcome.NotHandled -> {
                serviceScope.launch {
                    val result = gemini.ask(transcript)
                    val reply = when (result) {
                        is GeminiClient.Result.Success -> result.text
                        is GeminiClient.Result.Error -> result.message
                    }
                    speakThenResume(reply)
                }
            }
        }
    }

    private fun speakThenResume(text: String) {
        state = State.SPEAKING
        updateNotification(text.take(80))
        tts.speak(text, onDone = { resumeWakeWordListening() }, onError = { resumeWakeWordListening() })
    }

    private fun resumeWakeWordListening() {
        state = State.LISTENING_FOR_WAKE
        kws.start()
        updateNotification("Listening for wake word…")
    }

    override fun onDestroy() {
        kws.release()
        stt.destroy()
        tts.shutdown()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Harvey listening status", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Harvey")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_harvey_notification)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL_ID = "harvey_listening"
        private const val NOTIFICATION_ID = 42
    }
}
