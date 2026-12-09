package com.example.fivetap

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val info = TextView(this).apply {
            textSize = 16f
            text = """
                1) Aşağıdakı düyməyə basın.
                2) "Yüklənmiş tətbiqlər" bölməsində "FiveTap (5 barmaq)" xidmətini aktiv edin.
                3) Ekranda 1-5 nömrəli dairələr çıxacaq — onları istədiyiniz yerə sürüşdürün.
                4) Yuxarıdakı "BAŞLA" düyməsinə basın. Dayandırmaq üçün "DAYAN".
            """.trimIndent()
        }

        val btn = Button(this).apply {
            text = "Əlçatanlıq ayarlarını aç"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(info)
        layout.addView(btn)
        setContentView(layout)
    }
}
