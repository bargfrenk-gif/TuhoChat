
package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var phoneInput: EditText
    private lateinit var codeInput: EditText
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private var verificationId: String? = null

    private val logs = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            saveLog("CRASH", error)
            android.os.Process.killProcess(android.os.Process.myPid())
        }

        try {
            auth = FirebaseAuth.getInstance()
            buildScreen()
            saveMessage("Приложение запущено")
        } catch (e: Exception) {
            saveLog("ON CREATE", e)
            showError(e)
        }
    }

    private fun buildScreen() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.rgb(18, 24, 38))
        }

        val title = TextView(this).apply {
            text = "ТУХОЧАТ"
            textSize = 30f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        phoneInput = EditText(this).apply {
            hint = "Номер: +375XXXXXXXXX"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = 3
        }

        val sendButton = Button(this).apply {
            text = "Получить SMS-код"
            setOnClickListener { sendCode() }
        }

        codeInput = EditText(this).apply {
            hint = "Код из SMS"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = 2
        }

        val verifyButton = Button(this).apply {
            text = "Подтвердить код"
            setOnClickListener { verifyCode() }
        }

        status = TextView(this).apply {
            text = "Введите номер телефона"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        logView = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.YELLOW)
            setPadding(0, 16, 0, 16)
        }

        val copyButton = Button(this).apply {
            text = "Скопировать журнал ошибок"
            setOnClickListener {
                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE)
                        as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("TuhoChat log", logs.toString())
                )
                status.text = "Журнал скопирован"
            }
        }

        layout.addView(title)
        layout.addView(phoneInput)
        layout.addView(sendButton)
        layout.addView(codeInput)
        layout.addView(verifyButton)
        layout.addView(status)
        layout.addView(logView)
        layout.addView(copyButton)

        setContentView(ScrollView(this).apply {
            addView(layout)
        })
    }

    private fun saveMessage(message: String) {
        logs.append("\n").append(message)
        runOnUiThread {
            logView.text = logs.toString()
        }
    }

    private fun saveLog(label: String, error: Throwable) {
        val message = "\n$label: ${error.javaClass.name}\n" +
            "${error.localizedMessage}\n" +
            error.stackTraceToString()

        logs.append(message)

        try {
            openFileOutput("tuhochat_errors.txt", MODE_APPEND).use {
                it.write(message.toByteArray())
            }
        } catch (_: Exception) {
        }

        runOnUiThread {
            logView.text = logs.toString()
            status.text = "$label: ${error.localizedMessage}"
        }
    }

    private fun showError(error: Throwable) {
        status.text = "Ошибка: ${error.localizedMessage}"
    }

    private fun sendCode() {
        val phone = phoneInput.text.toString().trim()

        if (!phone.startsWith("+") || phone.length < 8) {
            status.text = "Введите номер в международном формате"
            return
        }

        status.text = "1/3: Подготовка Firebase..."
        saveMessage("Начат запрос SMS для номера $phone")

        try {
            val callbacks =
                object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                    override fun onVerificationCompleted(
                        credential: PhoneAuthCredential
                    ) {
                        saveMessage("Автоматическое подтверждение")
                        signIn(credential)
                    }

                    override fun onVerificationFailed(
                        e: FirebaseException
                    ) {
                        saveLog("FIREBASE VERIFICATION FAILED", e)
                    }

                    override fun onCodeSent(
                        id: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        verificationId = id
                        saveMessage("Firebase сообщил: код отправлен")
                        runOnUiThread {
                            status.text = "Код отправлен! Введите его ниже."
                        }
                    }

                    override fun onCodeAutoRetrievalTimeOut(id: String) {
                        verificationId = id
                        saveMessage("Время автоматического получения кода истекло")
                    }
                }

            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phone)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(callbacks)
                .build()

            status.text = "2/3: Отправляем запрос Firebase..."
            saveMessage("Вызов verifyPhoneNumber")

            PhoneAuthProvider.verifyPhoneNumber(options)

            saveMessage("Вызов verifyPhoneNumber завершён")

        } catch (e: Exception) {
            saveLog("VERIFY PHONE NUMBER EXCEPTION", e)
        }
    }

    private fun verifyCode() {
        val id = verificationId
        val code = codeInput.text.toString().trim()

        if (id == null || code.isEmpty()) {
            status.text = "Сначала запросите SMS-код"
            return
        }

        signIn(PhoneAuthProvider.getCredential(id, code))
    }

    private fun signIn(credential: PhoneAuthCredential) {
        try {
            auth.signInWithCredential(credential)
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        status.text = "Добро пожаловать в ТУХОЧАТ!"
                        saveMessage("Вход успешен")
                    } else {
                        val error = task.exception
                        if (error != null) {
                            saveLog("SIGN IN FAILED", error)
                        }
                    }
                }
        } catch (e: Exception) {
            saveLog("SIGN IN EXCEPTION", e)
        }
    }
}
