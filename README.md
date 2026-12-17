# Angin Screen

Penerima AirPlay dan mikrofon nirkabel gratis serta open-source untuk Google TV dan Android TV.
Buka Angin Screen di TV, lalu pilih nama TV dari **Pusat Kontrol → Pencerminan Layar** di iPhone, iPad, atau Mac — atau buka tab **Mendengar** (*Listen*) untuk menjadikan ponsel sebagai mikrofon nirkabel ke speaker TV. Kedua perangkat harus berada di jaringan lokal yang sama.

## Tampilan di TV

| Beranda | Mendengar |
| :---: | :---: |
| ![Tab Beranda Angin Screen](docs/assets/screenshots/tv-beranda.png) | ![Tab Mendengar sebelum mulai](docs/assets/screenshots/tv-mendengar-idle.png) |
| **Sesi Mendengar Aktif (QR HTTPS & PIN)** | **Popup Panduan (QR Sertifikat & Blur)** |
| ![Sesi Mendengar aktif](docs/assets/screenshots/tv-mendengar-aktif.png) | ![Popup Panduan sertifikat](docs/assets/screenshots/tv-mendengar-panduan.png) |

## Pasang langsung dari TV

1. Buka browser di TV yang bisa mengunduh APK, misalnya [Downloader by AFTVnews](https://play.google.com/store/apps/details?id=com.esaba.downloader).
2. Buka `ahyaniayas.github.io/angin-screen`, lalu pilih **Unduh APK**.
3. Buka file yang diunduh. Jika Android meminta izin, beri izin pemasangan ke aplikasi yang membuka APK. Setelah terpasang, buka Angin Screen. Pembaruan berikutnya dapat diunduh langsung dari menu **Pengaturan → Cek pembaruan** di dalam aplikasi.

[Unduh APK terbaru](https://github.com/ahyaniayas/angin-screen/releases/latest/download/angin-screen.apk) · [Situs panduan](https://ahyaniayas.github.io/angin-screen/) · [Rilis dan kode sumber](https://github.com/ahyaniayas/angin-screen/releases)

APK universal ini menargetkan Google TV dan Android TV berbasis Android 6.0/API 23 ke atas, dengan ABI ARM 32-bit, ARM 64-bit, dan x86-64. Kecocokan decoding dan jaringan bergantung pada perangkat. Video yang dilindungi DRM dan pencerminan Miracast tidak didukung.

## Gunakan Pencerminan AirPlay

- Penerima aktif otomatis saat aplikasi dibuka. Pilih **Angin Screen** di daftar **Pencerminan Layar**, lalu masukkan PIN yang tampil di TV jika diminta.
- Gunakan remote TV untuk menjeda penerima, mengganti nama TV, atau memilih preset kualitas pencerminan (**Lancar**, **Standar**, **Kualitas**) di **Pengaturan** (untuk input teks, tekan tombol **OK** pada remote terlebih dahulu untuk memunculkan keyboard).
- Aktifkan pintasan **Latensi rendah** di tab **Beranda** (atau **Mode latensi rendah** di **Pengaturan**) untuk memperkecil buffer audio dan memacu dekoder video pada jaringan Wi-Fi yang stabil.
- Aktifkan pintasan **Latar belakang** (*Run in background*) di tab **Beranda** atau **Mendengar** agar penerima AirPlay maupun mikrofon Mendengar tetap berjalan saat berpindah ke aplikasi TV lain.
- Jika TV tidak muncul, periksa jaringan kedua perangkat. Jaringan tamu atau konfigurasi router yang mengisolasi perangkat dapat memblokir penemuan TV.

## Mode Mendengar (Listen)

Angin Screen menjalankan server HTTPS dan WebSocket (`wss://`) berlatensi rendah langsung di TV saat **Mulai** ditekan pada tab **Mendengar** (*Listen*). Sambungkan TV dan perangkat pengirim ke jaringan lokal yang sama.

1. Buka tab **Mendengar** di TV, lalu pilih **Mulai**.
2. Saat pertama kali memakai perangkat pengirim, pilih tombol **Panduan** di TV lalu pindai kode QR sertifikat atau buka alamat HTTP pengaturan yang tampil di popup tersebut lewat Safari. Unduh profil iPhone/iPad (`.mobileconfig`) atau sertifikat Mac (`.cer`).
3. Di iPhone/iPad, pasang profil dari **Pengaturan → Profil Diunduh**. Buka **Pengaturan → Umum → Mengenai → Pengaturan Kepercayaan Sertifikat**, lalu aktifkan kepercayaan penuh untuk **Angin Screen Listen**. Di Mac, tambahkan sertifikat ke **Akses Rantai Kunci** dan percayai untuk SSL. Lakukan ini hanya untuk TV milikmu di jaringan tepercaya. [Panduan sertifikat Apple](https://support.apple.com/en-us/102390)
4. Tutup popup Panduan, pindai kode QR HTTPS di layar utama TV atau buka alamat **HTTPS** yang ditampilkan lalu masukkan PIN enam digit. Ketuk tombol mikrofon di browser dan beri izin mikrofon. Halaman web dilengkapi sakelar **Peredam gema** (bisa dimatikan untuk latensi paling tipis) serta **Layar tetap menyala** (*Wake Lock*) dan peredupan layar otomatis untuk menghemat baterai selama berbicara.

Satu sesi berlangsung hingga 30 menit dan menerima satu mikrofon pada satu waktu. Audio diputar langsung di TV lewat jaringan lokal tanpa disimpan. **Hentikan** menutup server lokal dan membatalkan PIN serta QR. Jika sesi TV telah berakhir, halaman web menyediakan tombol **Keluar sesi ini dan hubungkan ulang**. Untuk mencoba bersamaan dengan AirPlay atau aplikasi TV lain, nyalakan pintasan **Latar belakang**.

Sertifikat lokal disimpan di TV. Jika penyimpanan Angin Screen dihapus atau aplikasi dipasang ulang, buang profil Listen lama di perangkat pengirim dan pasang profil baru dari TV.

## Bangun dari sumber

Gunakan JDK 21, SDK Android 37.0, Build Tools 36.0.0, NDK 27.0.12077973, CMake 3.22.1, dan Git. Build native memerlukan Python 3, Perl, patch, dan make.

```sh
git submodule update --init --recursive
./gradlew :app:assembleDebug
```

Arsip `angin-screen-source.tar.gz` di setiap rilis sudah menyertakan sumber native dari semua submodule beserta arsip OpenSSL 3.4.4. Langsung jalankan Gradle setelah mengekstraknya. Gradle tetap mengambil dependensi Android dari repositori Maven yang tercantum di proyek.

### Buat rilis

Bangun APK release, tandatangani dengan kunci rilis Angin Screen, lalu pasangkan APK dan arsip sumber dari commit yang sama di GitHub Releases. Pertahankan nama aset `angin-screen.apk` agar tautan TV tetap berfungsi.

```sh
./gradlew :app:assembleRelease
# Ekspor ANDROID_HOME, ANGIN_KEYSTORE, dan ANGIN_KEYSTORE_PASSWORD.
./scripts/sign-release.sh
./scripts/package-source.sh dist/angin-screen-source.tar.gz
```

## Lisensi

[GNU GPL v3](LICENSE). Angin Screen adalah turunan [Android AirPlay Server](https://github.com/jqssun/android-airplay-server) karya jqssun dan para kontributor, berdasarkan commit `a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea`. Turunan ini dimodifikasi pada 10 Desember 2026. Receiver menggunakan [UxPlay](https://github.com/FDH2/UxPlay). Kredit upstream juga mencakup [FFmpeg](https://ffmpeg.org/) dan [Next Player](https://github.com/anilbeesetti/nextplayer).

Angin Screen adalah proyek independen tanpa afiliasi dengan Apple.
