package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 48, 28, 28)
            setBackgroundColor(0xFFF4F1EA.toInt())
        }

        val title = TextView(this).apply {
            text = "ТУХОЧАТ"
            textSize = 32f
            setTextColor(0xFF24352B.toInt())
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        page.addView(title, matchWidthWrap())

        val subtitle = TextView(this).apply {
            text = "Твой чат — всегда под рукой"
            textSize = 16f
            setTextColor(0xFF53645A.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 32)
        }
        page.addView(subtitle, matchWidthWrap())

        val phone = EditText(this).apply {
            hint = "Номер телефона"
            textSize = 16f
            inputType = 3
            setSingleLine(true)
        }
        page.addView(phone, matchWidthWrap())

        val enter = Button(this).apply {
            text = "Продолжить"
            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "Регистрация и онлайн-чат пока не подключены",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        val buttonParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 18 }
        page.addView(enter, buttonParams)

        val note = TextView(this).apply {
            text = "Пока это стартовый экран приложения. Для настоящей переписки нужно подключить сервер и регистрацию."
            textSize = 13f
            setTextColor(0xFF6C756F.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 0)
        }
        page.addView(note, matchWidthWrap())

        setContentView(page)
    }

    private fun matchWidthWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )
}
