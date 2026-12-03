# Brick Up - Technical Design

Nama Anggota:
- AVICENNA AL GHIFARI MALJUM BENAMEN - 240535605316
- DAKENZA CHOIRUNA AQEELASHAFIQ - 240535607597
- RAYHAN ADITYA - 240535603299

## 1. Tujuan dan Ruang Lingkup

Brick Up adalah aplikasi desktop Windows untuk membantu pengguna membatasi akses ke aplikasi dan situs ketika beacon BLE berada di dalam radius yang dikonfigurasi. ESP32-C3 berfungsi sebagai pemancar beacon; komputer Windows menjalankan pemindai BLE dan logika aplikasi.

## 2. Arsitektur Sistem

1. **Beacon ESP32-C3** menyiarkan iklan BLE yang dapat ditemukan oleh komputer.
2. **Layanan lokal Python** memakai Bleak untuk memindai beacon, menghitung perkiraan jarak, menyimpan status lokal, dan menjalankan aturan pemblokiran.
3. **Dashboard Brick Up** adalah antarmuka HTML, CSS, dan JavaScript yang disajikan oleh layanan lokal.
4. **Chrome terkelola** dibuka dengan profil khusus. URL Guard mengendalikan akses situs di profil tersebut; proses aplikasi yang dipilih ditangani oleh layanan Windows.
5. **Penyimpanan lokal** menyimpan daftar blokir dan status sesi pada direktori AppData pengguna.

Layanan HTTP hanya mengikat alamat loopback `127.0.0.1` pada port `8765`; dashboard dan layanan berjalan pada komputer yang sama.

## 3. Alur Deteksi BLE

1. ESP32-C3 menyiarkan iklan BLE.
2. Pemindai Bleak menerima RSSI dan menampilkan perangkat yang ditemukan agar pengguna dapat memilih beacon.
3. Aplikasi meratakan sampel RSSI menggunakan rata-rata hingga lima sampel, lalu memperkirakan jarak dengan model path loss log-distance. Eksponen path loss yang digunakan adalah `2.0`.
4. Radius deteksi dapat diatur dari 2 sampai 5 meter. Kalibrasi dilakukan dengan menempatkan beacon tepat pada batas radius yang dipilih.
5. Histeresis `0.3 m` dan konfirmasi selama `2 detik` mengurangi perubahan status akibat fluktuasi sinyal. Jika sinyal beacon hilang selama lebih dari `8 detik`, statusnya dianggap di luar radius.

RSSI hanya memberikan perkiraan jarak. Dinding, posisi beacon, perangkat Bluetooth, dan gangguan radio dapat mengubah hasil; pengukuran ini bukan ranging presisi.

## 4. Aturan dan Penegakan

Pengguna mengelola daftar aplikasi dan situs yang dibatasi serta pengaturan sesi dari dashboard. Status Brick Mode bergantung pada pengaturan sesi dan status beacon. Situs dibatasi pada profil Chrome terkelola, sedangkan aplikasi desktop yang dipilih dikendalikan melalui proses Windows.

Antarmuka menyediakan kontrol simulasi untuk demonstrasi.

## 5. Pembaruan dan Distribusi

Aplikasi Windows dikemas sebagai satu berkas executable menggunakan PyInstaller. Pengguna dapat memeriksa pembaruan secara manual dari GitHub Releases. Berkas pembaruan diverifikasi menggunakan SHA-256 sebelum helper mengganti executable yang sedang berjalan. Pembaruan memerlukan rilis yang tersedia di repositori dan tidak berjalan otomatis di latar belakang.

## 6. Batasan Implementasi

- Deteksi radius bergantung pada BLE dan sifat RSSI yang berubah-ubah.
- Pemblokiran situs berlaku pada Chrome terkelola, bukan seluruh browser.
- Aplikasi desktop hanya mendukung Windows; komputer memerlukan Bluetooth dan Chrome.
