# INDOKANSEN - Pemesanan Tiket Kereta Cepat (JavaFX + FXML + PostgreSQL)

## Struktur folder

```
INDOKANSEN/
├── schema.sql                         skema + data contoh PostgreSQL
├── lib/                               postgresql-xx.jar (taruh sendiri)
└── src/
    ├── App.java                       titik masuk (launcher)
    ├── main/
    │   ├── resources/view/
    │   │   ├── dashboard.fxml         susunan tampilan (bisa dibuka di Scene Builder)
    │   │   └── dashboard.css          gaya tampilan
    │   └── java/
    │       ├── model/        TiketIndoKansen, InformasiKeberangkatan, IdentitasPenumpang,
    │       │                 Harga, QRCode, CetakTiket, Pemesanan   (sesuai class diagram, tidak diubah)
    │       ├── database/     PostgreSQLConnection                   (tidak diubah)
    │       ├── controller/   PemesananController                    (tidak diubah)
    │       │                 DashboardController                    (BARU: controller @FXML)
    │       └── view/         Dashboard (pemuat FXML + renderTiket), Main (uji konsol)
```

Alur: `App` -> `Dashboard.start()` -> `FXMLLoader` memuat `dashboard.fxml`
-> FXML membuat `DashboardController` (`fx:controller`) -> memanggil `PemesananController` (database).

## Menjalankan

1. Siapkan database: `psql -U Norwin -d IndoKansen -f schema.sql`
2. VS Code: set environment variable `PATH_TO_FX` ke folder `lib` JavaFX SDK, lalu jalankan konfigurasi **App**
   (`.vscode/launch.json`). VS Code otomatis menyalin isi `src/main/resources` ke `bin`.
3. Command line (dari folder `INDOKANSEN`):
   ```
   javac --module-path $PATH_TO_FX --add-modules javafx.controls,javafx.fxml,javafx.swing -cp "lib/*" -d bin $(find src -name "*.java")
   java  --module-path $PATH_TO_FX --add-modules javafx.controls,javafx.fxml,javafx.swing -cp "bin:src:lib/*" App
   ```
   (Windows: pakai `;` sebagai pemisah classpath. Folder `src` ikut di classpath supaya `.fxml` terbaca.)

## Catatan FXML

- FXML dimuat dengan path relatif dari root classpath, bukan path komputer:
  `Dashboard.class.getResource("/main/resources/view/dashboard.fxml")`.
  CSS dimuat dari FXML (`stylesheets="@dashboard.css"`, relatif terhadap file FXML).
- `Location is not set` berarti `src/main/resources` belum ikut ke `bin`/classpath.
- Di dalam komentar XML (`<!-- ... -->`) tanda `--` tidak boleh dipakai.
- Tombol kursi dibuat oleh `DashboardController.bangunPetaKursi()`; di FXML hanya ada wadahnya (`GridPane fx:id="petaKursi"`).


## Alur aplikasi (gerbang, Admin, Pembeli)

1. **Gerbang** (`gerbang.fxml`): pilih **Admin** atau **Pembeli**.
2. **Admin** (`admin.fxml` + `AdminController` + `JadwalController`): form jadwal (nomor kereta, asal, tujuan,
   tanggal, jam berangkat, jam sampai, harga per kelas), tombol **Insert Data / Update Data / Hapus Data**,
   tabel jadwal dari PostgreSQL. **Total pemesanan & total pendapatan hanya tampil di sini.**
3. **Pembeli** (`dashboard.fxml` + `DashboardController`): pesan tiket, e-ticket, riwayat.
   Total pendapatan tidak ditampilkan ke pembeli.

File FXML/CSS ada di `src/main/resources/view/`: `gerbang.fxml`, `admin.fxml`, `dashboard.fxml`, `dashboard.css`.
Class diagram (7 class di package `model`) tidak diubah.


## Revisi demo: struktur per class (DAO + FXML + Controller + Tabel)

| Class model | FXML (`resources/view`) | Controller UI (`controller`) | DAO (`database`) | Tabel PostgreSQL |
|---|---|---|---|---|
| `TiketIndoKansen` (abstract) | - | - | `TiketIndoKansenDAO` | `tiket_indokansen` (kode_tiket, kode_booking) |
| `InformasiKeberangkatan` | `informasi_keberangkatan.fxml` | `InformasiKeberangkatanController` | `InformasiKeberangkatanDAO` | `informasi_keberangkatan` |
| `IdentitasPenumpang` | `identitas_penumpang.fxml` | `IdentitasPenumpangController` | `IdentitasPenumpangDAO` | `identitas_penumpang` |
| `Harga` | `harga.fxml` | `HargaController` | `HargaDAO` | `harga` |
| `QRCode` | `qr_code.fxml` | `QRCodeController` | `QRCodeDAO` | `qr_code` |
| `Pemesanan` | `pemesanan.fxml` | `PemesananController` | `PemesananDAO` | `pemesanan` |
| `CetakTiket` (interface) | - | - | - | tidak punya tabel |

**Tabel database = class diagram.** Satu tabel per class; kolom = atribut class (snake_case).
- Pewarisan (`extends TiketIndoKansen`): keempat tabel anak memakai `kode_tiket` sebagai PRIMARY KEY sekaligus FOREIGN KEY ke `tiket_indokansen`.
- `Pemesanan.listTiket` (1 pemesanan punya banyak tiket): kolom `tiket_indokansen.kode_booking` -> `pemesanan`.
- `jadwal` dan `tarif` adalah tabel pendukung Admin (katalog jadwal & harga), bukan class model. Saat pembeli memesan, datanya disalin ke `informasi_keberangkatan` dan `harga`.
- `qr_code` = kode_tiket (PK/FK), kode_booking (FK ke pemesanan), qr_data. Atribut `sisi` pada class QRCode bernilai konstan 90 sehingga tidak disimpan di tabel. Kolom tambahan lain: `informasi_keberangkatan.id_jadwal` (asal jadwal, untuk cek kursi per kelas).

- `dashboard.fxml` (pembeli) hanya merangkai kelima bagian di atas dengan `fx:include`; `DashboardController` jadi koordinator.
- Controller hanya mengurus UI/event. Semua query SQL ada di package `database`.
- Kursi dibedakan per kelas: `UNIQUE (id_jadwal, kelas, nomor_kursi)` pada `informasi_keberangkatan`.
- Klik baris Riwayat pemesanan menampilkan lagi e-ticket + QR dari database.

### Database lama
Database dari versi paling awal: jalankan **`migrasi_revisi.sql`** dulu, lalu **`migrasi_cd.sql`** (menyamakan tabel dengan class diagram; data lama dipindahkan, aman dijalankan ulang).
Database yang sudah punya tabel `penumpang`/`pemesanan` versi sebelumnya: cukup **`migrasi_cd.sql`**. Database baru: cukup `schema.sql`.

### Tambahan
- **QR unik per pemesanan:** `QRCode.menggambarTiket` menggambar matriks 21x21 dengan tiga pola sudut; modul datanya diturunkan dari hash SHA-256 `kodeTiket`. Tiap pemesanan beda gambarnya, dan tiket lama digambar ulang persis sama. Ini gambar visual, bukan QR yang bisa dipindai kamera.
- **Hapus penumpang (Admin):** tab *Penumpang* di panel Admin. Penumpang = satu NIK; kolom Pemesanan menunjukkan jumlah pemesanannya. Menghapus penumpang (dengan konfirmasi) ikut menghapus semua pemesanannya beserta tiket, harga & QR. Pembeli tidak punya fitur ini.
