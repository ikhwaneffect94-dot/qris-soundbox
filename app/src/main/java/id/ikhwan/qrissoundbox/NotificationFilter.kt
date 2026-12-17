package id.ikhwan.qrissoundbox

import java.util.Locale

data class FilterResult(
    val accepted: Boolean,
    val reason: String,
    val speechText: String = ""
)

object NotificationFilter {
    private val amountPattern =
        Regex("""(?i)\bRp\.?\s*([0-9][0-9.,]*)""")

    private val promoPattern = Regex(
        """(?i)\b(promo|promosi|diskon|cashback|voucher|penawaran|hadiah|undian|campaign|survei|survey|newsletter|fitur baru|update aplikasi|produk baru)\b"""
    )

    private val nonQrisPaymentPattern = Regex(
        """(?i)\b(edc|kartu debit|kartu kredit|debit card|credit card|visa|mastercard)\b"""
    )

    private val successPattern = Regex(
        """(?i)(transaksi\s+masuk|pembayaran\s+(berhasil|sukses|diterima)|berhasil|sukses|success|diterima|approved|sales\s+success|payment\s+received)"""
    )

    private val transactionPattern = Regex(
        """(?i)\b(qris|transaksi|pembayaran|payment|sales)\b"""
    )

    fun evaluate(rawText: String, requireQris: Boolean = true): FilterResult {
        val text = rawText.trim()
        if (text.isBlank()) return FilterResult(false, "Notifikasi tidak memiliki teks.")

        if (promoPattern.containsMatchIn(text)) {
            return FilterResult(false, "Ditolak: terdeteksi kata promo/marketing.")
        }

        if (nonQrisPaymentPattern.containsMatchIn(text)) {
            return FilterResult(false, "Ditolak: notifikasi menyebut transaksi EDC/kartu.")
        }

        val amountMatch = amountPattern.find(text)
            ?: return FilterResult(false, "Ditolak: nominal Rupiah tidak ditemukan.")

        if (!transactionPattern.containsMatchIn(text)) {
            return FilterResult(false, "Ditolak: konteks transaksi/pembayaran tidak ditemukan.")
        }

        if (!successPattern.containsMatchIn(text)) {
            return FilterResult(false, "Ditolak: status berhasil/uang masuk tidak ditemukan.")
        }

        val hasQris = Regex("""(?i)\bQRIS\b""").containsMatchIn(text)
        if (requireQris && !hasQris) {
            return FilterResult(
                false,
                "Ditolak: teks tidak memuat kata QRIS (mode filter ketat aktif)."
            )
        }

        val amount = parseIndonesianAmount(amountMatch.groupValues[1])
            ?: return FilterResult(false, "Ditolak: nominal tidak dapat dibaca.")

        if (amount <= 0L) return FilterResult(false, "Ditolak: nominal harus lebih dari nol.")

        val amountWords = IndonesianNumberWords.toWords(amount)
        val speech = if (hasQris) {
            "Pembayaran QRIS sebesar $amountWords rupiah berhasil diterima."
        } else {
            "Transaksi masuk sebesar $amountWords rupiah berhasil diterima."
        }

        return FilterResult(true, "Pembayaran berhasil terdeteksi.", speech)
    }

    private fun parseIndonesianAmount(raw: String): Long? {
        var value = raw.replace(" ", "")
        if (value.contains('.') && value.contains(',')) {
            value = value.substringBefore(',').replace(".", "")
        } else if (value.contains(',')) {
            val decimalOrGroup = value.substringAfterLast(',')
            value = if (decimalOrGroup.length == 3) {
                value.replace(",", "")
            } else {
                value.substringBefore(',')
            }
        } else {
            value = value.replace(".", "")
        }
        val digits = value.filter { it.isDigit() }
        return digits.toLongOrNull()
    }
}

object IndonesianNumberWords {
    private val small = arrayOf(
        "nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh",
        "delapan", "sembilan", "sepuluh", "sebelas"
    )

    fun toWords(number: Long): String {
        if (number < 0L) return "minus " + toWords(-number)
        if (number < 12L) return small[number.toInt()]
        if (number < 20L) return toWords(number - 10L) + " belas"
        if (number < 100L) {
            val tens = number / 10L
            val rest = number % 10L
            return toWords(tens) + " puluh" + if (rest > 0L) " " + toWords(rest) else ""
        }
        if (number < 200L) {
            return "seratus" + if (number > 100L) " " + toWords(number - 100L) else ""
        }
        if (number < 1_000L) {
            val hundreds = number / 100L
            val rest = number % 100L
            return toWords(hundreds) + " ratus" + if (rest > 0L) " " + toWords(rest) else ""
        }
        if (number < 1_000_000L) {
            val thousands = number / 1_000L
            val rest = number % 1_000L
            val head = if (thousands == 1L) "seribu" else toWords(thousands) + " ribu"
            return head + if (rest > 0L) " " + toWords(rest) else ""
        }
        if (number < 1_000_000_000L) {
            val millions = number / 1_000_000L
            val rest = number % 1_000_000L
            return toWords(millions) + " juta" + if (rest > 0L) " " + toWords(rest) else ""
        }
        if (number < 1_000_000_000_000L) {
            val billions = number / 1_000_000_000L
            val rest = number % 1_000_000_000L
            return toWords(billions) + " miliar" + if (rest > 0L) " " + toWords(rest) else ""
        }
        val trillions = number / 1_000_000_000_000L
        val rest = number % 1_000_000_000_000L
        return toWords(trillions) + " triliun" + if (rest > 0L) " " + toWords(rest) else ""
    }
}
