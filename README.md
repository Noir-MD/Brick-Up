# Brick Up

Brick Up adalah prototipe pendamping istirahat yang memvisualisasikan rutinitas
malam, daftar aplikasi dan situs yang dibatasi, serta Brick Mode berbasis jadwal
tidur dan kedekatan dengan beacon.

## Fitur

- Jadwal tidur dan bangun dengan sesi Brick Mode harian di web dan Android
- Deteksi jarak fisik memakai beacon BLE (ESP32-C3) dengan estimasi RSSI dan
  kalibrasi batas radius
- Pemblokiran aplikasi Windows terpilih oleh agent lokal, dan aplikasi Android
  terpilih melalui layanan Accessibility
- Penjagaan situs pada jendela Chrome khusus Brick Up
- Simulasi Brick Mode untuk mencoba rutinitas tanpa beacon
- Pembaruan otomatis EXE dari GitHub Release dengan verifikasi SHA-256

## Daftar isi

- [Fitur](#fitur)
- [Tampilan](#tampilan)
- [Menjalankan prototipe Windows](#menjalankan-prototipe-windows)
- [Build Windows EXE](#build-windows-exe)
- [Aplikasi Android](#aplikasi-android)
- [Struktur proyek](#struktur-proyek)
- [Kontribusi](#kontribusi)
- [Pengujian](#pengujian)
- [Batasan prototipe](#batasan-prototipe)
- [Dokumen proyek](#dokumen-proyek)

## Tampilan

Dashboard web memakai navigasi sidebar pada layar lebar dan tab bawah pada
layar ponsel.

![Dashboard web pada desktop](./docs/screenshots/web-desktop.png)

<img src="./docs/screenshots/web-mobile.png" width="320" alt="Dashboard web pada ponsel">

Aplikasi Android memiliki tiga tampilan: Beranda, Jadwal, dan Blokir.

| Beranda | Jadwal | Blokir |
| --- | --- | --- |
| <img src="./docs/screenshots/android-home.png" width="260" alt="Beranda Android"> | <img src="./docs/screenshots/android-jadwal.png" width="260" alt="Jadwal Android"> | <img src="./docs/screenshots/android-blokir.png" width="260" alt="Blokir Android"> |

## Menjalankan prototipe Windows

Prototipe ini menggunakan agent lokal untuk mengelola daftar blokir dan menutup
aplikasi Windows terpilih selama simulasi. Situs dijaga pada jendela Chrome
khusus Brick Up. Jalankan pada Windows dengan Python 3.10+ dan Google Chrome:

```powershell
python -m pip install -r .\requirements.txt
python .\brick_up_server.py
```

Buka dashboard di jendela Chrome yang dibuat oleh agent. Tombol **Jam tidur
dimulai** menyimulasikan jadwal istirahat; deteksi radius menggunakan beacon BLE
yang dipilih dan tidak disimulasikan. Untuk deteksi fisik, pindai dan pilih
beacon BLE di kartu Brick. Pemblokiran dimulai saat sinyal menunjukkan beacon
berada di dalam radius. Atur jadwal, hari, dan radius melalui **Atur jadwal**;
durasi sesi dibatasi 15 menit sampai 12 jam.

Untuk memakai ESP32-C3, pastikan perangkat menyiarkan iklan BLE (advertisement),
tekan **Pindai beacon**, lalu pilih perangkatnya dari daftar. Pertahankan
pemindaian saat ingin Brick Up memantau jarak. Radius 2–5 meter pada pengaturan
menjadi ambang deteksi; estimasi jarak berasal dari RSSI dan dapat dikalibrasi
dengan menempatkan ESP32-C3 tepat pada jarak radius yang dipilih dari laptop,
lalu menekan **Kalibrasi batas**. Kalibrasi menyesuaikan ambang RSSI dengan
lingkungan setempat; ulangi jika posisi laptop atau beacon berubah. Estimasi
RSSI bersifat perkiraan dan dipengaruhi dinding,
orientasi antena, serta gangguan radio. Jika sinyal beacon yang dipilih hilang
lebih dari 8 detik, sistem menganggapnya di luar radius.

Tambahkan setidaknya satu aplikasi atau situs sebelum menjalankan simulasi.
Daftar aplikasi dapat diisi dari preset, aplikasi terpasang Windows, proses yang
sedang berjalan, atau dialog pilih file `.exe`. Data daftar blokir dan sesi
disimpan secara lokal di `%APPDATA%\InBlock` (atau `%LOCALAPPDATA%\InBlock`
sebagai fallback).

## Build Windows EXE

Di Windows, pasang dependensi build dan buat satu file executable:

```powershell
python -m pip install -r .\requirements-dev.txt
python -m PyInstaller --noconfirm .\brick_up.spec
```

File hasilnya ada di `.\dist\BrickUp.exe`. Jalankan EXE untuk membuka dashboard
di jendela Chrome terkelola. Chrome tetap harus terpasang, dan jendela terminal
tetap terbuka untuk menampilkan log agent. Buat checksum untuk dipasang bersama
EXE pada GitHub Release:

```powershell
$hash = (Get-FileHash .\dist\BrickUp.exe -Algorithm SHA256).Hash.ToLowerInvariant()
"$hash  BrickUp.exe" | Set-Content .\dist\BrickUp.exe.sha256 -Encoding ascii
```

## Aplikasi Android

Brick Up juga memiliki proyek Android native terpisah di `.\android`. APK hanya
berjalan pada Android; berkas Windows `.exe` tidak dapat dijalankan di ponsel,
dan belum ada aplikasi iOS. Aplikasi Android dapat memindai beacon BLE, membuat
jadwal harian, dan membatasi aplikasi yang dipilih melalui layanan Accessibility.

Build APK dari Windows dengan Android SDK, JDK 17, dan Gradle:

```powershell
cd .\android
.\gradlew.bat assembleDebug
```

APK hasil build lokal berada di `.\android\app\build\outputs\apk\debug\app-debug.apk`
dan hanya untuk pengujian, karena APK debug memuat flag
`android:debuggable`. Pada penggunaan pertama, izinkan Bluetooth dan notifikasi,
aktifkan alarm tepat untuk jadwal otomatis, dan aktifkan Brick Up pada
pengaturan Accessibility Android. Pilih aplikasi yang hendak dibatasi, pindai
lalu pilih beacon, dan atur radius. Aplikasi dibatasi hanya saat sesi aktif,
beacon terpilih terdeteksi, dan perkiraan jaraknya berada di dalam radius.
Tanpa beacon yang dipilih atau ketika sinyal hilang, aplikasi tidak dibatasi.

APK untuk dipasang di ponsel diambil dari halaman Releases, bukan dari build
lokal. Workflow **Build Android APK** menjalankan `assembleRelease` dengan
penanda tanganan kunci rilis dari Actions secrets, lalu mengunggah
`BrickUp.apk` ke rilis versi. Workflow yang sama dapat dijalankan manual dari
tab Actions dengan mengisi tag rilis tujuan.

Penanda tanganan memakai `BRICKUP_KEYSTORE_FILE`, `BRICKUP_KEYSTORE_PASSWORD`,
`BRICKUP_KEY_ALIAS`, dan `BRICKUP_KEY_PASSWORD`. `build.gradle.kts` hanya
mengaktifkan konfigurasi penanda tanganan itu bila berkas keystore tersedia,
sehingga `assembleDebug` di mesin pengembang tetap berjalan tanpa kunci apa pun.
Empat secrets Actions wajib ada agar build rilis dapat diunggah: keystore dalam
Base64, sandi keystore, alias kunci, dan sandi kunci.

Bila kunci penanda tangan lama hilang atau diganti, ponsel yang sudah memasang
APK lama tidak dapat menerima pembaruan bertumpuk dan harus menghapus aplikasi
terlebih dahulu.

Pemindaian BLE berjalan pada layanan latar depan dengan notifikasi. Android/OEM
dapat menghentikan layanan latar belakang; pengguna juga dapat mematikan izin
Accessibility, sehingga ini bukan penguncian anti-tamper. Pemblokiran hanya
menarget aplikasi yang dipilih, bukan situs web atau browser. Aplikasi Android
belum memiliki pembaruan otomatis.

### Rilis dan pembaruan manual

Repositori dan GitHub Releases harus publik agar aplikasi dapat memeriksa rilis
tanpa menyimpan token GitHub di dalam EXE. Versi aplikasi ada di
`APP_VERSION` pada `brick_up_update.py`; naikkan versinya sebelum setiap build.
Setelah perubahan dikomit dan didorong, buat lalu dorong tag stabil `vX.Y.Z`
yang lebih baru. GitHub Actions akan membangun EXE dan menerbitkan
`BrickUp.exe` beserta checksum SHA-256 secara otomatis.

Di aplikasi, pilih **Periksa pembaruan**. Brick Up akan meminta konfirmasi,
mengunduh EXE dari release terbaru, memverifikasi SHA-256, lalu menutup dan
membuka ulang aplikasi. Simpan `BrickUp.exe` di folder yang dapat ditulis oleh
akun pengguna; pembaruan tidak dapat mengganti EXE di folder terlindungi seperti
`Program Files` tanpa hak administrator.

## Struktur proyek

| Berkas | Peran |
| --- | --- |
| `brick_up.html`, `brick_up.css`, `brick_up.js` | Dashboard web satu halaman tanpa framework |
| `brick_up_server.py` | Melayani UI dan menjalankan agent desktop Windows |
| `brick_up_core.py` | Daftar blokir dan sesi tidur agent lokal |
| `brick_up_ble.py` | Pemindaian iklan BLE dan estimasi jarak beacon lewat RSSI |
| `brick_up_url_guard.py` | Menjaga jendela Chrome khusus dan menutupnya pada situs yang diblokir |
| `brick_up_update.py` | Pemeriksaan rilis GitHub dan penggantian EXE dengan verifikasi SHA-256 |
| `brick_up.spec` | Konfigurasi build PyInstaller |
| `tests/` | Unit test pytest |
| `android/` | Proyek Android native (Java, tanpa dependensi Material) |
| `.github/workflows/release-windows.yml` | Build dan rilis EXE otomatis saat tag `vX.Y.Z` didorong |
| `.github/workflows/release-android.yml` | Build APK rilis bertanda tangan dan unggahnya ke GitHub Releases |

## Kontribusi

Kerjakan setiap perubahan pada branch terpisah, lalu ajukan pull request ke
`main`. Hindari mendorong langsung ke `main`; satu PR sebaiknya membawa satu
perubahan yang fokus agar mudah direview.

## Pengujian

Pasang dependensi pengujian, lalu jalankan unit test Python:

```powershell
python -m pip install -r .\requirements-dev.txt
python -m pytest .\tests
```

Perubahan Android diverifikasi dengan build debug:

```powershell
cd .\android
.\gradlew.bat assembleDebug
```

## Batasan prototipe

- Jam tidur masih diaktifkan melalui tombol simulasi. Pemindaian BLE berjalan
  pada komputer Windows yang menjalankan agent (bukan ponsel), sehingga
  komputer tersebut memerlukan adaptor Bluetooth aktif dan berada dalam
  jangkauan beacon.
- Brick fisik, NFC, layanan mobile Android/iOS, akun, cloud, sinkronisasi,
  dan analitik belum tersedia.
- Pemantauan proses berjalan pada agent Windows. Pemantauan situs hanya berlaku
  di jendela Chrome khusus Brick Up; browser lain dan jendela Chrome biasa tidak
  dipantau.
- Ini bukan mekanisme anti-tamper: pengguna masih dapat menghentikan agent atau
  menjalankan aplikasi dengan hak administrator yang lebih tinggi.
- APK dipasang manual dari halaman Releases, bukan dari Google Play. Android
  dapat menampilkan peringatan Play Protect karena sumber penerbitnya tidak
  dikenal, dan izin Accessibility yang diminta aplikasi memperkuat peringatan
  tersebut. APK rilis sudah tidak membawa flag debuggable, tetapi peringatan
  tetap mungkin muncul dan pengguna harus memilih pemasangan lanjutan.

## Dokumen proyek

- [Ide Brick Up](./docs/Brick%20Up%20-%20Ide%20.md)
- [Rancangan Teknis](./docs/Brick%20Up%20-%20Technical%20Design.md)
- [Desain UI](./docs/Brick%20Up%20-%20UI%20Design.png)
