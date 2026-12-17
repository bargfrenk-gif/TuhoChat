
package by.tuhovichat.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.View
import android.widget.*
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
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

    private var chatListener: ListenerRegistration? = null
    private var messagesListener: ListenerRegistration? = null
    private var chatMetaListener: ListenerRegistration? = null

    private var photoTarget: String? = null
    private var pendingChatId: String? = null
    private var pendingUsername: String? = null
    private var profileImageView: ImageView? = null

    private val handler = Handler(Looper.getMainLooper())
    private var typingRunnable: Runnable? = null
    private var currentTypingChat: String? = null

    private val PICK_IMAGE_REQUEST = 1001

    private var voiceRecorder: android.media.MediaRecorder? = null
    private var voiceRecordingFile: java.io.File? = null
    private var voiceRecordingStartedAt: Long = 0L
    private var voiceRecordingChatId: String? = null
    private var voiceRecordingStatus: TextView? = null
    private var voiceRecordButton: Button? = null
    private var voicePlayer: android.media.MediaPlayer? = null
    private var voicePlaybackButton: Button? = null
    private val RECORD_AUDIO_REQUEST = 2002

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

    override fun onResume() {
        super.onResume()
        updatePresence(true)
    }

    override fun onPause() {
        updatePresence(false)
        clearTyping()
        super.onPause()
    }

    private fun updatePresence(online: Boolean) {
        val user = auth.currentUser ?: return

        db.collection("publicProfiles")
            .document(user.uid)
            .set(
                mapOf(
                    "isOnline" to online,
                    "lastSeen" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
    }

    private fun setupScreen(title: String) {
        chatListener?.remove()
        messagesListener?.remove()
        chatMetaListener?.remove()
        clearTyping()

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

    private fun authEmailForUsername(username: String): String {
        return "${username.lowercase(java.util.Locale.ROOT)}@tuhochat.app"
    }

    private fun validUsername(username: String): Boolean {
        return username.matches(Regex("[a-zA-Z0-9_.-]{3,20}"))
    }

    private fun showLogin() {
        setupScreen("ТУХОЧАТ")
        addText("Добро пожаловать!", 23f)
        addText("Войди или зарегистрируйся по логину и паролю")
        addText("Без номера телефона, SMS и подтверждения почты.", 14f)

        val username = addInput("Логин (3–20 символов)")
        val password = addInput("Пароль (минимум 6 символов)",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val confirmPassword = addInput("Повтори пароль для регистрации",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        val status = TextView(this)
        status.setTextColor(navy)
        status.textSize = 14f
        root.addView(status)

        addButton("Зарегистрироваться") {
            val name = username.text.toString().trim()
            val pass = password.text.toString()
            if (!validUsername(name)) {
                status.text = "Логин: 3–20 символов, латинские буквы, цифры, точка, _ или -"
                return@addButton
            }
            if (pass.length < 6) {
                status.text = "Пароль должен быть не короче 6 символов"
                return@addButton
            }
            if (pass != confirmPassword.text.toString()) {
                status.text = "Пароли не совпадают"
                return@addButton
            }

            status.text = "Создаём аккаунт…"
            auth.createUserWithEmailAndPassword(authEmailForUsername(name), pass)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        pendingUsername = name.lowercase(java.util.Locale.ROOT)
                        saveProfile()
                    } else {
                        status.text = when {
                            task.exception?.message?.contains("already in use", true) == true ->
                                "Этот логин уже занят. Выбери другой."
                            else -> "Ошибка регистрации: ${task.exception?.localizedMessage ?: "проверь интернет"}"
                        }
                    }
                }
        }

        addButton("Войти") {
            val name = username.text.toString().trim()
            val pass = password.text.toString()
            if (!validUsername(name)) {
                status.text = "Введи корректный логин"
                return@addButton
            }
            if (pass.isEmpty()) {
                status.text = "Введи пароль"
                return@addButton
            }

            status.text = "Входим…"
            auth.signInWithEmailAndPassword(authEmailForUsername(name), pass)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        pendingUsername = name.lowercase(java.util.Locale.ROOT)
                        saveProfile()
                    } else {
                        status.text = "Не удалось войти. Проверь логин и пароль."
                    }
                }
        }
    }

    private fun saveProfile() {
        val user = auth.currentUser ?: return
        val username = pendingUsername ?: user.email?.substringBefore("@") ?: "user"

        val profile = hashMapOf<String, Any>(
            "uid" to user.uid,
            "username" to username,
            "phoneNumber" to (user.phoneNumber ?: ""),
            "lastSeen" to FieldValue.serverTimestamp(),
            "isOnline" to true
        )

        db.collection("users").document(user.uid)
            .set(profile, SetOptions.merge())
            .addOnSuccessListener {
                val publicRef = db.collection("publicProfiles").document(user.uid)
                publicRef.get()
                    .addOnSuccessListener { existing ->
                        val publicData = hashMapOf<String, Any>(
                            "uid" to user.uid,
                            "username" to username,
                            "isOnline" to true
                        )
                        if (!existing.exists()) {
                            publicData["displayName"] = username
                            publicData["nameSearch"] = username.lowercase(java.util.Locale.ROOT)
                        }
                        publicRef.set(publicData, SetOptions.merge())
                            .addOnCompleteListener {
                                pendingUsername = null
                                showHome()
                            }
                    }
                    .addOnFailureListener {
                        pendingUsername = null
                        showHome()
                    }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Ошибка профиля: ${it.message}", Toast.LENGTH_LONG).show()
                pendingUsername = null
                showHome()
            }
    }

    private fun showHome() {
        val user = auth.currentUser ?: return

        setupScreen("ТУХОЧАТ")

        addText("Мой профиль", 22f)
        val currentLogin = user.email?.substringBefore("@")
        addText(if (currentLogin != null) "Логин: $currentLogin" else "Аккаунт пока привязан к телефону")
        if (user.email.isNullOrBlank()) {
            addButton("Создать логин и пароль") { showLinkLoginDialog() }
            addText("Привяжи логин до выхода из старого аккаунта, чтобы потом входить без SMS.", 13f)
        }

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
        profileImage.contentDescription = "Открыть мой профиль"
        profileImage.isClickable = true
        profileImage.setOnClickListener {
            val current = auth.currentUser
            if (current == null) return@setOnClickListener

            db.collection("publicProfiles").document(current.uid).get()
                .addOnSuccessListener { profile ->
                    val name = profile.getString("displayName")
                        ?: profile.getString("username")
                        ?: "Пользователь"
                    val login = profile.getString("username")
                        ?: current.email?.substringBefore("@").orEmpty()
                    val bio = profile.getString("bio")?.takeIf { it.isNotBlank() }
                    val details = buildString {
                        append(name)
                        if (login.isNotBlank()) append("\\n@$login")
                        if (bio != null) append("\\n\\n$bio")
                        append("\\n\\nID: ${current.uid}")
                    }

                    AlertDialog.Builder(this)
                        .setTitle("Мой профиль")
                        .setMessage(details)
                        .setPositiveButton("Изменить фото") { _, _ ->
                            selectPhoto("avatar")
                        }
                        .setNegativeButton("Закрыть", null)
                        .show()
                }
                .addOnFailureListener { error ->
                    Toast.makeText(
                        this,
                        "Не удалось открыть профиль: ${error.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }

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

    private fun showLinkLoginDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
        }
        val usernameInput = EditText(this).apply {
            hint = "Новый логин"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val passwordInput = EditText(this).apply {
            hint = "Новый пароль (минимум 6 символов)"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        layout.addView(usernameInput)
        layout.addView(passwordInput)

        AlertDialog.Builder(this)
            .setTitle("Переход на логин и пароль")
            .setMessage("Твои переписки и ID сохранятся. Номер телефона больше не понадобится для входа.")
            .setView(layout)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Привязать") { _, _ ->
                val name = usernameInput.text.toString().trim()
                val pass = passwordInput.text.toString()
                if (!validUsername(name) || pass.length < 6) {
                    Toast.makeText(this, "Проверь логин и пароль (пароль от 6 символов)", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val credential = EmailAuthProvider.getCredential(authEmailForUsername(name), pass)
                val user = auth.currentUser ?: return@setPositiveButton
                user.linkWithCredential(credential)
                    .addOnSuccessListener {
                        pendingUsername = name.lowercase(java.util.Locale.ROOT)
                        saveProfile()
                        Toast.makeText(this, "Логин и пароль привязаны!", Toast.LENGTH_LONG).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(this, "Не удалось привязать: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
            }
            .show()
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

    private fun startTyping(chatId: String) {
        val uid = auth.currentUser?.uid ?: return

        currentTypingChat = chatId

        db.collection("chats")
            .document(chatId)
            .update(
                mapOf(
                    "typingUid" to uid,
                    "typingAt" to FieldValue.serverTimestamp()
                )
            )

        typingRunnable?.let { handler.removeCallbacks(it) }

        val task = Runnable {
            if (currentTypingChat == chatId) {
                db.collection("chats")
                    .document(chatId)
                    .update("typingUid", FieldValue.delete())
            }
        }

        typingRunnable = task
        handler.postDelayed(task, 2500)
    }

    private fun clearTyping() {
        typingRunnable?.let { handler.removeCallbacks(it) }
        typingRunnable = null

        val chatId = currentTypingChat
        val uid = auth.currentUser?.uid

        if (chatId != null && uid != null) {
            db.collection("chats")
                .document(chatId)
                .update("typingUid", FieldValue.delete())
        }

        currentTypingChat = null
    }

    private fun addReaction(chatId: String, messageId: String, emoji: String) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("chats")
            .document(chatId)
            .collection("messages")
            .document(messageId)
            .collection("reactions")
            .document(uid)
            .set(
                mapOf(
                    "uid" to uid,
                    "emoji" to emoji,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .addOnFailureListener {
                Toast.makeText(
                    this,
                    "Не удалось поставить реакцию: ${it.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
    }

    private fun showReactions(
        chatId: String,
        messageId: String,
        container: LinearLayout
    ) {
        db.collection("chats")
            .document(chatId)
            .collection("messages")
            .document(messageId)
            .collection("reactions")
            .get()
            .addOnSuccessListener { snapshot ->
                if (isFinishing || container.parent == null) return@addOnSuccessListener

                container.removeAllViews()

                snapshot.documents.forEach { reaction ->
                    val emoji = reaction.getString("emoji") ?: return@forEach
                    val item = TextView(this)
                    item.text = emoji
                    item.textSize = 16f
                    item.setPadding(dp(4), dp(2), dp(4), dp(2))
                    container.addView(item)
                }
            }
    }

    private fun deleteMessage(chatId: String, messageId: String) {
        AlertDialog.Builder(this)
            .setTitle("Удалить сообщение?")
            .setMessage("Сообщение будет удалено из переписки.")
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Удалить") { _, _ ->
                db.collection("chats")
                    .document(chatId)
                    .collection("messages")
                    .document(messageId)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(
                            this,
                            "Сообщение удалено",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener {
                        Toast.makeText(
                            this,
                            "Ошибка удаления: ${it.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .show()
    }


    private fun toggleVoiceRecording(chatId: String, status: TextView, button: Button) {
        if (voiceRecorder != null) {
            stopAndSendVoice(status, button)
            return
        }

        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            voiceRecordingChatId = chatId
            voiceRecordingStatus = status
            voiceRecordButton = button
            requestPermissions(
                arrayOf(android.Manifest.permission.RECORD_AUDIO),
                RECORD_AUDIO_REQUEST
            )
            return
        }
        startVoiceRecording(chatId, status, button)
    }

    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == RECORD_AUDIO_REQUEST) {
            val chatId = voiceRecordingChatId
            val status = voiceRecordingStatus
            val button = voiceRecordButton
            voiceRecordingChatId = null
            voiceRecordingStatus = null
            voiceRecordButton = null
            if (grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED &&
                chatId != null && status != null && button != null
            ) {
                startVoiceRecording(chatId, status, button)
            } else {
                status?.text = "Нужен доступ к микрофону для записи"
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startVoiceRecording(chatId: String, status: TextView, button: Button) {
        try {
            val file = java.io.File(cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (android.os.Build.VERSION.SDK_INT >= 31) {
                android.media.MediaRecorder(this)
            } else {
                android.media.MediaRecorder()
            }
            recorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()

            voiceRecorder = recorder
            voiceRecordingFile = file
            voiceRecordingStartedAt = System.currentTimeMillis()
            voiceRecordingChatId = chatId
            voiceRecordingStatus = status
            voiceRecordButton = button
            button.text = "■  Остановить и отправить"
            button.background = rounded(Color.rgb(190, 45, 55), 16)
            button.setTextColor(Color.WHITE)
            status.text = "🔴 Идёт запись… нажми кнопку для отправки"
        } catch (e: Exception) {
            releaseVoiceRecorder()
            status.text = "Не удалось начать запись: ${e.message ?: "ошибка"}"
            button.text = "🎙 Записать голосовое"
        }
    }

    private fun stopAndSendVoice(status: TextView, button: Button) {
        val recorder = voiceRecorder ?: return
        val file = voiceRecordingFile
        val chatId = voiceRecordingChatId
        val duration = (System.currentTimeMillis() - voiceRecordingStartedAt).coerceAtLeast(0L)

        try {
            recorder.stop()
        } catch (_: Exception) {
            file?.delete()
            status.text = "Запись слишком короткая. Попробуй ещё раз."
            releaseVoiceRecorder()
            button.text = "🎙 Записать голосовое"
            button.background = rounded(navy, 16)
            return
        } finally {
            recorder.reset()
            recorder.release()
            voiceRecorder = null
        }

        voiceRecordingFile = null
        voiceRecordingChatId = null
        button.text = "🎙 Записать голосовое"
        button.background = rounded(navy, 16)
        button.setTextColor(Color.WHITE)

        if (file == null || chatId == null || !file.exists() || file.length() < 512) {
            file?.delete()
            status.text = "Не удалось сохранить запись"
            return
        }

        status.text = "Отправляем голосовое…"
        VoiceMessageUploader.upload(this, Uri.fromFile(file)) { audioUrl, error ->
            file.delete()
            if (error != null || audioUrl.isNullOrBlank()) {
                status.text = "Ошибка отправки: ${error ?: "неизвестная ошибка"}"
                return@upload
            }
            val user = auth.currentUser ?: return@upload
            db.collection("chats").document(chatId).collection("messages")
                .add(
                    mapOf(
                        "senderId" to user.uid,
                        "text" to "",
                        "type" to "voice",
                        "voiceUrl" to audioUrl,
                        "voiceDurationMs" to duration,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnSuccessListener { status.text = "Голосовое отправлено ✓" }
                .addOnFailureListener { status.text = "Ошибка отправки: ${it.message}" }
        }
    }

    private fun releaseVoiceRecorder() {
        try { voiceRecorder?.stop() } catch (_: Exception) {}
        try { voiceRecorder?.release() } catch (_: Exception) {}
        voiceRecorder = null
        voiceRecordingFile?.delete()
        voiceRecordingFile = null
        voiceRecordingChatId = null
    }

    private fun playVoiceMessage(url: String, button: Button) {
        try {
            voicePlayer?.release()
            voicePlayer = android.media.MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener {
                    it.start()
                    button.text = "⏸  Воспроизводится…"
                }
                setOnCompletionListener {
                    button.text = "▶  Прослушать голосовое"
                    it.release()
                    if (voicePlayer === it) voicePlayer = null
                }
                setOnErrorListener { player, _, _ ->
                    button.text = "▶  Повторить"
                    player.release()
                    if (voicePlayer === player) voicePlayer = null
                    true
                }
                prepareAsync()
            }
            button.text = "Загружаем аудио…"
        } catch (e: Exception) {
            button.text = "Не удалось воспроизвести"
        }
    }

    private fun openChat(chatId: String, otherUid: String) {
        setupScreen("Сообщения")

        val name = TextView(this)
        name.text = "Загрузка собеседника..."
        name.textSize = 17f
        name.setTypeface(null, Typeface.BOLD)
        name.setTextColor(navy)
        name.setPadding(dp(8), dp(10), dp(8), dp(5))
        root.addView(name)

        val presence = TextView(this)
        presence.text = ""
        presence.textSize = 13f
        presence.setTextColor(Color.GRAY)
        presence.setPadding(dp(8), 0, dp(8), dp(12))
        root.addView(presence)

        db.collection("publicProfiles")
            .document(otherUid)
            .addSnapshotListener { profile, _ ->
                if (profile != null) {
                    val displayName =
                        profile.getString("displayName") ?: "Пользователь"

                    val online = profile.getBoolean("isOnline") ?: false

                    name.text = "Собеседник: $displayName"

                    presence.text = if (online) {
                        "🟢 В сети"
                    } else {
                        "⚪ Был недавно"
                    }
                }
            }

        val typingStatus = TextView(this)
        typingStatus.text = ""
        typingStatus.textSize = 13f
        typingStatus.setTextColor(orange)
        typingStatus.setPadding(dp(8), dp(2), dp(8), dp(8))
        root.addView(typingStatus)

        chatMetaListener = db.collection("chats")
            .document(chatId)
            .addSnapshotListener { snapshot, _ ->
                val typingUid = snapshot?.getString("typingUid")

                typingStatus.text = if (
                    typingUid != null && typingUid != auth.currentUser?.uid
                ) {
                    "✍️ Печатает..."
                } else {
                    ""
                }
            }

        val messages = LinearLayout(this)
        messages.orientation = LinearLayout.VERTICAL
        root.addView(messages)

        val input = addInput("Написать сообщение...")

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {
                if (!s.isNullOrBlank()) {
                    startTyping(chatId)
                } else {
                    clearTyping()
                }
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        addButton("📷  Отправить фотографию") {
            selectPhoto("chat", chatId)
        }

        val voiceStatus = TextView(this)
        voiceStatus.text = "Отправляй голосовые сообщения"
        voiceStatus.textSize = 13f
        voiceStatus.setTextColor(Color.GRAY)
        voiceStatus.setPadding(dp(4), dp(8), dp(4), dp(4))
        root.addView(voiceStatus)

        val voiceButton = Button(this)
        voiceButton.text = "🎙 Записать голосовое"
        voiceButton.isAllCaps = false
        voiceButton.setTextColor(Color.WHITE)
        voiceButton.background = rounded(navy, 16)
        voiceButton.setOnClickListener {
            toggleVoiceRecording(chatId, voiceStatus, voiceButton)
        }
        root.addView(
            voiceButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply { bottomMargin = dp(8) }
        )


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
                    clearTyping()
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
                    val messageId = document.id
                    val sender = document.getString("senderId") ?: ""
                    val messageText = document.getString("text") ?: ""
                    val imageUrl = document.getString("imageUrl")
                    val voiceUrl = document.getString("voiceUrl")
                    val voiceDurationMs = document.getLong("voiceDurationMs") ?: 0L
                    val mine = sender == auth.currentUser?.uid

                    val bubble = LinearLayout(this)
                    bubble.orientation = LinearLayout.VERTICAL
                    bubble.setPadding(dp(12), dp(8), dp(12), dp(8))
                    bubble.background = rounded(
                        if (mine) navy else Color.WHITE,
                        18
                    )

                    val params = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        gravity = if (mine) Gravity.END else Gravity.START
                        setMargins(dp(3), dp(5), dp(3), dp(5))
                        width = ViewGroup.LayoutParams.WRAP_CONTENT
                    }

                    if (messageText.isNotBlank()) {
                        val line = TextView(this)
                        line.text = messageText
                        line.textSize = 16f
                        line.setTextColor(
                            if (mine) Color.WHITE else textColor
                        )
                        bubble.addView(line)
                    }

                    if (!imageUrl.isNullOrBlank()) {
                        val image = ImageView(this)

                        image.layoutParams = LinearLayout.LayoutParams(
                            dp(230),
                            dp(200)
                        )

                        image.scaleType = ImageView.ScaleType.CENTER_CROP
                        image.background = rounded(lightBlue, 14)
                        image.clipToOutline = true

                        Glide.with(this)
                            .load(imageUrl)
                            .into(image)

                        bubble.addView(image)
                    }


                    if (!voiceUrl.isNullOrBlank()) {
                        val voiceMessageButton = Button(this)
                        val seconds = ((voiceDurationMs + 999) / 1000).coerceAtLeast(1)
                        voiceMessageButton.text = "▶  Голосовое · ${seconds} сек."
                        voiceMessageButton.textSize = 14f
                        voiceMessageButton.isAllCaps = false
                        voiceMessageButton.setTextColor(if (mine) Color.WHITE else navy)
                        voiceMessageButton.background = rounded(
                            if (mine) Color.rgb(48, 66, 101) else lightBlue,
                            14
                        )
                        voiceMessageButton.setOnClickListener {
                            playVoiceMessage(voiceUrl, voiceMessageButton)
                        }
                        bubble.addView(
                            voiceMessageButton,
                            LinearLayout.LayoutParams(dp(235), dp(52))
                        )
                    }

                    val reactionRow = LinearLayout(this)
                    reactionRow.orientation = LinearLayout.HORIZONTAL
                    reactionRow.gravity = Gravity.CENTER_VERTICAL
                    reactionRow.setPadding(0, dp(4), 0, 0)

                    bubble.addView(reactionRow)

                    showReactions(chatId, messageId, reactionRow)

                    bubble.setOnLongClickListener {
                        if (mine) {
                            deleteMessage(chatId, messageId)
                        } else {
                            Toast.makeText(
                                this,
                                "Можно удалять только свои сообщения",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        true
                    }

                    messages.addView(bubble, params)

                    val reactions = LinearLayout(this)
                    reactions.orientation = LinearLayout.HORIZONTAL
                    reactions.gravity = if (mine) Gravity.END else Gravity.START

                    val emojis = listOf("❤️", "👍", "😂", "😮")

                    emojis.forEach { emoji ->
                        val reactionButton = TextView(this)
                        reactionButton.text = emoji
                        reactionButton.textSize = 19f
                        reactionButton.setPadding(
                            dp(7), dp(4), dp(7), dp(4)
                        )
                        reactionButton.background = rounded(Color.WHITE, 12)

                        reactionButton.setOnClickListener {
                            addReaction(chatId, messageId, emoji)
                        }

                        reactions.addView(
                            reactionButton,
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply {
                                setMargins(dp(3), dp(1), dp(3), dp(5))
                            }
                        )
                    }

                    messages.addView(reactions)
                }
            }
    }

    override fun onDestroy() {
        clearTyping()
        chatListener?.remove()
        messagesListener?.remove()
        chatMetaListener?.remove()
        super.onDestroy()
    }
}
