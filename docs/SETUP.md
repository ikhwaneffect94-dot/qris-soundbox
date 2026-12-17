# QRIS Soundbox Android - Panduan

## Fungsi

Aplikasi Android ini membaca notifikasi sistem yang berasal dari aplikasi BRImerchant, lalu hanya mengantrekan teks pengumuman untuk notifikasi yang lolos filter pembayaran.

Package BRImerchant yang dipantau: id.co.bri.merchant.

Aplikasi tidak membaca database internal BRImerchant dan tidak mengakses rekening atau API bank. Sumber datanya hanya teks yang memang ditampilkan pada notifikasi Android.

## Konfigurasi pertama

1. Pasang APK dari GitHub Actions artifact.
2. Buka QRIS Soundbox.
3. Isi URL Worker: https://qris-soundbox-api.ikhwaneffect97.workers.dev
4. Isi DEVICE_TOKEN yang sama dengan Secret DEVICE_TOKEN di Cloudflare Worker.
5. Isi ElevenLabs Voice ID yang digunakan pada panel web.
6. Tekan Simpan pengaturan.
7. Tekan Tes koneksi Cloudflare. Health dan API history seharusnya merespons HTTP 200.
8. Tekan Aktifkan akses notifikasi.
9. Android akan membuka Notification access. Aktifkan QRIS Soundbox.
10. Pastikan aplikasi BRImerchant tetap mengirim notifikasi transaksi dan izin notifikasinya tidak diblokir.

Token perangkat disimpan menggunakan AES-GCM dengan kunci Android Keystore. Token tidak ditanam dalam APK.

## Filter transaksi

Mode awal adalah filter QRIS ketat. Notifikasi hanya diteruskan jika:
- berasal dari package BRImerchant yang tepat;
- mengandung kata QRIS;
- mengandung nominal Rupiah seperti Rp50.000;
- mengandung konteks transaksi/pembayaran;
- mengandung petunjuk transaksi berhasil atau uang masuk;
- tidak mengandung indikator promosi;
- tidak secara eksplisit menyebut EDC/kartu.

Notifikasi promo, cashback, diskon, voucher, penawaran, dan informasi pemasaran ditolak secara lokal dan tidak dikirim ke Worker.

### Penting tentang format notifikasi BRImerchant

Contoh notifikasi yang dipublikasikan BRI adalah "Transaksi masuk, Rp50.000". Contoh generik seperti itu tidak selalu memuat kata QRIS. Bila notifikasi di perangkat pengguna memang tidak menyebut QRIS, filter ketat akan menolaknya.

Pengguna dapat mematikan opsi "Wajib ada kata QRIS" agar pola "Transaksi masuk" dengan nominal dapat diterima. Namun, BRImerchant juga menampilkan notifikasi transaksi EDC. Jika notifikasi generik tidak menyebut metode pembayaran, aplikasi tidak dapat memastikan transaksi tersebut QRIS atau EDC hanya dari teks notifikasi. Jangan matikan filter ketat jika akun/perangkat juga dipakai menerima transaksi EDC dan notifikasinya tidak membedakan metode.

Gunakan bagian "Uji filter notifikasi" untuk menguji teks contoh secara lokal sebelum mengubah mode.

## Teks yang dikirim

Aplikasi tidak mengirim seluruh notifikasi mentah. Bila lolos filter, aplikasi membuat teks ringkas seperti:

"Pembayaran QRIS sebesar lima puluh ribu rupiah berhasil diterima."

Teks dikirim ke Cloudflare Worker melalui POST /api/message menggunakan Authorization Bearer DEVICE_TOKEN dan voice_id. Worker yang sudah ada akan memasukkannya ke antrean D1 untuk diproses oleh ESP8266 dan ElevenLabs.

## Privasi dan keamanan

- Notification access adalah izin sensitif Android karena sistem mengizinkan aplikasi membaca notifikasi.
- Aplikasi ini memeriksa package sumber dan hanya memproses id.co.bri.merchant.
- Hanya pesan yang lolos filter dikirim ke Worker.
- Notifikasi yang ditolak hanya dicatat sebagai alasan singkat secara lokal.
- DEVICE_TOKEN dienkripsi menggunakan Android Keystore.
- Jangan membagikan DEVICE_TOKEN atau memasukkannya ke source code.
- Pengguna dapat mencabut Notification access kapan saja melalui pengaturan Android.

## Batasan

- Aplikasi hanya dapat membaca notifikasi yang benar-benar diposting oleh Android. Jika BRImerchant hanya mengucapkan suara di dalam aplikasi tanpa mem-posting notifikasi sistem, event tersebut tidak dapat dibaca oleh NotificationListenerService.
- Jika BRImerchant menyembunyikan nominal atau isi notifikasi, filter akan menolak notifikasi tersebut.
- BRI dapat mengubah format notifikasi pada pembaruan aplikasi. Filter perlu dievaluasi ulang jika struktur teks berubah.
- Aplikasi tidak memverifikasi saldo atau settlement rekening. Status yang diteruskan adalah status sukses yang tertulis pada notifikasi BRImerchant.
- Notifikasi asli BRImerchant tetap berjalan. Aplikasi ini tidak mematikan atau mengganti suara notifikasi asli.

## Build APK melalui GitHub Actions

Workflow berada di .github/workflows/build-apk.yml.

Setiap push ke main atau pemicu manual akan:
1. Menjalankan unit test filter.
2. Menjalankan Gradle assembleDebug.
3. Mengunggah app-debug.apk sebagai artifact bernama qris-soundbox-debug-apk.

Unduh artifact dari tab Actions pada repository. APK debug ditandatangani dengan debug key untuk pengujian/sideload, bukan untuk publikasi Play Store.
