package main.java.controller;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import main.java.database.PemesananDAO;
import main.java.database.PemesananDAO.RingkasanPemesanan;

/**
 * Controller UI untuk class Pemesanan (pemesanan.fxml): tabel Riwayat Pemesanan.
 * Memilih satu baris memberi tahu pemanggil (lewat callback) kode booking yang dipilih,
 * supaya e-ticket pemesanan lama bisa ditampilkan lagi.
 */
public class PemesananController {

    private final PemesananDAO pemesananDAO = new PemesananDAO();

    @FXML private TableView<RingkasanPemesanan> tabel;
    @FXML private TableColumn<RingkasanPemesanan, String> kolKodeBooking;
    @FXML private TableColumn<RingkasanPemesanan, String> kolWaktu;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPenumpang;
    @FXML private TableColumn<RingkasanPemesanan, String> kolRute;
    @FXML private TableColumn<RingkasanPemesanan, String> kolKursi;
    @FXML private TableColumn<RingkasanPemesanan, String> kolKelas;
    @FXML private TableColumn<RingkasanPemesanan, String> kolHarga;

    private BiConsumer<String, Boolean> pelapor = (teks, galat) -> {};
    private Consumer<String> saatDipilih = kode -> {};

    public void setPelapor(BiConsumer<String, Boolean> pelapor) { this.pelapor = pelapor; }

    /** Callback yang dipanggil dengan kode booking saat pembeli mengklik satu baris riwayat. */
    public void setSaatDipilih(Consumer<String> saatDipilih) { this.saatDipilih = saatDipilih; }

    @FXML
    private void initialize() {
        // RingkasanPemesanan memakai field public (bukan getter), jadi kolom diisi manual
        pasangKolom(kolKodeBooking, r -> r.kodeBooking);
        pasangKolom(kolWaktu, r -> r.waktu);
        pasangKolom(kolPenumpang, r -> r.nama);
        pasangKolom(kolRute, r -> r.rute);
        pasangKolom(kolKursi, r -> r.kursi);
        pasangKolom(kolKelas, r -> r.kelas);
        pasangKolom(kolHarga, r -> Rupiah.format(r.harga));

        tabel.getSelectionModel().selectedItemProperty().addListener((o, lama, baru) -> {
            if (baru != null) saatDipilih.accept(baru.kodeBooking);
        });
    }

    private void pasangKolom(TableColumn<RingkasanPemesanan, String> kolom,
                             Function<RingkasanPemesanan, String> ambil) {
        kolom.setCellValueFactory(d -> new SimpleStringProperty(ambil.apply(d.getValue())));
    }

    /** Memuat ulang tabel riwayat dari database. */
    public void muat() {
        TugasLatar.jalankan(pemesananDAO::getRiwayat, r -> tabel.getItems().setAll(r),
              e -> pelapor.accept("Gagal memuat riwayat: " + e.getMessage(), true));
    }
}
