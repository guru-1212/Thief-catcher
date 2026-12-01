package com.phoneguard.data

import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/** Thrown for problems that retrying will not fix (wrong token, wrong chat ID, bot blocked). */
class TelegramSetupException(message: String) : Exception(message)

/** Telegram Bot API over plain HTTPS. Free; the bot is created by the user with @BotFather. */
object Telegram {

    private fun url(token: String, method: String) = URL("https://api.telegram.org/bot$token/$method")

    fun sendMessage(token: String, chatId: String, text: String) {
        postForm(url(token, "sendMessage"), mapOf("chat_id" to chatId, "text" to text))
    }

    fun sendLocation(token: String, chatId: String, latitude: Double, longitude: Double) {
        postForm(
            url(token, "sendLocation"),
            mapOf("chat_id" to chatId, "latitude" to latitude.toString(), "longitude" to longitude.toString()),
        )
    }

    fun sendPhoto(token: String, chatId: String, photo: File, caption: String) {
        val boundary = "----PhoneGuard" + UUID.randomUUID().toString().replace("-", "")
        val conn = open(url(token, "sendPhoto"))
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        DataOutputStream(conn.outputStream).use { out ->
            fun field(name: String, value: String) {
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                out.write(value.toByteArray(Charsets.UTF_8))
                out.writeBytes("\r\n")
            }
            field("chat_id", chatId)
            field("caption", caption.take(1000))
            out.writeBytes("--$boundary\r\n")
            out.writeBytes("Content-Disposition: form-data; name=\"photo\"; filename=\"${photo.name}\"\r\n")
            out.writeBytes("Content-Type: image/jpeg\r\n\r\n")
            photo.inputStream().use { it.copyTo(out) }
            out.writeBytes("\r\n--$boundary--\r\n")
        }
        check(conn)
    }

    /**
     * After the user opens their bot and presses Start, the bot can see that message.
     * Returns the chat ID of the latest message, or null if there is none yet.
     */
    fun findChatId(token: String): String? {
        val conn = open(url(token, "getUpdates"))
        val body = check(conn)
        val results = JSONObject(body).optJSONArray("result") ?: return null
        for (i in results.length() - 1 downTo 0) {
            val update = results.getJSONObject(i)
            val message = update.optJSONObject("message") ?: update.optJSONObject("my_chat_member") ?: continue
            val chat = message.optJSONObject("chat") ?: continue
            if (chat.has("id")) return chat.get("id").toString()
        }
        return null
    }

    private fun open(u: URL): HttpURLConnection =
        (u.openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 40_000
        }

    private fun postForm(u: URL, fields: Map<String, String>) {
        val conn = open(u)
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        val data = fields.entries.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
        conn.outputStream.use { it.write(data.toByteArray(Charsets.UTF_8)) }
        check(conn)
    }

    /** Returns the response body, or throws with Telegram's own explanation. */
    private fun check(conn: HttpURLConnection): String {
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code in 200..299) return body
            val description = runCatching { JSONObject(body).optString("description") }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: "HTTP $code"
            throw when (code) {
                400 -> TelegramSetupException("Telegram: $description. Check the chat ID, and press Start in your bot.")
                401, 404 -> TelegramSetupException("Telegram: the bot token is wrong ($description).")
                403 -> TelegramSetupException("Telegram: the bot is blocked or never started ($description).")
                else -> java.io.IOException("Telegram: $description")
            }
        } finally {
            conn.disconnect()
        }
    }
}
