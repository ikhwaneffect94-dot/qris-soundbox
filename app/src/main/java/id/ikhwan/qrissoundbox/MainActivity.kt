package id.ikhwan.qrissoundbox

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var apiInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var voiceInput: EditText
    private lateinit var strictQris: CheckBox
    private lateinit var sampleInput: EditText
    private lateinit var statusView: TextView
    private lateinit var activityView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
            setBackgroundColor(Color.rgb(245, 248, 246))
        }
        scroll.addView(page)
        setContentView(scroll)

        addText(page, "QRIS Soundbox", 26f, Color.rgb(16, 62, 48), true)
        addText(
            page,
            "Pembaca notifikasi pembayaran QRIS BRImerchant",
            14f,
            Color.DKGRAY,
            false
        )

        statusView = addText(page, "Memeriksa akses notifikasi...", 14f, Color.BLACK, true)
        activityView = addText(page, AppConfig.lastEvent(this), 13f, Color.DKGRAY, false)

        addText(page, "1. Koneksi Soundbox", 18f, Color.rgb(16, 62, 48), true)
        apiInput = addField(
            page,
            "URL Cloudflare Worker",
            AppConfig.apiUrl(this),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        tokenInput = addField(
            page,
            "DEVICE_TOKEN",
            AppConfig.token(this),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        voiceInput = addField(
            page,
            "ElevenLabs Voice ID",
            AppConfig.voiceId(this),
            InputType.TYPE_CLASS_TEXT
        )
        addText(
            page,
            "Gunakan Voice ID yang sama dengan pilihan suara pada panel web ElevenLabs. " +
                "DEVICE_TOKEN disimpan terenkripsi menggunakan Android Keystore.",
            12f,
            Color.GRAY,
            false
        )

        addButton(page, "Simpan pengaturan") { saveSettings() }
        addButton(page, "Tes koneksi Cloudflare") { testServer() }

        addText(page, "2. Filter notifikasi", 18f, Color.rgb(16, 62, 48), true)
        strictQris = CheckBox(this).apply {
            text = "Wajib ada kata QRIS (filter paling ketat)"
            isChecked = AppConfig.requireQris(this@MainActivity)
            setTextColor(Color.DKGRAY)
        }
        page.addView(strictQris)
        addText(
            page,
            "Aktif secara default. Jika teks notifikasi BRImerchant hanya berbunyi " +
                "\"Transaksi masuk, Rp50.000\" tanpa kata QRIS, mode ketat akan menolaknya. " +
                "Mematikan opsi ini dapat meloloskan transaksi EDC bila EDC juga digunakan.",
            12f,
            Color.GRAY,
            false
        )

        sampleInput = addField(
            page,
            "Tempel contoh teks notifikasi di sini untuk menguji filter (lokal saja)",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        ).apply {
            minLines = 3
            maxLines = 5
            isSingleLine = false
        }
        addButton(page, "Uji filter notifikasi") { testFilter() }
        addButton(page, "Kirim contoh ke Soundbox") { sendSampleToSoundbox() }
        addText(
            page,
            "Uji filter hanya memeriksa teks di HP. Tombol Kirim contoh benar-benar mengirim " +
                "pesan ke Cloudflare agar ESP8266 dapat mengambil dan memutarnya.",
            12f,
            Color.GRAY,
            false
        )

        addText(page, "3. Akses notifikasi Android", 18f, Color.rgb(16, 62, 48), true)
        addButton(page, "Aktifkan akses notifikasi") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        addText(
            page,
            "Di halaman Android, aktifkan QRIS Soundbox pada daftar Notification access. " +
                "Aplikasi hanya memproses notifikasi dari package BRImerchant.",
            12f,
            Color.GRAY,
            false
        )

        addText(page, "Aktivitas terakhir", 18f, Color.rgb(16, 62, 48), true)
        addButton(page, "Perbarui status") { refreshStatus() }
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::statusView.isInitialized) refreshStatus()
    }

    private fun saveSettings() {
        val api = apiInput.text.toString().trim()
        val token = tokenInput.text.toString().trim()
        val voice = voiceInput.text.toString().trim()

        if (!api.startsWith("https://")) {
            statusView.text = "URL Worker harus menggunakan HTTPS."
            return
        }
        if (token.isBlank()) {
            statusView.text = "DEVICE_TOKEN belum diisi."
            return
        }
        if (voice.isBlank()) {
            statusView.text = "Voice ID belum diisi."
            return
        }

        AppConfig.save(this, api, token, voice, strictQris.isChecked)
        statusView.text = "Pengaturan tersimpan. Token perangkat dienkripsi di penyimpanan aplikasi."
        activityView.text = AppConfig.lastEvent(this)
    }

    private fun testServer() {
        saveSettings()
        val token = tokenInput.text.toString().trim()
        val base = apiInput.text.toString().trim().trimEnd('/')
        if (token.isBlank() || !base.startsWith("https://")) return

        statusView.text = "Menguji koneksi Worker..."
        Thread {
            val result = try {
                val health = get("$base/health", null)
                val history = get("$base/api/history", token)
                "Health HTTP " + health.first + " | Auth API HTTP " + history.first +
                    if (history.first == 200) "\nCloudflare dan DEVICE_TOKEN cocok."
                    else "\nPeriksa DEVICE_TOKEN atau endpoint Worker."
            } catch (error: Exception) {
                "Tes koneksi gagal: " + (error.message ?: error.javaClass.simpleName)
            }
            runOnUiThread {
                statusView.text = result
            }
        }.start()
    }

    private fun get(url: String, token: String?): Pair<Int, String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer " + token)
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Pair(code, body)
        } finally {
            connection.disconnect()
        }
    }

    private fun testFilter() {
        val result = NotificationFilter.evaluate(
            sampleInput.text.toString(),
            strictQris.isChecked
        )
        statusView.text = if (result.accepted) {
            result.reason + "\nContoh suara: " + result.speechText
        } else {
            result.reason
        }
    }


    private fun sendSampleToSoundbox() {
        val sample = sampleInput.text.toString()
        val filtered = NotificationFilter.evaluate(sample, strictQris.isChecked)
        if (!filtered.accepted) {
            statusView.text = "Contoh tidak dikirim: " + filtered.reason
            return
        }

        val api = apiInput.text.toString().trim().trimEnd('/')
        val token = tokenInput.text.toString().trim()
        val voice = voiceInput.text.toString().trim()
        if (!api.startsWith("https://")) {
            statusView.text = "URL Worker harus menggunakan HTTPS."
            return
        }
        if (token.isBlank()) {
            statusView.text = "DEVICE_TOKEN belum diisi."
            return
        }
        if (voice.isBlank()) {
            statusView.text = "ElevenLabs Voice ID belum diisi."
            return
        }

        // Store the selected filter mode for the live notification listener too.
        AppConfig.save(this, api, token, voice, strictQris.isChecked)
        statusView.text = "Mengirim contoh ke Cloudflare..."
        Thread {
            var connection: HttpURLConnection? = null
            val resultText = try {
                connection = (URL(api + "/api/message").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer " + token)
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                val body = JSONObject()
                    .put("message", filtered.speechText)
                    .put("voice_id", voice)
                    .toString()
                    .toByteArray(StandardCharsets.UTF_8)
                connection.outputStream.use { it.write(body) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) {
                    "Contoh terkirim ke Worker (HTTP $code).\n$response\n" +
                        "ESP8266 sekarang harus mengambil antrean. Periksa Serial Monitor."
                } else {
                    "Worker menolak contoh (HTTP $code).\n$response"
                }
            } catch (error: Exception) {
                "Gagal mengirim contoh: " + (error.message ?: error.javaClass.simpleName)
            } finally {
                connection?.disconnect()
            }
            runOnUiThread { statusView.text = resultText }
        }.start()
    }

    private fun refreshStatus() {
        val component = ComponentName(this, BriNotificationListenerService::class.java)
        val enabledList = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val enabled = enabledList.contains(component.flattenToString())

        statusView.text = if (enabled) {
            "Akses notifikasi: AKTIF"
        } else {
            "Akses notifikasi: BELUM AKTIF. Tekan tombol Aktifkan akses notifikasi."
        }
        activityView.text = AppConfig.lastEvent(this)
    }

    private fun addText(
        parent: LinearLayout,
        value: String,
        size: Float,
        color: Int,
        bold: Boolean
    ): TextView {
        val view = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(8))
        }
        parent.addView(
            view,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        return view
    }

    private fun addField(
        parent: LinearLayout,
        hint: String,
        value: String,
        inputType: Int
    ): EditText {
        val field = EditText(this).apply {
            this.hint = hint
            setText(value)
            this.inputType = inputType
            textSize = 14f
            setTextColor(Color.rgb(25, 35, 30))
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.bottomMargin = dp(8)
        parent.addView(field, params)
        return field
    }

    private fun addButton(parent: LinearLayout, text: String, action: () -> Unit) {
        val button = Button(this).apply {
            this.text = text
            setOnClickListener { action() }
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = dp(5)
        params.bottomMargin = dp(5)
        parent.addView(button, params)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
