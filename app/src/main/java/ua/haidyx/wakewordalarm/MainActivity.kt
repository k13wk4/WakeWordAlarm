@file:OptIn(ExperimentalMaterial3Api::class) // Разрешает использование экспериментальных API Material 3

package ua.haidyx.wakewordalarm

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private val PREFS_NAME = "app_prefs"
    private val WAKE_WORD_KEY = "wake_word_phrase"
    private val DEFAULT_WAKE_WORD = "черговий електрик"
    private val RINGTONE_URI_KEY = "ringtone_uri"

    // Запрос разрешения на запись аудио
    private val requestAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                toggleService(true)
            } else {
                Toast.makeText(this, "Разрешение на запись аудио необходимо для работы", Toast.LENGTH_LONG).show()
            }
        }

    // Запрос разрешения на показ уведомлений (для Android 13+)
    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (!isGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(this, "Разрешение на уведомления нужно для отображения статуса в фоне", Toast.LENGTH_LONG).show()
            }
            // После запроса уведомлений, в любом случае проверяем аудио
            checkAudioPermission()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                MainScreen(
                    onToggleService = { shouldStart, wakeWord ->
                        val sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        sharedPreferences.edit().putString(WAKE_WORD_KEY, wakeWord).apply()

                        if (shouldStart) {
                            checkPermissionsAndStart()
                        } else {
                            toggleService(false)
                        }
                    }
                )
            }
        }
    }

    private fun checkPermissionsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            checkAudioPermission()
        }
    }

    private fun checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            toggleService(true)
        } else {
            requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun toggleService(start: Boolean) {
        Intent(this, WakeWordService::class.java).also { intent ->
            if (start) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                stopService(intent)
            }
        }
    }

    @Composable
    fun MainScreen(onToggleService: (Boolean, String) -> Unit) {
        val context = LocalContext.current
        val sharedPreferences = remember { context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

        var wakeWord by remember {
            mutableStateOf(sharedPreferences.getString(WAKE_WORD_KEY, DEFAULT_WAKE_WORD) ?: DEFAULT_WAKE_WORD)
        }
        var isServiceEnabled by remember { mutableStateOf(false) }

        // --- ЛОГИКА ДЛЯ ВЫБОРА МЕЛОДИИ ---

        var selectedRingtoneName by remember { mutableStateOf("Загрузка...") }

        fun getRingtoneName(context: Context, uri: Uri?): String {
            if (uri == null) return "По умолчанию"
            return try {
                RingtoneManager.getRingtone(context, uri).getTitle(context)
            } catch (e: Exception) {
                "Неизвестная мелодия"
            }
        }

        LaunchedEffect(Unit) {
            val savedUriString = sharedPreferences.getString(RINGTONE_URI_KEY, null)
            val uri = savedUriString?.let { Uri.parse(it) }
            selectedRingtoneName = getRingtoneName(context, uri)
        }

        val ringtonePickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (uri != null) {
                    sharedPreferences.edit().putString(RINGTONE_URI_KEY, uri.toString()).apply()
                    selectedRingtoneName = getRingtoneName(context, uri)
                }
            }
        }

        val ringtonePickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)

        // --- КОНЕЦ ЛОГИКИ ДЛЯ ВЫБОРА МЕЛОДИИ ---

        Scaffold(
            topBar = {
                TopAppBar(title = { Text("Wake Word Alarm") })
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Включить прослушивание", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = isServiceEnabled,
                        onCheckedChange = { isChecked ->
                            if (isChecked && wakeWord.isBlank()) {
                                Toast.makeText(context, "Фраза не может быть пустой", Toast.LENGTH_SHORT).show()
                                return@Switch
                            }
                            isServiceEnabled = isChecked
                            onToggleService(isChecked, wakeWord)
                        }
                    )
                }

                OutlinedTextField(
                    value = wakeWord,
                    onValueChange = { wakeWord = it },
                    label = { Text("Фраза для пробуждения") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(onClick = {
                        ringtonePickerLauncher.launch(ringtonePickerIntent)
                    }) {
                        Text("Выбрать мелодию")
                    }
                    Text(
                        text = "Текущая: $selectedRingtoneName",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.End,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }
            }
        }
    }
}