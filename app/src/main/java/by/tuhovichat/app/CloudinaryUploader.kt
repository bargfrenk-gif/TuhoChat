
package by.tuhovichat.app

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object CloudinaryUploader {

    private const val CLOUD_NAME = "xdctb7bz"
    private const val UPLOAD_PRESET = "tuhochat"

    private val executor = Executors.newSingleThreadExecutor()

    fun upload(
        context: Context,
        uri: Uri,
        callback: (String?, String?) -> Unit
    ) {
        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                val boundary = "----TuhoChatBoundary${System.currentTimeMillis()}"
                val fileName = "tuhochat_${System.currentTimeMillis()}.jpg"

                connection = URL(
                    "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
                ).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.setRequestProperty(
                    "Content-Type",
                    "multipart/form-data; boundary=$boundary"
                )

                val output = DataOutputStream(connection.outputStream)

                fun writeField(name: String, value: String) {
                    output.writeBytes("--$boundary\r\n")
                    output.writeBytes(
                        "Content-Disposition: form-data; name=\"$name\"\r\n\r\n"
                    )
                    output.writeBytes("$value\r\n")
                }

                writeField("upload_preset", UPLOAD_PRESET)

                output.writeBytes("--$boundary\r\n")
                output.writeBytes(
                    "Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n"
                )
                output.writeBytes("Content-Type: image/jpeg\r\n\r\n")

                val input = context.contentResolver.openInputStream(uri)
                    ?: throw Exception("Не удалось открыть фотографию")

                input.use {
                    it.copyTo(output)
                }

                output.writeBytes("\r\n--$boundary--\r\n")
                output.flush()
                output.close()

                val responseCode = connection.responseCode

                val responseStream =
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                val response = responseStream.bufferedReader().use {
                    it.readText()
                }

                if (responseCode !in 200..299) {
                    throw Exception(response)
                }

                val imageUrl = JSONObject(response).getString("secure_url")

                android.os.Handler(
                    android.os.Looper.getMainLooper()
                ).post {
                    callback(imageUrl, null)
                }

            } catch (e: Exception) {
                android.os.Handler(
                    android.os.Looper.getMainLooper()
                ).post {
                    callback(null, e.message ?: "Ошибка загрузки")
                }
            } finally {
                connection?.disconnect()
            }
        }
    }
}
