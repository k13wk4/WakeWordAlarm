package ua.haidyx.wakewordalarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat

class WakeWordService : Service() {

    private lateinit var speechRecognizer: SpeechRecognizer
    private var isListening = false
    private lateinit var wakeWord: String
    private val WAKE_WORD_KEY = "wake_word_phrase"
    private val DEFAULT_WAKE_WORD = "черговий електрик"
    private val PREFS_NAME = "app_prefs"
    private val CHANNEL_ID = "WakeWordServiceChannel"
    private val NOTIFICATION_ID = 1
    private val ACTION_STOP_SERVICE = "STOP_SERVICE"

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { isListening = true }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { isListening = false }

        override fun onError(error: Int) {
            // Логируем ошибку, чтобы понимать, что происходит
            Log.e("WakeWordService", "SpeechRecognizer onError: $error")
            if (error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && error != SpeechRecognizer.ERROR_CLIENT) {
                restartListening()
            } else {
                // При критичных ошибках останавливаем сервис
                stopSelf()
            }
        }

        override fun onResults(results: Bundle?) {
            val spokenText = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.get(0) ?: ""
            if (spokenText.contains(wakeWord, ignoreCase = true)) {
                AlarmPlayer.play(this@WakeWordService)
                val intent = Intent(this@WakeWordService, AlarmActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            restartListening()
        }

        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SERVICE) {
            stopSelf()
            return START_NOT_STICKY
        }

        // ДОПОЛНИТЕЛЬНАЯ ЗАЩИТА: Проверяем, доступен ли вообще распознаватель речи
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Сервис распознавания речи недоступен на этом устройстве", Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }

        val sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        wakeWord = sharedPreferences.getString(WAKE_WORD_KEY, DEFAULT_WAKE_WORD) ?: DEFAULT_WAKE_WORD

        createNotificationChannel()

        // ГЛАВНОЕ ИСПРАВЛЕНИЕ: Добавляем тип сервиса в вызов startForeground
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, createNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, createNotification())
        }

        setupSpeechRecognizer()
        startListening()

        return START_STICKY
    }

    private fun setupSpeechRecognizer() {
        if (!::speechRecognizer.isInitialized) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer.setRecognitionListener(recognitionListener)
        }
    }

    private fun startListening() {
        // Проверяем, не слушает ли он уже
        if (isListening) return

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechRecognizer.startListening(recognizerIntent)
    }

    private fun restartListening() {
        // Безопасно перезапускаем прослушивание
        speechRecognizer.cancel() // Используем cancel() для более надежной остановки
        startListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::speechRecognizer.isInitialized) {
            speechRecognizer.destroy()
        }
        isListening = false
        AlarmPlayer.stop()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Wake Word Service Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): android.app.Notification {
        val stopSelfIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val pStopSelf = PendingIntent.getService(this, 0, stopSelfIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Прослушивание активно")
            .setContentText("Ожидаю фразу: \"$wakeWord\"")
            .setSmallIcon(R.drawable.ic_hearing)
            .addAction(R.drawable.ic_stop, "Стоп", pStopSelf)
            .build()
    }
}