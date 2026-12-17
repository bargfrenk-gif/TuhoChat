
package by.tuhovichat.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (auth.currentUser != null) showHome()
        else showLogin()
    }

    private fun setupScreen(title: String) {
        chatListener?.remove()
        messagesListener?.remove()

        val scroll = ScrollView(this)
        scroll.clipToPadding = false
        scroll.isFillViewport = true

        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        // Увеличенные отступы сверху и снизу
        root.setPadding(24, 65, 24, 100)
        root.setBackgroundColor(Color.WHITE)

        scroll.addView(root)
        setContentView(scroll)

        val heading = TextView(this)
        heading.text = title
        heading.textSize = 27f
        heading.setTextColor(navy)
        heading.gravity = Gravity.CENTER
        heading.setPadding(0, 20, 0, 30)

        root.addView(heading)
    }

    private fun addText(text: String, size: Float = 16f) {
        val view = TextView(this)
        view.text = text
        view.textSize = size
        view.setTextColor(Color.BLACK)
        view.setPadding(4, 12, 4, 12)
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
        root.addView(input)
        return input
    }

    private fun addButton(text: String, action: () -> Unit) {
        val button = Button(this)
        button.text = text
        button.setTextColor(Color.WHITE)
        button.setBackgroundColor(navy)
        button.setOnClickListener { action() }
        root.addView(button)
    }

    private fun showLogin() {
        setupScreen("ТУХОЧАТ")

        addText("Добро пожаловать!", 20f)
        addText("Вход по номеру телефона")

        val phone = addInput("+375XXXXXXXXX", InputType.TYPE_CLASS_PHONE)
        val code = addInput("SMS-код", InputType.TYPE_CLASS_NUMBER)

        val status = TextView(this)
        status.setTextColor(navy)
        root.addView(status)

        addButton("Получить SMS-код") {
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
                        status.text = "Код отправлен. Введите его."
                    }
                })
                .build()

            PhoneAuthProvider.verifyPhoneNumber(options)
        }

        addButton("Подтвердить код и войти") {
            val id = verificationId
            val sms = code.text.toString().trim()

            if (id == null) {
                status.text = "Сначала запросите SMS-код"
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

        addText("Мой профиль", 21f)
        addText("Номер: ${user.phoneNumber ?: "Не указан"}")

        val profileImage = ImageView(this)
        profileImageView = profileImage

        profileImage.layoutParams = LinearLayout.LayoutParams(
            170,
            170
        ).apply {
            gravity = Gravity.CENTER
            bottomMargin = 12
        }

        profileImage.scaleType = ImageView.ScaleType.CENTER_CROP
        profileImage.setBackgroundColor(Color.LTGRAY)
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

        addButton("Выбрать фото профиля") {
            selectPhoto("avatar")
        }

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

        addText("Мой ID:")
        addText(user.uid)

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

        addText("Мои переписки", 21f)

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
                    empty.text = "Пока нет переписок"
                    empty.setTextColor(Color.DKGRAY)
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
                            button.text = name

                            button.setOnClickListener {
                                openChat(document.id, other)
                            }

                            chatList.addView(button)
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
        val target = photoTarget

        if (target == null) return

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
        setupScreen("Поиск пользователей")

        addText("Введи имя собеседника")

        val searchInput = addInput("Имя пользователя")

        val results = LinearLayout(this)
        results.orientation = LinearLayout.VERTICAL
        root.addView(results)

        val status = TextView(this)
        status.setTextColor(navy)
        root.addView(status)

        addButton("Искать") {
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
                            button.text = "$name\nОткрыть переписку"

                            button.setOnClickListener {
                                createChat(uid)
                            }

                            results.addView(button)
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
        setupScreen("Переписка")

        val name = TextView(this)
        name.text = "Загрузка собеседника..."
        name.textSize = 17f
        name.setTextColor(navy)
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

        addButton("Отправить фото") {
            selectPhoto("chat", chatId)
        }

        addButton("Отправить") {
            val text = input.text.toString().trim()
            val user = auth.currentUser ?: return@addButton

            if (text.isEmpty()) return@addButton

            val message = hashMapOf<String, Any>(
                "senderId" to user.uid,
                "text" to text,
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
                    val text = document.getString("text") ?: ""
                    val imageUrl = document.getString("imageUrl")

                    if (text.isNotBlank()) {
                        val line = TextView(this)

                        line.text =
                            if (sender == auth.currentUser?.uid) "Я: $text"
                            else "Собеседник: $text"

                        line.textSize = 16f
                        line.setTextColor(Color.BLACK)
                        line.setPadding(8, 12, 8, 12)

                        messages.addView(line)
                    }

                    if (!imageUrl.isNullOrBlank()) {
                        val image = ImageView(this)

                        image.layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            230
                        ).apply {
                            setMargins(4, 8, 4, 12)
                        }

                        image.scaleType = ImageView.ScaleType.CENTER_INSIDE
                        image.setBackgroundColor(Color.LTGRAY)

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
