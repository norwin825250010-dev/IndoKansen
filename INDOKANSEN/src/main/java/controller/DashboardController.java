package main.java.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import main.java.database.PemesananDAO;
import main.java.database.QRCodeDAO;
import main.java.model.Pemesanan;

/**
 * Controller dashboard pembeli (dashboard.fxml) = koordinator. Dashboard disusun dari bagian-bagian
 * yang masing-masing punya FXML + controller sendiri (lewat fx:include), mengikuti class diagram:
 *
 *   identitas_penumpang.fxml     -> IdentitasPenumpangController      (class IdentitasPenumpang)
 *   informasi_keberangkatan.fxml -> InformasiKeberangkatanController  (class InformasiKeberangkatan)
 *     harga.fxml (di dalamnya)   -> HargaController                   (class Harga)
 *   qr_code.fxml                 -> QRCodeController                  (class QRCode)
 *   pemesanan.fxml               -> PemesananController               (class Pemesanan)
 *
 * Class ini hanya menghubungkan bagian-bagian itu (tombol Pesan, status, klik riwayat).
 * Semua query database ada di package dao. Akses database jalan di thread terpisah (TugasLatar).
 */
public class DashboardController {

    private final PemesananDAO pemesananDAO = new PemesananDAO();
    private final QRCodeDAO qrDAO = new QRCodeDAO();

    // ---- controller bagian (diisi FXMLLoader: nama field = fx:id pada fx:include + "Controller") ----
    @FXML private IdentitasPenumpangController identitasController;
    @FXML private InformasiKeberangkatanController informasiController;
    @FXML private QRCodeController qrController;
    @FXML private PemesananController pemesananController;

    // ---- komponen milik dashboard.fxml sendiri ----
    @FXML private Button btnPesan;
    @FXML private Label lblStatus;

    private Runnable kembali = () -> {};

    public void setKembali(Runnable kembali) {
        this.kembali = kembali;
    }

    @FXML
    private void initialize() {
        informasiController.setPelapor(this::status);
        pemesananController.setPelapor(this::status);
        // klik satu baris Riwayat -> e-ticket (beserta QR) pemesanan itu ditampilkan lagi
        pemesananController.setSaatDipilih(this::tampilkanTiketLama);
    }

    /** Memuat data awal dari database. Dipanggil Dashboard setelah jendela tampil. */
    public void muatDataAwal() {
        informasiController.muatDaftarJadwal();
        pemesananController.muat();
    }

    /** Tombol "Menu Utama" (onAction="#kembali" di dashboard.fxml). */
    @FXML
    private void kembali() {
        kembali.run();
    }

    /** Dipanggil tombol "Pesan Tiket" (onAction="#pesan" di dashboard.fxml). */
    @FXML
    private void pesan() {
        String galat = identitasController.validasi();
        if (galat != null)                           { status(galat, true); return; }
        if (informasiController.getJadwal() == null) { status("Pilih jadwal dulu.", true); return; }
        if (informasiController.getKelas() == null)  { status("Pilih kelas dulu.", true); return; }
        if (informasiController.getKursi() == null)  { status("Pilih kursi dulu.", true); return; }

        String nama = identitasController.getNama();
        String nik = identitasController.getNik();
        int idJadwal = informasiController.getJadwal().id;
        String kelas = informasiController.getKelas();
        String kursi = informasiController.getKursi();

        btnPesan.setDisable(true);
        status("Memproses pemesanan...", false);

        TugasLatar.jalankan(() -> {
            Pemesanan p = pemesananDAO.simpanPemesanan(nama, nik, idJadwal, kelas, kursi);
            String qr = qrDAO.ambilQRData(p.getKodeBooking());
            return new Object[] { p, qr };
        }, hasil -> {
            Pemesanan p = (Pemesanan) hasil[0];
            qrController.tampilkan(p, (String) hasil[1]);
            status("Berhasil! Kode booking " + p.getKodeBooking(), false);
            btnPesan.setDisable(false);
            identitasController.kosongkan();
            informasiController.muatKursi();            // segarkan kursi (kelas yang sama)
            pemesananController.muat();
        }, e -> {
            status(e.getMessage() != null ? e.getMessage() : e.toString(), true);
            btnPesan.setDisable(false);
            if (e instanceof IllegalStateException) informasiController.muatKursi();   // kursi keduluan orang lain
        });
    }

    /** E-ticket pemesanan lama: dibaca ulang dari database (penumpang, jadwal, harga, qr_code). */
    private void tampilkanTiketLama(String kodeBooking) {
        TugasLatar.jalankan(() -> new Object[] { pemesananDAO.ambilPemesanan(kodeBooking),
                                                 qrDAO.ambilQRData(kodeBooking) }, hasil -> {
            Pemesanan p = (Pemesanan) hasil[0];
            if (p == null) {
                status("Pemesanan " + kodeBooking + " tidak ditemukan.", true);
                return;
            }
            qrController.tampilkan(p, (String) hasil[1]);
            status("Menampilkan e-ticket " + kodeBooking, false);
        }, e -> status("Gagal memuat e-ticket: " + e.getMessage(), true));
    }

    /** Warna status diatur lewat style class (.status-berhasil / .status-galat di dashboard.css). */
    private void status(String teks, boolean galat) {
        lblStatus.setText(teks);
        lblStatus.getStyleClass().removeAll("status-berhasil", "status-galat");
        lblStatus.getStyleClass().add(galat ? "status-galat" : "status-berhasil");
    }
}
