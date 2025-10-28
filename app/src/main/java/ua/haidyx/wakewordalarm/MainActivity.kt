package ua.haidyx.wakewordalarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {

    private val PREFS_NAME = "theme_prefs"
    private val KEY_THEME_MODE = "theme_mode"
    private val KEY_SERVICE_RUNNING = "service_running"
    private val KEY_LANGUAGE_NOTIFICATION_SHOWN = "language_notification_shown"

    private lateinit var switchListen: MaterialSwitch
    private lateinit var buttonChooseAudio: MaterialButton
    private lateinit var buttonDownloadLanguage: MaterialButton
    private lateinit var textSelectedAudio: TextView
    private var audioUri: String? = null

    private lateinit var requestPermissionLauncher: ActivityResultLauncher<String>
    private lateinit var ringtonePickerLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        applyThemeFromPrefs()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initializeViews()
        setupLaunchers()
        setupListeners()
        setupTheme()
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        checkOfflineLanguageAvailability()
    }

    private fun initializeViews() {
        switchListen = findViewById(R.id.switchListen)
        buttonChooseAudio = findViewById(R.id.buttonChooseAudio)
        buttonDownloadLanguage = findViewById(R.id.buttonDownloadLanguage)
        textSelectedAudio = findViewById(R.id.textSelectedAudio)

        switchListen.isChecked = false
        audioUri = getPreferences(MODE_PRIVATE).getString("audioUri", null)
        updateAudioText()
    }

    private fun setupLaunchers() {
        requestPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            if (isGranted) {
                checkAndStartService()
            } else {
                Toast.makeText(
                    this,
                    "Разрешения необходимы для работы приложения",
                    Toast.LENGTH_LONG
                ).show()
                switchListen.isChecked = false
            }
        }

        ringtonePickerLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == RESULT_OK && result.data != null) {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    result.data?.getParcelableExtra(
                        RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                        Uri::class.java
                    )
                } else {
                    @Suppress("DEPRECATION")
                    result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                }

                uri?.let {
                    audioUri = it.toString()
                    getPreferences(MODE_PRIVATE).edit {
                        putString("audioUri", audioUri)
                    }
                    updateAudioText()
                    Toast.makeText(this, "Мелодия выбрана", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setupListeners() {
        buttonChooseAudio.setOnClickListener {
            openRingtonePicker()
        }

        buttonDownloadLanguage.setOnClickListener {
            openLanguageDownloadSettings()
        }

        switchListen.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                requestAllPermissions()
            } else {
                stopListeningService()
            }
        }
    }

    private fun setupTheme() {
        val themeGroup = findViewById<RadioGroup>(R.id.themeRadioGroup)
        val currentMode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

        when (currentMode) {
            AppCompatDelegate.MODE_NIGHT_NO -> themeGroup.check(R.id.radioLight)
            AppCompatDelegate.MODE_NIGHT_YES -> themeGroup.check(R.id.radioDark)
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM -> themeGroup.check(R.id.radioSystem)
        }

        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.radioLight -> changeTheme(AppCompatDelegate.MODE_NIGHT_NO)
                R.id.radioDark -> changeTheme(AppCompatDelegate.MODE_NIGHT_YES)
                R.id.radioSystem -> changeTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
        }
    }

    private fun openRingtonePicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Выберите мелодию будильника")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)

            audioUri?.let {
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, it.toUri())
            }
        }
        ringtonePickerLauncher.launch(intent)
    }

    private fun openLanguageDownloadSettings() {
        try {
            val intent = Intent()
            intent.action = "com.android.settings.TTS_SETTINGS"
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)

            Toast.makeText(
                this,
                "Найдите 'Офлайн распознавание речи' и скачайте украинский язык",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            try {
                val intent =
                    packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
                if (intent != null) {
                    startActivity(intent)
                    Toast.makeText(
                        this,
                        "Откройте настройки → Голосовой ввод → Офлайн распознавание",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    openGeneralSettings()
                }
            } catch (e2: Exception) {
                openGeneralSettings()
            }
        }
    }

    private fun openGeneralSettings() {
        try {
            val intent = Intent(android.provider.Settings.ACTION_SETTINGS)
            startActivity(intent)
            Toast.makeText(
                this,
                "Откройте: Google → Голосовой ввод → Офлайн распознавание речи",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Не удалось открыть настройки. Откройте вручную: Настройки → Google → Голосовой ввод",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun checkOfflineLanguageAvailability() {
        val shownNotification =
            getPreferences(MODE_PRIVATE).getBoolean(KEY_LANGUAGE_NOTIFICATION_SHOWN, false)

        if (!shownNotification && !isOfflineLanguageAvailable()) {
            AlertDialog.Builder(this)
                .setTitle("Офлайн-распознавание")
                .setMessage("Для работы без интернета рекомендуется скачать украинский языковой пакет. Скачать сейчас?")
                .setPositiveButton("Скачать") { _, _ ->
                    openLanguageDownloadSettings()
                    getPreferences(MODE_PRIVATE).edit {
                        putBoolean(KEY_LANGUAGE_NOTIFICATION_SHOWN, true)
                    }
                }
                .setNegativeButton("Позже", null)
                .show()
        }
    }

    private fun isOfflineLanguageAvailable(): Boolean {
        return try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun requestAllPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        startListeningService()
    }

    private fun checkAndStartService() {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        if (hasAudioPermission && hasNotificationPermission) {
            startListeningService()
        } else {
            requestAllPermissions()
        }
    }

    private fun updateAudioText() {
        audioUri?.let { uri ->
            try {
                val ringtone = RingtoneManager.getRingtone(this, Uri.parse(uri))
                val title = ringtone?.getTitle(this) ?: "Выбрано"
                textSelectedAudio.text = "Мелодия: $title"
                return
            } catch (_: Exception) {
                // Fallback to default
            }
        }
        textSelectedAudio.text = "Системный звук будильника (по умолчанию)"
    }

    private fun applyThemeFromPrefs() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val mode = prefs.getInt(KEY_THEME_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun changeTheme(mode: Int) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit {
            putInt(KEY_THEME_MODE, mode)
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    private fun startListeningService() {
        val intent = Intent(this, WakeWordService::class.java)
        ContextCompat.startForegroundService(this, intent)
        getPreferences(MODE_PRIVATE).edit {
            putBoolean(KEY_SERVICE_RUNNING, true)
        }
        Toast.makeText(this, "Прослушивание включено", Toast.LENGTH_SHORT).show()
    }

    private fun stopListeningService() {
        val intent = Intent(this, WakeWordService::class.java)
        stopService(intent)
        getPreferences(MODE_PRIVATE).edit {
            putBoolean(KEY_SERVICE_RUNNING, false)
        }
        Toast.makeText(this, "Прослушивание выключено", Toast.LENGTH_SHORT).show()
    }
}
