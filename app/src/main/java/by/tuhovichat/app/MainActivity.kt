
package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.View
import android.widget.*
import android.text.InputType
import android.content.Intent
import android.net.Uri
import com.bumptech.glide.Glide
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import com.google.firebase.firestore.*
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    private lateinit var root: LinearLayout

    private var verificationId: String? = null
    private var chatListener: ListenerRegistration? = null
    private var messagesListener: ListenerRegistration? = null

    private var photoTarget: String? = null
    private var pendingChatId: String? = null
    private var profileImageView: ImageView? = null

    private val PICK_IMAGE_REQUEST = 1001

    private val navy = Color.rgb(20, 33, 61)
    private val orange = Color.rgb(252, 163, 17)
    private val background = Color.rgb(244, 246, 251)
    private val lightBlue = Color.rgb(232, 238, 249)
    private val textColor = Color.rgb(35, 43, 59)

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun rounded(color: Int, radius: Int = 18): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = navy
        window.navigationBarColor = navy

        if (auth.currentUser != null) showHome()
        else showLogin()
    }

    private fun setupScreen(title: String) {
        chatListener?.remove()
        messagesListener?.remove()

        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.clipToPadding = false

        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18), dp(35), dp(18), dp(55))
        root.setBackgroundColor(background)

        scroll.addView(root)
        setContentView(scroll)

        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.gravity = Gravity.CENTER
        header.setPadding(dp(16), dp(24), dp(16), dp(24))
        header.background = rounded(navy, 24)

        val heading = TextView(this)
        heading.text = title
        heading.textSize = 27f
        heading.setTypeface(null, Typeface.BOLD)
        heading.setTextColor(Color.WHITE)
        heading.gravity = Gravity.CENTER

        val subtitle = TextView(this)
        subtitle.text = "Общение без границ"
        subtitle.textSize = 13f
        subtitle.setTextColor(orange)
        subtitle.gravity = Gravity.CENTER
        subtitle.setPadding(0, dp(7), 0, 0)

        header.addView(heading)
        header.addView(subtitle)

        root.addView(
            header,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(22)
            }
        )
    }

    private fun addText(text: String, size: Float = 16f) {
        val view = TextView(this)
        view.text = text
        view.textSize = size
        view.setTextColor(textColor)
        view.setPadding(dp(5), dp(10), dp(5), dp(10))

        if (size >= 20f) {
            view.setTypeface(null, Typeface.BOLD)
        }

        root.addView(view)
    }

    private fun addInput(
        hint: String,
        type: Int = InputType.TYPE_CLASS_TEXT
    ): EditText {
        val input = EditText(this)
        input.hint = hint
        input.inputType = type
        input.setSingleLine(true)
        input.textSize = 16f
        input.setTextColor(textColor)
        input.setHintTextColor(Color.GRAY)
        input.setPadding(dp(16), dp(12), dp(16), dp(12))
        input.background = rounded(Color.WHITE, 15)

        root.addView(
            input,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            }
        )

        return input
    }

    private fun addButton(text: String, action: () -> Unit) {
        val button = Button(this)
        button.text = text
        button.setTextColor(Color.WHITE)
        button.textSize = 14f
        button.setTypeface(null, Typeface.BOLD)
        button.isAllCaps = false
        button.background = rounded(navy, 16)
        button.setPadding(dp(12), dp(8), dp(12), dp(8))
        button.elevation = dp(3).toFloat()
        button.setOnClickListener { action() }

        root.addView(
            button,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply {
                topMargin = dp(5)
                bottomMargin = dp(9)
            }
        )
    }

    private fun showLogin() {
        setupScreen("ТУХОЧАТ")

        addText("Добро пожаловать!", 23f)
        addText("Войди в свой аккаунт по номеру телефона")

        val phone = addInput(
            "+375XXXXXXXXX",
            InputType.TYPE_CLASS_PHONE
        )

        val code = addInput(
            "Код подтверждения",
            InputType.TYPE_CLASS_NUMBER
        )

        val status = TextView(this)
        status.setTextColor(navy)
        status.textSize = 14f
        root.addView(status)

        addButton("Получить код") {
            val number = phone.text.toString().trim()

            if (!number.startsWith("+") || number.length < 10) {
                status.text = "Проверьте номер телефона"
                return@addButton
            }

            status.text = "Отправляем запрос..."

            val options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(number)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(object :
                    PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                    override fun onVerificationCompleted(
                        credential: PhoneAuthCredential
                    ) {
                        login(credential, status)
                    }

                    override fun onVerificationFailed(e: FirebaseException) {
                        status.text = "Ошибка: ${e.message}"
                    }

                    override fun onCodeSent(
                        id: String,
                        token: PhoneAuthProvider.ForceResendingToken
                    ) {
                        verificationId = id
                        status.text = "Введите код подтверждения"
                    }
                })
                .build()

            PhoneAuthProvider.verifyPhoneNumber(options)
        }

        addButton("Войти в ТУХОЧАТ") {
            val id = verificationId
            val sms = code.text.toString().trim()

            if (id == null) {
                status.text = "Сначала запросите код"
                return@addButton
            }

            if (sms.isEmpty()) {
                status.text = "Введите код"
                return@addButton
            }

            try {
                login(PhoneAuthProvider.getCredential(id, sms), status)
            } catch (e: Exception) {
                status.text = "Ошибка: ${e.message}"
            }
        }
    }

    private fun login(
        credential: PhoneAuthCredential,
        status: TextView
    ) {
        auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) saveProfile()
                else status.text = "Ошибка входа: ${task.exception?.message}"
            }
    }

    private fun saveProfile() {
        val user = auth.currentUser ?: return

        val profile = hashMapOf<String, Any>(
            "uid" to user.uid,
            "phoneNumber" to (user.phoneNumber ?: ""),
            "lastSeen" to FieldValue.serverTimestamp()
        )

        db.collection("users").document(user.uid)
            .set(profile, SetOptions.merge())
            .addOnSuccessListener {
                db.collection("publicProfiles")
                    .document(user.uid)
                    .get()
                    .addOnSuccessListener { existing ->
                        if (!existing.exists()) {
                            db.collection("publicProfiles")
                                .document(user.uid)
                                .set(
                                    mapOf(
                                        "uid" to user.uid,
                                        "displayName" to "Пользователь",
                                        "nameSearch" to "пользователь"
                                    )
                                )
                        }
                        showHome()
                    }
                    .addOnFailureListener { showHome() }
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Ошибка профиля: ${it.message}",
                    Toast.LENGTH_LONG
                ).show()
                showHome()
            }
    }

    private fun showHome() {
        val user = auth.currentUser ?: return

        setupScreen("ТУХОЧАТ")

        addText("Мой профиль", 22f)
        addText("Номер: ${user.phoneNumber ?: "Не указан"}")

        val profileImage = ImageView(this)
        profileImageView = profileImage

        profileImage.layoutParams = LinearLayout.LayoutParams(
            dp(145),
            dp(145)
        ).apply {
            gravity = Gravity.CENTER
            topMargin = dp(8)
            bottomMargin = dp(15)
        }

        profileImage.scaleType = ImageView.ScaleType.CENTER_CROP
        profileImage.background = rounded(lightBlue, 24)
        profileImage.clipToOutline = true
        profileImage.contentDescription = "Фотография профиля"

        root.addView(profileImage)

        db.collection("publicProfiles").document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                val photoUrl = doc.getString("photoUrl")
                if (!photoUrl.isNullOrBlank()) {
                    Glide.with(this)
                        .load(photoUrl)
                        .into(profileImage)
                }
            }

        addButton("Изменить фото профиля") {
            selectPhoto("avatar")
        }

        addText("Имя пользователя", 18f)

        val nameInput = addInput("Твоё имя")

        db.collection("publicProfiles").document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                nameInput.setText(doc.getString("displayName") ?: "")
            }

        addButton("Сохранить имя") {
            val name = nameInput.text.toString().trim()

            if (name.length < 2 || name.length > 30) {
                Toast.makeText(
                    this,
                    "Имя должно содержать от 2 до 30 символов",
                    Toast.LENGTH_SHORT
                ).show()
                return@addButton
            }

            db.collection("publicProfiles").document(user.uid)
                .set(
                    mapOf(
                        "uid" to user.uid,
                        "displayName" to name,
                        "nameSearch" to name.lowercase()
                    ),
                    SetOptions.merge()
                )
                .addOnSuccessListener {
                    Toast.makeText(
                        this,
                        "Имя сохранено!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .addOnFailureListener {
                    Toast.makeText(
                        this,
                        "Ошибка: ${it.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }

        addText("Мой ID", 18f)
        addText(user.uid, 12f)

        addButton("Скопировать мой ID") {
            val clipboard =
                getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager

            clipboard.setPrimaryClip(
                android.content.ClipData.newPlainText("UID", user.uid)
            )

            Toast.makeText(
                this,
                "ID скопирован",
                Toast.LENGTH_SHORT
            ).show()
        }

        addButton("Найти пользователей") {
            showSearch()
        }

        addText("Мои переписки", 22f)

        val chatList = LinearLayout(this)
        chatList.orientation = LinearLayout.VERTICAL
        root.addView(chatList)

        chatListener = db.collection("chats")
            .whereArrayContains("participants", user.uid)
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    Toast.makeText(
                        this,
                        "Ошибка чатов: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                    return@addSnapshotListener
                }

                chatList.removeAllViews()

                val documents = snapshot?.documents ?: emptyList()

                if (documents.isEmpty()) {
                    val empty = TextView(this)
                    empty.text = "Здесь пока нет переписок"
                    empty.textSize = 15f
                    empty.setTextColor(Color.GRAY)
                    empty.setPadding(dp(12), dp(18), dp(12), dp(18))
                    chatList.addView(empty)
                }

                documents.forEach { document ->
                    val participants =
                        document.get("participants") as? List<*> ?: emptyList<Any>()

                    val other = participants
                        .filterIsInstance<String>()
                        .firstOrNull { it != user.uid } ?: ""

                    db.collection("publicProfiles")
                        .document(other)
                        .get()
                        .addOnSuccessListener { profile ->
                            val name =
                                profile.getString("displayName") ?: "Пользователь"

                            val button = Button(this)
                            button.text = "💬  $name"
                            button.textSize = 16f
                            button.isAllCaps = false
                            button.gravity = Gravity.CENTER_VERTICAL
                            button.setTextColor(navy)
                            button.background = rounded(Color.WHITE, 16)

                            button.setOnClickListener {
                                openChat(document.id, other)
                            }

                            chatList.addView(
                                button,
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    dp(58)
                                ).apply {
                                    bottomMargin = dp(8)
                                }
                            )
                        }
                }
            }

        addButton("Выйти из аккаунта") {
            auth.signOut()
            showLogin()
        }
    }

    private fun selectPhoto(target: String, chatId: String? = null) {
        photoTarget = target
        pendingChatId = chatId

        val intent = Intent(Intent.ACTION_GET_CONTENT)
        intent.type = "image/*"

        try {
            startActivityForResult(
                Intent.createChooser(intent, "Выбери фотографию"),
                PICK_IMAGE_REQUEST
            )
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Не удалось открыть галерею",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    @Deprecated("Используется для совместимости с обычной Activity")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode != PICK_IMAGE_REQUEST || resultCode != RESULT_OK) {
            return
        }

        val uri: Uri = data?.data ?: return
        val target = photoTarget ?: return

        Toast.makeText(
            this,
            "Загружаем фотографию...",
            Toast.LENGTH_SHORT
        ).show()

        CloudinaryUploader.upload(this, uri) { imageUrl, error ->

            if (error != null || imageUrl.isNullOrBlank()) {
                Toast.makeText(
                    this,
                    "Ошибка загрузки: ${error ?: "Неизвестная ошибка"}",
                    Toast.LENGTH_LONG
                ).show()
                return@upload
            }

            if (target == "avatar") {
                saveAvatar(imageUrl)
            } else if (target == "chat") {
                val chatId = pendingChatId
                if (chatId != null) {
                    sendChatImage(chatId, imageUrl)
                }
            }
        }
    }

    private fun saveAvatar(imageUrl: String) {
        val user = auth.currentUser ?: return

        db.collection("publicProfiles")
            .document(user.uid)
            .set(
                mapOf("photoUrl" to imageUrl),
                SetOptions.merge()
            )
            .addOnSuccessListener {
                profileImageView?.let { image ->
                    Glide.with(this)
                        .load(imageUrl)
                        .into(image)
                }

                Toast.makeText(
                    this,
                    "Фотография профиля сохранена!",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Ошибка сохранения: ${it.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun sendChatImage(chatId: String, imageUrl: String) {
        val user = auth.currentUser ?: return

        val message = hashMapOf<String, Any>(
            "senderId" to user.uid,
            "text" to "",
            "imageUrl" to imageUrl,
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("chats")
            .document(chatId)
            .collection("messages")
            .add(message)
            .addOnSuccessListener {
                Toast.makeText(
                    this,
                    "Фотография отправлена!",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Ошибка отправки: ${it.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun showSearch() {
        setupScreen("Поиск")

        addText("Найди собеседника", 22f)
        addText("Введи имя пользователя")

        val searchInput = addInput("Имя пользователя")

        val results = LinearLayout(this)
        results.orientation = LinearLayout.VERTICAL
        root.addView(results)

        val status = TextView(this)
        status.setTextColor(navy)
        status.textSize = 14f
        root.addView(status)

        addButton("Искать пользователей") {
            val query = searchInput.text.toString().trim().lowercase()
            val myUid = auth.currentUser?.uid ?: return@addButton

            if (query.length < 2) {
                status.text = "Введи хотя бы 2 буквы"
                return@addButton
            }

            status.text = "Ищем..."
            results.removeAllViews()

            db.collection("publicProfiles")
                .whereGreaterThanOrEqualTo("nameSearch", query)
                .whereLessThanOrEqualTo("nameSearch", query + "\uf8ff")
                .limit(20)
                .get()
                .addOnSuccessListener { snapshot ->
                    results.removeAllViews()

                    val found = snapshot.documents.filter {
                        it.id != myUid
                    }

                    if (found.isEmpty()) {
                        status.text = "Пользователи не найдены"
                    } else {
                        status.text = "Найдено: ${found.size}"

                        found.forEach { profile ->
                            val uid = profile.id
                            val name =
                                profile.getString("displayName") ?: "Пользователь"

                            val button = Button(this)
                            button.text = "💬  $name"
                            button.textSize = 15f
                            button.isAllCaps = false
                            button.setTextColor(navy)
                            button.background = rounded(Color.WHITE, 16)

                            button.setOnClickListener {
                                createChat(uid)
                            }

                            results.addView(
                                button,
                                LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    dp(58)
                                ).apply {
                                    bottomMargin = dp(8)
                                }
                            )
                        }
                    }
                }
                .addOnFailureListener {
                    status.text = "Ошибка поиска: ${it.message}"
                }
        }

        addButton("Назад") {
            showHome()
        }
    }

    private fun createChat(otherUid: String) {
        val myUid = auth.currentUser?.uid ?: return

        if (myUid == otherUid) return

        val participants = listOf(myUid, otherUid).sorted()
        val chatId = participants.joinToString("_")

        val chat = hashMapOf<String, Any>(
            "participants" to participants,
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("chats").document(chatId)
            .set(chat, SetOptions.merge())
            .addOnSuccessListener {
                openChat(chatId, otherUid)
            }
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Ошибка создания чата: ${it.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun openChat(chatId: String, otherUid: String) {
        setupScreen("Сообщения")

        val name = TextView(this)
        name.text = "Загрузка собеседника..."
        name.textSize = 17f
        name.setTypeface(null, Typeface.BOLD)
        name.setTextColor(navy)
        name.setPadding(dp(8), dp(10), dp(8), dp(15))
        root.addView(name)

        db.collection("publicProfiles")
            .document(otherUid)
            .get()
            .addOnSuccessListener {
                name.text =
                    "Собеседник: ${it.getString("displayName") ?: "Пользователь"}"
            }

        val messages = LinearLayout(this)
        messages.orientation = LinearLayout.VERTICAL
        root.addView(messages)

        val input = addInput("Написать сообщение...")

        addButton("📷  Отправить фотографию") {
            selectPhoto("chat", chatId)
        }

        addButton("Отправить сообщение") {
            val messageText = input.text.toString().trim()
            val user = auth.currentUser ?: return@addButton

            if (messageText.isEmpty()) return@addButton

            val message = hashMapOf<String, Any>(
                "senderId" to user.uid,
                "text" to messageText,
                "createdAt" to FieldValue.serverTimestamp()
            )

            db.collection("chats")
                .document(chatId)
                .collection("messages")
                .add(message)
                .addOnSuccessListener {
                    input.text.clear()
                }
                .addOnFailureListener {
                    Toast.makeText(
                        this,
                        "Ошибка отправки: ${it.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }

        addButton("Назад к чатам") {
            showHome()
        }

        messagesListener = db.collection("chats")
            .document(chatId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    Toast.makeText(
                        this,
                        "Ошибка сообщений: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                    return@addSnapshotListener
                }

                messages.removeAllViews()

                snapshot?.documents?.forEach { document ->
                    val sender = document.getString("senderId") ?: ""
                    val messageText = document.getString("text") ?: ""
                    val imageUrl = document.getString("imageUrl")
                    val mine = sender == auth.currentUser?.uid

                    if (messageText.isNotBlank()) {
                        val line = TextView(this)

                        line.text = messageText
                        line.textSize = 16f
                        line.setTextColor(
                            if (mine) Color.WHITE else textColor
                        )
                        line.setPadding(
                            dp(15), dp(11), dp(15), dp(11)
                        )
                        line.background = rounded(
                            if (mine) navy else Color.WHITE,
                            18
                        )

                        val params = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            gravity = if (mine) Gravity.END else Gravity.START
                            setMargins(
                                dp(3), dp(5), dp(3), dp(7)
                            )
                        }

                        messages.addView(line, params)
                    }

                    if (!imageUrl.isNullOrBlank()) {
                        val image = ImageView(this)

                        image.layoutParams = LinearLayout.LayoutParams(
                            dp(250),
                            dp(220)
                        ).apply {
                            gravity = if (mine) Gravity.END else Gravity.START
                            setMargins(dp(4), dp(8), dp(4), dp(12))
                        }

                        image.scaleType = ImageView.ScaleType.CENTER_CROP
                        image.background = rounded(lightBlue, 18)
                        image.clipToOutline = true

                        Glide.with(this)
                            .load(imageUrl)
                            .into(image)

                        messages.addView(image)
                    }
                }
            }
    }

    override fun onDestroy() {
        chatListener?.remove()
        messagesListener?.remove()
        super.onDestroy()
    }
}
