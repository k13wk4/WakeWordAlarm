package ua.haidyx.wakewordalarm

import android.content.Context
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.util.Log

class AlarmPlayer(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null

    fun playAlarm(audioUri: String?) {
        stopAlarm()

        try {
            if (audioUri != null) {
                // Воспроизводим выбранный пользователем файл
                mediaPlayer = MediaPlayer.create(context, Uri.parse(audioUri))
            } else {
                // Используем стандартный системный звук будильника
                val defaultAlarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                mediaPlayer = MediaPlayer.create(context, defaultAlarmUri)
            }

            mediaPlayer?.let { player ->
                player.isLooping = true
                player.setOnCompletionListener { stopAlarm() }
                player.start()
                Log.i("AlarmPlayer", "Alarm started")
            } ?: run {
                Log.e("AlarmPlayer", "MediaPlayer.create returned null")
            }
        } catch (e: Exception) {
            Log.e("AlarmPlayer", "Error playing alarm: ${e.message}")
        }
    }

    fun stopAlarm() {
        mediaPlayer?.let { player ->
            if (player.isPlaying) {
                player.stop()
            }
            player.release()
            mediaPlayer = null
            Log.i("AlarmPlayer", "Alarm stopped")
        }
    }
}
