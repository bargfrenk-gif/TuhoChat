package by.tuhovichat.app

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object VoiceMessageUploader {
    private const val CLOUD_NAME = "xdctb7bz"
    private const val UPLOAD_PRESET = "tuhochat"
    private val executor = Executors.newSingleThreadExecutor()

    fun upload(context: Context, uri: Uri, callback: (String?, String?) -> Unit) {
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val boundary = "----TuhoChatAudio${System.currentTimeMillis()}"
                connection = (URL("https://api.cloudinary.com/v1_1/$CLOUD_NAME/auto/upload")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 30000
                    readTimeout = 90000
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }

                DataOutputStream(connection.outputStream).use { output ->
                    fun field(name: String, value: String) {
                        output.writeBytes("--$boundary\r\n")
                        output.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                        output.writeBytes("$value\r\n")
                    }

                    field("upload_preset", UPLOAD_PRESET)
                    output.writeBytes("--$boundary\r\n")
                    output.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"voice_${System.currentTimeMillis()}.m4a\"\r\n")
                    output.writeBytes("Content-Type: audio/mp4\r\n\r\n")
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw Exception("Не удалось прочитать аудиозапись")
                    input.use { it.copyTo(output) }
                    output.writeBytes("\r\n--$boundary--\r\n")
                }

                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream.bufferedReader().use { it.readText() }
                if (code !in 200..299) throw Exception(response)
                val url = JSONObject(response).optString("secure_url")
                if (url.isBlank()) throw Exception("Сервис не вернул ссылку на аудио")
                Handler(Looper.getMainLooper()).post { callback(url, null) }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    callback(null, e.message ?: "Ошибка загрузки голосового")
                }
            } finally {
                connection?.disconnect()
            }
        }
    }
}
