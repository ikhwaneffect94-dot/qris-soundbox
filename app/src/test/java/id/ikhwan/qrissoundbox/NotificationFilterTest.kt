package id.ikhwan.qrissoundbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {
    @Test
    fun acceptsSuccessfulQrisWithRupiahAmount() {
        val result = NotificationFilter.evaluate(
            "BRImerchant: Pembayaran QRIS berhasil diterima Rp50.000",
            true
        )
        assertTrue(result.accepted)
        assertEquals(
            "Pembayaran QRIS sebesar lima puluh ribu rupiah berhasil diterima.",
            result.speechText
        )
    }

    @Test
    fun rejectsPromotionalNotificationEvenWhenItContainsAmount() {
        val result = NotificationFilter.evaluate(
            "Promo QRIS cashback Rp50.000, transaksi berhasil",
            true
        )
        assertFalse(result.accepted)
    }

    @Test
    fun strictModeRejectsGenericIncomingTransactionWithoutQrisMarker() {
        val result = NotificationFilter.evaluate("Transaksi masuk, Rp50.000", true)
        assertFalse(result.accepted)
    }

    @Test
    fun optionalGenericModeAcceptsIncomingTransactionWithAmount() {
        val result = NotificationFilter.evaluate("Transaksi masuk, Rp50.000", false)
        assertTrue(result.accepted)
        assertEquals(
            "Transaksi masuk sebesar lima puluh ribu rupiah berhasil diterima.",
            result.speechText
        )
    }

    @Test
    fun rejectsEdcNotification() {
        val result = NotificationFilter.evaluate(
            "Transaksi EDC QRIS? kartu debit Rp50.000 berhasil",
            false
        )
        assertFalse(result.accepted)
    }


    @Test
    fun acceptsObservedBriMerchantPurchaseNotificationWhenQrisRequirementIsOff() {
        val result = NotificationFilter.evaluate(
            "BRI Merchant. 2026-12-17 17:54:04 - Halo Sobat BRI Merchant. " +
                "PENTOL KUAH DEPOT SINAR B. Jenis Transaksi PURCHASE sebesar Rp 30000 SUKSES. " +
                "Info lebih lanjut hubungi Call Center BRI 150017",
            false
        )
        assertTrue(result.accepted)
        assertEquals(
            "Transaksi masuk sebesar tiga puluh ribu rupiah berhasil diterima.",
            result.speechText
        )
    }

    @Test
    fun observedBriMerchantPurchaseIsRejectedWhenQrisRequirementIsOn() {
        val result = NotificationFilter.evaluate(
            "Jenis Transaksi PURCHASE sebesar Rp 30000 SUKSES",
            true
        )
        assertFalse(result.accepted)
    }

    @Test
    fun convertsLargeNominalsToIndonesianWords() {
        assertEquals("seratus ribu", IndonesianNumberWords.toWords(100_000))
        assertEquals("satu juta dua ratus ribu", IndonesianNumberWords.toWords(1_200_000))
    }
}
