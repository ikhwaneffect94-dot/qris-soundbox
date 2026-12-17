package id.ikhwan.qrissoundbox

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.LinkedHashMap
import java.util.concurrent.Executors

class BriNotificationListenerService : NotificationListenerService() {
    private val executor = Executors.newSingleThreadExecutor()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != BRI_PACKAGE) return

        val notificationText = extractNotificationText(sbn)
        if (notificationText.isBlank()) {
            AppConfig.setLastEvent(this, "Notifikasi BRImerchant diabaikan: tidak ada teks.")
            return
        }

        val result = NotificationFilter.evaluate(
            notificationText,
            AppConfig.requireQris(this)
        )

        if (!result.accepted) {
            AppConfig.setLastEvent(this, "BRImerchant diabaikan: " + result.reason)
            return
        }

        if (isDuplicate(sbn, notificationText)) {
            AppConfig.setLastEvent(this, "Notifikasi transaksi duplikat diabaikan.")
            return
        }

        val api = AppConfig.apiUrl(this)
        val token = AppConfig.token(this)
        val voiceId = AppConfig.voiceId(this)

        if (token.isBlank()) {
            AppConfig.setLastEvent(this, "Pembayaran terdeteksi, tetapi DEVICE_TOKEN belum diatur.")
            return
        }
        if (voiceId.isBlank()) {
            AppConfig.setLastEvent(this, "Pembayaran terdeteksi, tetapi Voice ID ElevenLabs belum diatur.")
            return
        }

        executor.execute {
            val resultText = enqueue(api, token, voiceId, result.speechText)
            AppConfig.setLastEvent(this, resultText)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        AppConfig.setLastEvent(this, "Pembaca notifikasi aktif.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        AppConfig.setLastEvent(this, "Akses pembaca notifikasi terputus. Aktifkan kembali dari pengaturan Android.")
    }

    private fun extractNotificationText(sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras ?: return ""
        val parts = mutableListOf<String>()

        fun add(value: CharSequence?) {
            val text = value?.toString()?.trim().orEmpty()
            if (text.isNotBlank() && !parts.contains(text)) parts.add(text)
        }

        add(extras.getCharSequence(Notification.EXTRA_TITLE))
        add(extras.getCharSequence(Notification.EXTRA_TEXT))
        add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
        add(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        add(extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT))
        add(extras.getCharSequence(Notification.EXTRA_INFO_TEXT))

        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        lines?.forEach { add(it) }

        return parts.joinToString(". ").take(1500)
    }

    private fun enqueue(apiBase: String, token: String, voiceId: String, message: String): String {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(apiBase.trimEnd('/') + "/api/message")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 15_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer " + token)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }

            val body = JSONObject()
                .put("message", message)
                .put("voice_id", voiceId)
                .toString()
                .toByteArray(StandardCharsets.UTF_8)

            connection.outputStream.use { stream -> stream.write(body) }

            val code = connection.responseCode
            val responseStream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val responseText = responseStream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code == 200 || code == 201) {
                "Pembayaran QRIS dikirim ke antrean Soundbox (HTTP $code)."
            } else {
                "Pembayaran terdeteksi, tetapi server menolak (HTTP $code): " +
                    responseText.take(180)
            }
        } catch (error: Exception) {
            "Pembayaran terdeteksi, gagal mengirim ke server: " +
                (error.message ?: error.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    private fun isDuplicate(sbn: StatusBarNotification, text: String): Boolean {
        val key = sbn.packageName + "|" + sbn.key + "|" + text.hashCode()
        val now = System.currentTimeMillis()
        synchronized(recentNotifications) {
            val iterator = recentNotifications.entries.iterator()
            while (iterator.hasNext()) {
                if (now - iterator.next().value > DEDUPE_WINDOW_MS) iterator.remove()
            }
            if (recentNotifications.containsKey(key)) return true
            recentNotifications[key] = now
            while (recentNotifications.size > 80) {
                val firstKey = recentNotifications.entries.iterator().next().key
                recentNotifications.remove(firstKey)
            }
        }
        return false
    }

    companion object {
        const val BRI_PACKAGE = "id.co.bri.merchant"
        private const val DEDUPE_WINDOW_MS = 25_000L
        private val recentNotifications = LinkedHashMap<String, Long>()
    }
}
