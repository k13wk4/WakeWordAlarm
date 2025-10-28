package ua.haidyx.wakewordalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat

class WakeWordService : Service() {

    companion object {
        private const val TAG = "WakeWordService"
        private const val CHANNEL_ID = "WakeWordServiceChannel"
        private const val ALARM_CHANNEL_ID = "AlarmChannel"
        private const val NOTIFICATION_ID = 1
        private const val ALARM_NOTIFICATION_ID = 2
        private const val ACTION_STOP_ALARM = "STOP_ALARM"
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var alarmPlayer: AlarmPlayer
    private var isAlarmPlaying = false
    private var isListening = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        startForeground(NOTIFICATION_ID, buildServiceNotification())
        alarmPlayer = AlarmPlayer(this)

        setupSpeechRecognizer()
        startListening()
    }

    private fun createNotificationChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java)

        // Канал для фонового сервиса
        val serviceChannel = NotificationChannel(
            CHANNEL_ID,
            "Фоновое прослушивание",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Показывает что приложение слушает ключевую фразу"
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(serviceChannel)

        // Канал для будильника (высокий приоритет)
        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            "Будильник",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Уведомления при срабатывании будильника"
            setShowBadge(true)
            enableVibration(true)
            enableLights(true)
            setSound(
                null,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        notificationManager?.createNotificationChannel(alarmChannel)
    }

    private fun setupSpeechRecognizer() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Log.d(TAG, "Ready for speech")
                }

                override fun onBeginningOfSpeech() {
                    Log.d(TAG, "Speech started")
                }

                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    Log.d(TAG, "Speech ended")
                }

                override fun onError(error: Int) {
                    Log.e(TAG, "Recognition error: $error")
                    restartListening()
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    matches?.forEach { result ->
                        Log.d(TAG, "Recognition result: $result")
                        if (result.contains("черговий електрик", ignoreCase = true)) {
                            Log.i(TAG, "Wake word detected!")
                            playAlarmNotification(true)
                        }
                    }
                    restartListening()
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches =
                        partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    matches?.forEach { result ->
                        Log.d(TAG, "Partial result: $result")
                        if (result.contains("черговий електрик", ignoreCase = true)) {
                            Log.i(TAG, "Wake word detected (partial)!")
                            playAlarmNotification(true)
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        } else {
            Log.e(TAG, "Speech recognition not available")
            stopSelf()
        }
    }

    private fun startListening() {
        if (isListening) return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }

        speechRecognizer?.startListening(intent)
        isListening = true
        Log.d(TAG, "Started listening")
    }

    private fun restartListening() {
        isListening = false
        android.os.Handler(mainLooper).postDelayed({
            if (!isAlarmPlaying) {
                startListening()
            }
        }, 500)
    }

    private fun playAlarmNotification(play: Boolean) {
        if (play && !isAlarmPlaying) {
            speechRecognizer?.stopListening()
            isListening = false

            // Включаем экран и блокировку
            acquireWakeLock()

            val prefs = getSharedPreferences("ua.haidyx.wakewordalarm_preferences", MODE_PRIVATE)
            val audioUri = prefs.getString("audioUri", null)

            alarmPlayer.playAlarm(audioUri)

            isAlarmPlaying = true

            // Показываем уведомление будильника
            showAlarmNotification()
        } else if (!play && isAlarmPlaying) {
            alarmPlayer.stopAlarm()
            isAlarmPlaying = false
            releaseWakeLock()

            // Убираем уведомление будильника
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager?.cancel(ALARM_NOTIFICATION_ID)

            // Возвращаем обычное уведомление сервиса
            startForeground(NOTIFICATION_ID, buildServiceNotification())

            restartListening()
        }
    }

    private fun buildServiceNotification(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Wake Word Alarm")
            .setContentText("Прослушивание активировано")
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun showAlarmNotification() {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setContentTitle("🔔 БУДИЛЬНИК!")
            .setContentText("Обнаружена фраза \"Черговий Електрик\"")
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .addAction(0, "ОСТАНОВИТЬ", stopPendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager?.notify(ALARM_NOTIFICATION_ID, notification)
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
            "WakeWordAlarm::AlarmWakeLock"
        )
        wakeLock?.acquire(5 * 60 * 1000L) // 5 минут максимум
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                it.release()
            }
        }
        wakeLock = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALARM) {
            playAlarmNotification(false)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        speechRecognizer?.destroy()
        alarmPlayer.stopAlarm()
        releaseWakeLock()
    }
}
