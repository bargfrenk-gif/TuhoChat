
package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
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
    private lateinit var sendButton: Button

    private var verificationId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            auth = FirebaseAuth.getInstance()
            showLoginScreen()
        } catch (e: Exception) {
            showFatalError("Ошибка запуска Firebase: ${e.message}")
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

        val subtitle = TextView(this).apply {
            text = "Вход по номеру телефона"
            textSize = 18f
            setTextColor(Color.LTGRAY)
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
            setOnClickListener {
                sendCode()
            }
        }

        codeInput = EditText(this).apply {
            hint = "Код из SMS"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = 2
        }

        val verifyButton = Button(this).apply {
            text = "Подтвердить код"
            setOnClickListener {
                verifyCode()
            }
        }

        status = TextView(this).apply {
            text = "Введите номер телефона"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(subtitle)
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

        sendButton.isEnabled = false
        status.text = "Подключаемся к Firebase..."

        try {
            val callbacks =
                object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                    override fun onVerificationCompleted(
                        credential: PhoneAuthCredential
                    ) {
                        signIn(credential)
                    }

                    override fun onVerificationFailed(
                        e: FirebaseException
                    ) {
                        runOnUiThread {
                            sendButton.isEnabled = true
                            status.text = "Ошибка Firebase: ${e.localizedMessage}"
                        }
                    }

                    override fun onCodeSent(
                        id: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        runOnUiThread {
                            verificationId = id
                            sendButton.isEnabled = true
                            status.text = "Код отправлен! Проверьте SMS."
                        }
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
            sendButton.isEnabled = true
            status.text = "Ошибка запуска: ${e.localizedMessage}"
        }
    }

    private fun verifyCode() {
        val id = verificationId
        val code = codeInput.text.toString().trim()

        if (id == null || code.isEmpty()) {
            status.text = "Сначала запросите SMS-код"
            return
        }

        try {
            signIn(PhoneAuthProvider.getCredential(id, code))
        } catch (e: Exception) {
            status.text = "Ошибка кода: ${e.localizedMessage}"
        }
    }

    private fun signIn(credential: PhoneAuthCredential) {
        try {
            auth.signInWithCredential(credential)
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        status.text = "Добро пожаловать в ТУХОЧАТ!"
                    } else {
                        status.text =
                            "Ошибка входа: ${task.exception?.localizedMessage}"
                    }
                }
        } catch (e: Exception) {
            status.text = "Ошибка авторизации: ${e.localizedMessage}"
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
