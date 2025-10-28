package ua.haidyx.wakewordalarm

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri

object AlarmPlayer {

    private var ringtone: Ringtone? = null
    private const val PREFS_NAME = "app_prefs"
    private const val RINGTONE_URI_KEY = "ringtone_uri"

    fun play(context: Context) {
        if (ringtone?.isPlaying == true) {
            return
        }

        // Получаем SharedPreferences
        val sharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // Достаем сохраненный Uri мелодии
        val savedUriString = sharedPreferences.getString(RINGTONE_URI_KEY, null)

        val ringtoneUri: Uri = if (savedUriString != null) {
            // Если пользователь что-то выбрал, используем его выбор
            Uri.parse(savedUriString)
        } else {
            // Иначе, используем мелодию будильника по умолчанию
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        }

        ringtone = RingtoneManager.getRingtone(context, ringtoneUri)
        ringtone?.play()
    }

    fun stop() {
        ringtone?.stop()
        ringtone = null
    }
}