# Angin Screen

Penerima AirPlay gratis dan open-source untuk Google TV dan Android TV.
Buka Angin Screen di TV, lalu pilih nama TV dari **Pusat Kontrol → Pencerminan Layar** di iPhone, iPad, atau Mac. Kedua perangkat harus berada di jaringan lokal yang sama.

## Pasang langsung dari TV

1. Buka browser di TV yang bisa mengunduh APK, misalnya [Downloader by AFTVnews](https://play.google.com/store/apps/details?id=com.esaba.downloader).
2. Buka `ahyaniayas.github.io/angin-screen`, lalu pilih **Unduh APK**.
3. Buka file yang diunduh. Jika Android meminta izin, beri izin pemasangan ke aplikasi yang membuka APK. Setelah terpasang, buka Angin Screen.

[Unduh APK terbaru](https://github.com/ahyaniayas/angin-screen/releases/latest/download/angin-screen.apk) · [Rilis dan kode sumber](https://github.com/ahyaniayas/angin-screen/releases)

APK universal ini menargetkan Google TV dan Android TV berbasis Android 6.0/API 23 ke atas, dengan ABI ARM 32-bit, ARM 64-bit, dan x86-64. Kecocokan decoding dan jaringan bergantung pada perangkat. Video yang dilindungi DRM tidak didukung.

## Gunakan

- Penerima aktif saat aplikasi dibuka. Pilih **Angin Screen** di daftar **Pencerminan Layar**, lalu masukkan PIN yang tampil di TV jika diminta.
- Gunakan remote TV untuk menjeda penerima atau mengganti namanya lewat **Pengaturan**.
- Mirroring memakai decoder video Android dan menyertakan audio. Layar mengikuti rasio konten sumber.
- Jika TV tidak muncul, periksa jaringan kedua perangkat. Jaringan tamu atau konfigurasi router yang mengisolasi perangkat dapat memblokir penemuan TV.

## Uji Mendengar (Listen)

Angin Screen menjalankan server HTTPS di TV saat **Mulai** ditekan pada tab **Mendengar** (*Listen*). Sambungkan TV dan perangkat pengirim ke jaringan lokal yang sama.

1. Buka tab **Mendengar** di TV, lalu pilih **Mulai**.
2. Saat pertama kali memakai perangkat pengirim, pilih **Panduan** di TV lalu buka alamat HTTP pengaturan yang tertera di sana lewat Safari. Unduh profil iPhone/iPad atau sertifikat Mac dari halaman itu.
3. Di iPhone/iPad, pasang profil dari Pengaturan. Buka **Umum → Mengenai → Pengaturan Kepercayaan Sertifikat**, lalu aktifkan kepercayaan penuh untuk **Angin Screen Listen**. Di Mac, tambahkan sertifikat ke **Akses Rantai Kunci** dan percayai untuk SSL. Lakukan ini hanya untuk TV milikmu di jaringan tepercaya. [Panduan sertifikat Apple](https://support.apple.com/en-us/102390)
4. Pindai kode QR HTTPS di TV atau buka alamat **HTTPS** yang ditampilkan dan masukkan PIN enam digit. Ketuk mikrofon atau **Mulai bicara** di browser dan beri izin mikrofon. Halaman web otomatis menjaga layar tetap menyala dan meredupkannya untuk menghemat baterai selama berbicara.

Satu sesi berlangsung hingga 30 menit dan menerima satu mikrofon pada satu waktu. Audio diputar di TV lewat jaringan lokal tanpa disimpan. **Hentikan** menutup server lokal dan membatalkan PIN serta QR. Untuk mencoba bersamaan dengan AirPlay, cerminkan layar Mac dan gunakan iPhone sebagai mikrofon.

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
