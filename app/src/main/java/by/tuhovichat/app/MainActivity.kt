
package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var phoneInput: EditText
    private lateinit var codeInput: EditText
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var prefs: android.content.SharedPreferences

    private var verificationId: String? = null
    private var logs = StringBuilder()

    private fun saveLog(message: String) {
        val line = "${System.currentTimeMillis()}: $message"
        logs.append(line).append("\n")
        prefs.edit().putString("logs", logs.toString()).commit()
        runOnUiThread {
            logView.text = logs.toString()
            status.text = message
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("tuhochat_data", Context.MODE_PRIVATE)
        auth = FirebaseAuth.getInstance()

        logs = StringBuilder(
            prefs.getString("logs", "") ?: ""
        )

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val trace = android.util.Log.getStackTraceString(error)
                prefs.edit()
                    .putString("last_crash", trace)
                    .commit()
            } catch (_: Exception) {
            }

            previousHandler?.uncaughtException(thread, error)
        }

        createScreen()

        val savedCrash = prefs.getString("last_crash", null)
        if (!savedCrash.isNullOrEmpty()) {
            logs.append("\nПОСЛЕДНЯЯ ОШИБКА:\n")
                .append(savedCrash)
            prefs.edit().remove("last_crash").commit()
        }

        logView.text = logs.toString()

        phoneInput.setText(
            prefs.getString("phone", "") ?: ""
        )
    }

    private fun createScreen() {
        val scroll = ScrollView(this)
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(28, 35, 28, 35)
        layout.setBackgroundColor(Color.WHITE)

        scroll.addView(layout)
        setContentView(scroll)

        fun addText(text: String, size: Float) {
            val view = TextView(this)
            view.text = text
            view.textSize = size
            view.setTextColor(Color.BLACK)
            view.setPadding(0, 12, 0, 12)
            layout.addView(view)
        }

        fun addButton(text: String, action: () -> Unit) {
            val button = Button(this)
            button.text = text
            button.setOnClickListener { action() }
            layout.addView(button)
        }

        addText("ТУХОЧАТ", 28f)
        addText("Вход по номеру телефона", 18f)

        phoneInput = EditText(this)
        phoneInput.hint = "+375XXXXXXXXX"
        phoneInput.inputType = 3
        phoneInput.setSingleLine(true)
        layout.addView(phoneInput)

        phoneInput.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?, start: Int,
                    count: Int, after: Int
                ) {}

                override fun onTextChanged(
                    s: CharSequence?, start: Int,
                    before: Int, count: Int
                ) {
                    prefs.edit()
                        .putString("phone", s.toString())
                        .apply()
                }

                override fun afterTextChanged(
                    s: android.text.Editable?
                ) {}
            }
        )

        addButton("Получить SMS-код") {
            sendCode()
        }

        codeInput = EditText(this)
        codeInput.hint = "Введите SMS-код"
        codeInput.inputType = 2
        codeInput.setSingleLine(true)
        layout.addView(codeInput)

        addButton("Подтвердить код") {
            signIn()
        }

        status = TextView(this)
        status.text = "Введите номер телефона"
        status.textSize = 16f
        status.setTextColor(Color.BLACK)
        status.setPadding(0, 20, 0, 20)
        layout.addView(status)

        addText("Журнал диагностики", 18f)

        logView = TextView(this)
        logView.textSize = 12f
        logView.setTextColor(Color.DKGRAY)
        layout.addView(logView)

        addButton("Скопировать журнал ошибок") {
            val clipboard =
                getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newPlainText("TuhoChat logs", logs.toString())
            )
            Toast.makeText(
                this, "Журнал скопирован",
                Toast.LENGTH_SHORT
            ).show()
        }

        addButton("Очистить журнал") {
            logs.clear()
            prefs.edit()
                .remove("logs")
                .remove("last_crash")
                .apply()
            logView.text = ""
            status.text = "Журнал очищен"
        }
    }

    private fun sendCode() {
        val phone = phoneInput.text.toString().trim()

        if (phone.isEmpty() || !phone.startsWith("+")) {
            status.text = "Введите номер с кодом страны"
            return
        }

        prefs.edit().putString("phone", phone).apply()

        saveLog("Начат запрос SMS для номера $phone")
        status.text = "Отправляем запрос..."

        try {
            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phone)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(object :
                    PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                    override fun onVerificationCompleted(
                        credential: PhoneAuthCredential
                    ) {
                        saveLog("Автоматическое подтверждение телефона")
                        auth.signInWithCredential(credential)
                            .addOnCompleteListener { task ->
                                if (task.isSuccessful) {
                                    saveLog("Вход выполнен успешно")
                                } else {
                                    saveLog(
                                        "Ошибка входа: ${task.exception}"
                                    )
                                }
                            }
                    }

                    override fun onVerificationFailed(
                        e: FirebaseException
                    ) {
                        saveLog(
                            "FIREBASE ERROR: ${e.javaClass.name}: ${e.message}"
                        )
                    }

                    override fun onCodeSent(
                        id: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        verificationId = id
                        saveLog("SMS-код отправлен")
                        status.text = "Введите полученный код"
                    }

                    override fun onCodeAutoRetrievalTimeOut(id: String) {
                        verificationId = id
                        saveLog("Время автоматического получения кода истекло")
                    }
                })
                .build()

            saveLog("Вызов verifyPhoneNumber")
            PhoneAuthProvider.verifyPhoneNumber(options)
            saveLog("Вызов verifyPhoneNumber завершён")

        } catch (e: Exception) {
            saveLog("ОШИБКА ЗАПРОСА: ${e.javaClass.name}: ${e.message}")
        }
    }

    private fun signIn() {
        val id = verificationId

        if (id == null) {
            status.text = "Сначала запросите SMS-код"
            return
        }

        val code = codeInput.text.toString().trim()

        if (code.isEmpty()) {
            status.text = "Введите SMS-код"
            return
        }

        try {
            val credential =
                PhoneAuthProvider.getCredential(id, code)

            auth.signInWithCredential(credential)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        saveLog("ПОЛЬЗОВАТЕЛЬ УСПЕШНО ВОШЁЛ")
                        status.text = "Вы успешно вошли!"
                    } else {
                        saveLog(
                            "ОШИБКА ПОДТВЕРЖДЕНИЯ: ${task.exception}"
                        )
                    }
                }
        } catch (e: Exception) {
            saveLog("ОШИБКА КОДА: ${e.message}")
        }
    }
}
