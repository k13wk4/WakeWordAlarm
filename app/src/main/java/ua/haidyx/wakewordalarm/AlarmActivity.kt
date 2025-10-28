package ua.haidyx.wakewordalarm

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

class AlarmActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_alarm)

        val stopAlarmButton: MaterialButton = findViewById(R.id.stopAlarmButton)
        stopAlarmButton.setOnClickListener {
            AlarmPlayer.stop()
            finish() // Закрываем этот экран
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Эти флаги заставят экран появиться поверх экрана блокировки
        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
    }
}