
package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseApp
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
    private lateinit var sendButton: Button

    private val handler = Handler(Looper.getMainLooper())
    private var verificationId: String? = null
    private var requestInProgress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            FirebaseApp.initializeApp(this)
            auth = FirebaseAuth.getInstance()
            showLoginScreen()
        } catch (e: Exception) {
            showFatalError("Ошибка Firebase: ${e.message}")
        }
    }

    private fun showLoginScreen() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(18, 24, 38))
        }

        val title = TextView(this).apply {
            text = "ТУХОЧАТ"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        phoneInput = EditText(this).apply {
            hint = "Номер: +375XXXXXXXXX"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = 3
        }

        sendButton = Button(this).apply {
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

        layout.addView(title)
        layout.addView(phoneInput)
        layout.addView(sendButton)
        layout.addView(codeInput)
        layout.addView(verifyButton)
        layout.addView(status)

        setContentView(layout)
    }

    private fun sendCode() {
        val phone = phoneInput.text.toString().trim()

        if (!phone.startsWith("+") || phone.length < 8) {
            status.text = "Введите номер в международном формате"
            return
        }

        if (requestInProgress) return

        requestInProgress = true
        sendButton.isEnabled = false
        status.text = "1/3: Подготовка Firebase..."

        handler.postDelayed({
            if (requestInProgress) {
                requestInProgress = false
                sendButton.isEnabled = true
                status.text =
                    "Тайм-аут: Firebase не ответил за 30 секунд. Проверьте сеть и Google Play Services."
            }
        }, 30000)

        try {
            status.text = "2/3: Отправляем запрос Firebase..."

            val callbacks =
                object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                    override fun onVerificationCompleted(
                        credential: PhoneAuthCredential
                    ) {
                        requestInProgress = false
                        handler.removeCallbacksAndMessages(null)
                        signIn(credential)
                    }

                    override fun onVerificationFailed(e: FirebaseException) {
                        requestInProgress = false
                        handler.removeCallbacksAndMessages(null)

                        runOnUiThread {
                            sendButton.isEnabled = true
                            status.text =
                                "ОШИБКА Firebase: ${e.javaClass.simpleName}\n${e.localizedMessage}"
                        }

                        Log.e("TUHOCHAT_AUTH", "Phone verification failed", e)
                    }

                    override fun onCodeSent(
                        id: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        requestInProgress = false
                        handler.removeCallbacksAndMessages(null)

                        runOnUiThread {
                            verificationId = id
                            sendButton.isEnabled = true
                            status.text = "3/3: Код отправлен! Проверьте SMS."
                        }
                    }

                    override fun onCodeAutoRetrievalTimeOut(id: String) {
                        requestInProgress = false
                        sendButton.isEnabled = true
                        status.text =
                            "Время автоматической проверки истекло. Если SMS пришло, введите код."
                    }
                }

            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phone)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(callbacks)
                .build()

            PhoneAuthProvider.verifyPhoneNumber(options)

        } catch (e: Exception) {
            requestInProgress = false
            handler.removeCallbacksAndMessages(null)
            sendButton.isEnabled = true
            status.text = "ИСКЛЮЧЕНИЕ: ${e.javaClass.simpleName}\n${e.message}"
            Log.e("TUHOCHAT_AUTH", "Request exception", e)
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
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    status.text = "Добро пожаловать в ТУХОЧАТ!"
                } else {
                    status.text =
                        "Ошибка входа: ${task.exception?.localizedMessage}"
                }
            }
    }

    private fun showFatalError(message: String) {
        val view = TextView(this).apply {
            text = message
            textSize = 18f
            setTextColor(Color.RED)
            setPadding(30, 30, 30, 30)
        }
        setContentView(view)
    }
}
