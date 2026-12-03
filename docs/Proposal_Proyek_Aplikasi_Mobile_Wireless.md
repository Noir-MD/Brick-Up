# PROPOSAL PROYEK [NAMA MATA KULIAH]

## Rancang Bangun Aplikasi Android Brick Up untuk Pembatasan Aplikasi Berbasis Jadwal Istirahat dan Beacon BLE

**[Logo Universitas]**

Disusun oleh:

| Nama | NIM |
| :--- | :--- |
| Avicenna Al Ghifari Maljum Benamen | 240535605316 |
| Dakenza Choiruna Aqeelashafiq | 240535607597 |
| Rayhan Aditya | 240535603299 |

**Program Studi:** [Nama Program Studi]
**Fakultas:** [Nama Fakultas]
**Universitas:** [Nama Universitas]
**Kota:** [Kota]
**Tahun:** [Tahun]

# DAFTAR ISI

- [BAB I Pendahuluan](#bab-i-pendahuluan)
- [BAB II Metodologi](#bab-ii-metodologi)
- [BAB III Analisis dan Rancangan Sistem](#bab-iii-analisis-dan-rancangan-sistem)
- [BAB IV Hasil dan Pembahasan](#bab-iv-hasil-dan-pembahasan)
- [BAB V Kesimpulan](#bab-v-kesimpulan)
- [Daftar Pustaka](#daftar-pustaka)

# BAB I PENDAHULUAN

## 1.1 Latar Belakang

Smartphone memberi kemudahan untuk berkomunikasi, belajar, dan mengakses hiburan. Namun, kemudahan tersebut dapat menjadi distraksi ketika pengguna terus membuka aplikasi hiburan atau bermain gim menjelang waktu tidur. Kebiasaan menggunakan perangkat hingga larut malam berpotensi mengurangi waktu istirahat dan mengganggu rutinitas harian.

Pengaturan waktu layar pada perangkat dapat membantu mengelola penggunaan aplikasi, tetapi pengguna masih dapat mengabaikan atau menonaktifkan batasan tersebut. Oleh karena itu, diperlukan pendekatan yang membantu pengguna menjalankan aturan istirahat secara lebih konsisten. Proyek ini berangkat dari kebutuhan untuk membatasi aplikasi pilihan selama waktu istirahat, bukan dari hasil survei atau pengukuran terhadap kelompok pengguna tertentu.

Brick Up dirancang sebagai aplikasi pendamping istirahat yang menggabungkan jadwal dengan deteksi beacon Bluetooth Low Energy (BLE). Pengguna mengatur jadwal, memilih aplikasi yang ingin dibatasi, lalu memilih beacon sebagai acuan kedekatan. Aplikasi menggunakan kekuatan sinyal BLE (RSSI) untuk memperkirakan jarak. Karena RSSI dipengaruhi kondisi lingkungan, hasilnya merupakan perkiraan, bukan pengukuran jarak yang presisi. Pada Android, aplikasi terpilih ditangani melalui layanan Accessibility yang harus diaktifkan oleh pengguna.

Untuk menjawab kebutuhan tersebut, proyek ini mengembangkan Brick Up, aplikasi Android yang membantu pengguna membatasi aplikasi pilihan selama waktu istirahat dengan memanfaatkan beacon BLE.

## 1.2 Rumusan Masalah

1. Bagaimana merancang aplikasi Android Brick Up untuk mengatur jadwal istirahat dan aplikasi yang ingin dibatasi?
2. Bagaimana memanfaatkan beacon BLE sebagai acuan kedekatan dalam penerapan Brick Mode?
3. Bagaimana menguji fungsi aplikasi dan mengidentifikasi batasan penggunaannya?

## 1.3 Batasan Masalah

1. Aplikasi mobile dikembangkan untuk Android dengan versi minimum API 26.
2. Fitur yang dibahas meliputi pengaturan jadwal istirahat, pemindaian dan pemilihan beacon BLE, pengaturan radius, pemilihan aplikasi, dan pembatasan aplikasi melalui layanan Accessibility.
3. Radius deteksi dapat diatur pada rentang 2–5 meter. Perkiraan jarak menggunakan RSSI dan dapat berubah karena kondisi lingkungan.
4. Pengguna perlu memberikan izin yang diperlukan, termasuk izin Bluetooth dan notifikasi, serta mengaktifkan layanan Accessibility. Alarm tepat memerlukan izin khusus pada versi Android yang memintanya.
5. Aplikasi Android tidak mencakup akun, sinkronisasi cloud, pemblokiran situs, aplikasi iOS, maupun mekanisme anti-tamper. Prototipe Windows yang tersedia merupakan implementasi terpisah dan tidak termasuk dalam cakupan aplikasi mobile.

## 1.4 Tujuan

1. Merancang dan mengembangkan aplikasi Android Brick Up untuk mengatur jadwal istirahat dan aplikasi yang dibatasi.
2. Menerapkan pemindaian beacon BLE dan pengaturan radius sebagai acuan Brick Mode.
3. Menguji fungsi inti aplikasi serta menjelaskan batasan yang ditemukan pada pengujian.

## 1.5 Manfaat

Bagi penulis, proyek ini menjadi sarana menerapkan pemrograman Android, pengelolaan jadwal, layanan Accessibility, dan komunikasi BLE. Bagi institusi pendidikan, proyek ini dapat menjadi bahan pembelajaran dan referensi untuk pengembangan aplikasi mobile berbasis komunikasi nirkabel.

Bagi pengguna, Brick Up menyediakan cara untuk mengatur jadwal istirahat, memilih aplikasi yang ingin dibatasi, dan menghubungkan aturan tersebut dengan beacon BLE. Dampak aplikasi terhadap kualitas tidur maupun produktivitas belum diukur dan memerlukan evaluasi lebih lanjut.

# BAB II METODOLOGI

## 2.1 Metode Pengumpulan Data

Pengumpulan data dilakukan melalui studi pustaka dan pengamatan terhadap alur serta fitur prototipe Brick Up. Studi pustaka mencakup konsep pengembangan aplikasi Android, BLE, perkiraan jarak berbasis RSSI, dan layanan Accessibility. Pengamatan prototipe digunakan untuk mengidentifikasi kebutuhan, alur penggunaan, serta fungsi yang telah tersedia.

## 2.2 Metode Pengembangan Sistem

Metode pengembangan yang digunakan adalah **Prototyping**. Metode ini dipilih agar rancangan kebutuhan dan antarmuka dapat diwujudkan dalam prototipe, kemudian ditinjau dan diperbaiki berdasarkan hasil pengujian. Tahapannya meliputi identifikasi kebutuhan, perancangan awal, pembuatan prototipe, pengujian, dan penyempurnaan.

```mermaid
flowchart LR
    A[Identifikasi kebutuhan] --> B[Perancangan awal]
    B --> C[Pembuatan prototipe]
    C --> D[Pengujian]
    D --> E[Penyempurnaan]
    E --> C
```

**Gambar 2.1.** Tahapan metode Prototyping.

## 2.3 Alat dan Teknologi

- **Platform mobile:** Android, dengan minimum API 26, compile SDK 35, dan target SDK 35.
- **Bahasa pemrograman:** Java 17 untuk aplikasi Android.
- **Komunikasi nirkabel:** Bluetooth Low Energy (BLE) untuk memindai beacon; RSSI digunakan sebagai dasar perkiraan kedekatan.
- **Komponen Android:** SharedPreferences untuk menyimpan preferensi, layanan latar depan untuk pemantauan BLE, AlarmManager untuk jadwal, dan Accessibility Service untuk menangani aplikasi yang dipilih.
- **Prototipe desktop pendamping:** Python 3.10+, Bleak, HTML, CSS, dan JavaScript. Layanan berjalan secara lokal dan menyimpan data dalam format JSON.
- **Pengujian:** pytest untuk menguji modul Python pada prototipe desktop.
- **Dokumentasi visual:** diagram alur dan screenshot antarmuka Android.

## 2.4 Jadwal Kegiatan

Jadwal berikut merupakan rencana kegiatan selama enam minggu.

| No | Kegiatan | M1 | M2 | M3 | M4 | M5 | M6 |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| 1 | Studi pustaka dan analisis kebutuhan | X | X |  |  |  |  |
| 2 | Perancangan sistem dan antarmuka |  | X | X |  |  |  |
| 3 | Implementasi prototipe |  |  | X | X |  |  |
| 4 | Pengujian dan evaluasi |  |  |  | X | X |  |
| 5 | Penyusunan laporan dan presentasi |  |  |  |  | X | X |

# BAB III ANALISIS DAN RANCANGAN SISTEM

## 3.1 Analisis Kebutuhan

| Kode | Kebutuhan Fungsional | Aktor |
| :--- | :--- | :--- |
| F-01 | Pengguna dapat melihat status Brick Mode dan mengatur jadwal istirahat. | Pengguna |
| F-02 | Pengguna dapat memindai dan memilih beacon BLE. | Pengguna |
| F-03 | Pengguna dapat mengatur radius deteksi pada rentang 2–5 meter. | Pengguna |
| F-04 | Pengguna dapat memilih aplikasi yang akan dibatasi. | Pengguna |
| F-05 | Aplikasi dapat memantau beacon melalui layanan latar depan dengan notifikasi. | Sistem |
| F-06 | Layanan Accessibility menangani aplikasi yang dipilih ketika aturan pembatasan berlaku. | Sistem |

Kebutuhan nonfungsional meliputi kompatibilitas dengan Android API 26 atau lebih baru, penyimpanan preferensi secara lokal, serta penanganan izin Bluetooth, notifikasi, alarm, dan Accessibility. Pemantauan BLE memerlukan beacon dan Bluetooth yang aktif. Karena RSSI dipengaruhi dinding, orientasi perangkat, dan gangguan radio, perkiraan jarak dapat berbeda dari jarak sebenarnya. Layanan latar belakang juga dapat dihentikan oleh sistem operasi atau modifikasi dari produsen perangkat. Oleh sebab itu, aplikasi tidak menjamin pembatasan selalu aktif dan bukan mekanisme anti-tamper.

## 3.2 Arsitektur Sistem

```mermaid
flowchart LR
    U[Pengguna Android] --> A[Aplikasi Brick Up]
    A -->|Memindai BLE dan membaca RSSI| B[Beacon BLE, misalnya ESP32-C3]
    A --> P[Preferensi lokal]
    A --> S[Layanan jadwal dan pemantauan]
    S --> X[Accessibility Service]
    X --> AP[Aplikasi yang dipilih]

    W[Pengguna Windows] --> UI[Dashboard web]
    UI -->|HTTP lokal| PY[Agent Python]
    PY -->|BLE melalui Bleak| B
    PY --> J[Penyimpanan JSON lokal]
    PY --> PC[Aplikasi Windows dan Chrome terkelola]
```

**Gambar 3.1.** Arsitektur aplikasi Android dan prototipe desktop pendamping.

Pada aplikasi Android, pengguna mengatur jadwal, memilih aplikasi yang dibatasi, dan memilih beacon BLE. Aplikasi memantau beacon serta menggunakan layanan Accessibility untuk menangani aplikasi yang dipilih. Preferensi disimpan secara lokal; aplikasi tidak memerlukan server atau akun online.

Prototipe desktop Windows merupakan implementasi terpisah. Dashboard web berkomunikasi dengan agent Python melalui layanan HTTP lokal. Agent memantau beacon menggunakan Bleak, menyimpan data secara lokal, dan menangani aplikasi Windows yang dipilih. Penjagaan situs hanya berlaku pada jendela Chrome terkelola.

## 3.3 Rancangan Sistem

Alur penggunaan dimulai ketika pengguna mengatur jadwal istirahat dan memilih aplikasi yang ingin dibatasi. Selanjutnya, pengguna memberikan izin yang diperlukan, memindai beacon BLE, memilih beacon, dan mengatur radius. Saat Brick Mode berjalan, aplikasi memantau status beacon dan menerapkan pembatasan pada aplikasi yang telah dipilih sesuai aturan yang berlaku.

```mermaid
flowchart TD
    A[Buka aplikasi Brick Up] --> B[Atur jadwal istirahat]
    B --> C[Pilih aplikasi yang dibatasi]
    C --> D[Aktifkan izin Accessibility]
    D --> E[Pindai dan pilih beacon BLE]
    E --> F[Atur radius]
    F --> G[Mulai Brick Mode]
    G --> H[Pantau jadwal dan beacon]
    H --> I[Tangani aplikasi terpilih sesuai aturan]
    I --> H
```

**Gambar 3.2.** Alur penggunaan aplikasi Android Brick Up.

## 3.4 Rancangan Antarmuka

Antarmuka aplikasi terdiri atas tiga layar utama. Layar Beranda menampilkan status Brick Mode, jadwal, dan beacon terpilih. Layar Jadwal digunakan untuk mengatur waktu istirahat. Layar Blokir digunakan untuk memilih aplikasi yang akan dibatasi.

| Layar | Tampilan |
| :--- | :--- |
| Beranda | ![Beranda Android Brick Up](./screenshots/android-home.png) |
| Jadwal | ![Jadwal Android Brick Up](./screenshots/android-jadwal.png) |
| Blokir | ![Blokir Android Brick Up](./screenshots/android-blokir.png) |

**Gambar 3.3.** Tampilan aplikasi Android Brick Up.

# BAB IV HASIL DAN PEMBAHASAN

## 4.1 Hasil Implementasi

Prototipe Android Brick Up memiliki layar Beranda, Jadwal, dan Blokir. Fitur yang telah diimplementasikan mencakup pengaturan jadwal, pemindaian dan pemilihan beacon BLE, pengaturan radius, pemilihan aplikasi, serta layanan Accessibility untuk menangani aplikasi yang dipilih. Aplikasi ditujukan untuk Android API 26 atau lebih baru. Pengguna perlu memberikan izin yang diminta dan mengaktifkan layanan Accessibility agar fitur terkait dapat digunakan.

Proyek ini juga memiliki prototipe desktop Windows yang terdiri atas dashboard web dan agent Python. Prototipe tersebut dapat memantau BLE, mengelola daftar aplikasi dan situs, serta mengatur sesi melalui layanan lokal. Fitur desktop ini terpisah dari aplikasi Android dan tidak menyinkronkan data melalui cloud.

## 4.2 Pengujian Sistem

Pengujian unit dilakukan pada modul Python untuk pengelolaan sesi, pemantauan BLE berbasis RSSI, dan pembaruan aplikasi. Dari 27 pengujian otomatis yang dijalankan, seluruhnya lulus. Pengujian tersebut mencakup logika pada prototipe desktop; pengujian integrasi aplikasi Android dengan perangkat dan beacon fisik belum dilakukan.

| No | Fitur yang diuji | Hasil yang diharapkan | Status |
| :--- | :--- | :--- | :--- |
| 1 | Estimasi RSSI, kalibrasi, perubahan radius, dan sinyal beacon hilang | Status kedekatan sesuai skenario pengujian dan data tidak valid ditolak | Lulus |
| 2 | Mulai, berhenti, dan kedaluwarsa sesi istirahat | Status sesi berubah sesuai aturan dan sesi yang berakhir dibuka kembali | Lulus |
| 3 | Pemeriksaan rilis dan verifikasi checksum pembaruan | Kesalahan rilis atau checksum ditangani sesuai skenario pengujian | Lulus |
| 4 | Integrasi aplikasi Android, layanan Accessibility, dan beacon fisik | Fitur berjalan sesuai kebutuhan pada perangkat yang diuji | Belum diuji |

## 4.3 Pembahasan

Prototipe telah menerapkan fitur utama yang direncanakan, yaitu pengaturan jadwal istirahat, pemilihan aplikasi, dan pemantauan beacon BLE. Pengujian unit pada modul Python juga menunjukkan bahwa fungsi sesi, logika BLE, dan pembaruan berjalan sesuai skenario yang diuji. Dengan demikian, prototipe desktop telah melewati pengujian unit tersebut, sementara aplikasi Android masih memerlukan pengujian langsung pada perangkat.

Pengujian yang tersedia belum mengukur efektivitas Brick Up terhadap kebiasaan tidur pengguna dan belum mencakup variasi perangkat atau kondisi lingkungan. Perkiraan jarak BLE dapat berubah karena kondisi radio, sedangkan layanan Android dapat dihentikan oleh sistem atau dinonaktifkan pengguna. Selain itu, pembatasan aplikasi Android memerlukan izin Accessibility. Hal-hal tersebut menjadi batasan yang perlu diperhatikan pada pengembangan dan pengujian berikutnya.

# BAB V KESIMPULAN

1. Brick Up telah dikembangkan sebagai prototipe Android untuk mengatur jadwal istirahat, memilih aplikasi yang dibatasi, dan memantau beacon BLE.
2. Perkiraan kedekatan beacon menggunakan RSSI, sehingga hasilnya dipengaruhi kondisi lingkungan dan tidak menunjukkan jarak secara presisi.
3. Sebanyak 27 pengujian unit pada modul Python untuk sesi, BLE, dan pembaruan lulus. Pengujian aplikasi Android dengan perangkat dan beacon fisik masih diperlukan.
4. Brick Up menyediakan sarana untuk membantu pengguna menjalankan rutinitas istirahat, tetapi dampaknya terhadap kualitas tidur belum diukur.

# DAFTAR PUSTAKA

Brick Up. (t.t.). *Brick Up: Ide proyek* [Dokumen proyek].

Brick Up. (t.t.). *Brick Up: Rancangan teknis* [Dokumen proyek].

Brick Up. (t.t.). *Brick Up* [README proyek dan dokumentasi penggunaan].
