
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
    private var verificationId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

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

        status.text = "Отправляем SMS..."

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
                    status.text = "Ошибка: ${e.localizedMessage}"
                }

                override fun onCodeSent(
                    id: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    verificationId = id
                    status.text = "Код отправлен! Введите его ниже."
                }
            }

        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(this)
            .setCallbacks(callbacks)
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)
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
                        "Не удалось войти: ${task.exception?.localizedMessage}"
                }
            }
    }
}
