package main.java.controller;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.Duration;

import main.java.database.IdentitasPenumpangDAO;
import main.java.database.IdentitasPenumpangDAO.PenumpangItem;
import main.java.database.InformasiKeberangkatanDAO;
import main.java.database.InformasiKeberangkatanDAO.Jadwal;
import main.java.database.PemesananDAO;
import main.java.database.PemesananDAO.RingkasanPemesanan;
import main.java.model.InformasiKeberangkatan;

/**
 * Controller panel Admin (admin.fxml): input & manajemen jadwal keberangkatan
 * (InformasiKeberangkatan) ke PostgreSQL lewat {@link InformasiKeberangkatanDAO}.
 * Tabel jadwal diperbarui otomatis tiap 10 detik selama panel ini tampil.
 * Total pemesanan & total pendapatan hanya tampil di sini (tidak terlihat oleh pembeli).
 */
public class AdminController {

    private static final int INTERVAL_REFRESH_DETIK = 10;

    private final InformasiKeberangkatanDAO jadwalDAO = new InformasiKeberangkatanDAO();
    private final PemesananDAO pemesananDAO = new PemesananDAO();
    private final IdentitasPenumpangDAO penumpangDAO = new IdentitasPenumpangDAO();

    // ---- komponen dari admin.fxml ----
    @FXML private TextField tfNomorKereta;
    @FXML private TextField tfAsal;
    @FXML private TextField tfTujuan;
    @FXML private DatePicker dpTanggal;
    @FXML private TextField tfJamBerangkat;
    @FXML private TextField tfJamSampai;
    @FXML private TextField tfHargaEkonomi;
    @FXML private TextField tfHargaBisnis;
    @FXML private TextField tfHargaEksekutif;

    @FXML private Button btnInsert;
    @FXML private Button btnUpdate;
    @FXML private Button btnHapus;
    @FXML private Button btnBersih;
    @FXML private Label lblMode;
    @FXML private Label lblStatus;

    @FXML private Label lblTotalPemesanan;
    @FXML private Label lblTotalPendapatan;

    @FXML private TableView<Jadwal> tabel;
    @FXML private TableColumn<Jadwal, String> kolId;
    @FXML private TableColumn<Jadwal, String> kolKereta;
    @FXML private TableColumn<Jadwal, String> kolAsal;
    @FXML private TableColumn<Jadwal, String> kolTujuan;
    @FXML private TableColumn<Jadwal, String> kolTanggal;
    @FXML private TableColumn<Jadwal, String> kolBerangkat;
    @FXML private TableColumn<Jadwal, String> kolSampai;
    @FXML private TableColumn<Jadwal, String> kolEkonomi;
    @FXML private TableColumn<Jadwal, String> kolBisnis;
    @FXML private TableColumn<Jadwal, String> kolEksekutif;
    @FXML private Label lblJumlahJadwal;

    // ---- tab Pemesanan (hapus pesanan) ----
    @FXML private TableView<RingkasanPemesanan> tabelPesanan;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsKode;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsWaktu;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsNama;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsRute;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsKursi;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsKelas;
    @FXML private TableColumn<RingkasanPemesanan, String> kolPsHarga;
    @FXML private Button btnHapusPesanan;

    // ---- tab Penumpang (hapus penumpang) ----
    @FXML private TableView<PenumpangItem> tabelPenumpang;
    @FXML private TableColumn<PenumpangItem, String> kolPnId;
    @FXML private TableColumn<PenumpangItem, String> kolPnNama;
    @FXML private TableColumn<PenumpangItem, String> kolPnNik;
    @FXML private TableColumn<PenumpangItem, String> kolPnJumlah;
    @FXML private Button btnHapusPenumpang;

    private Integer idTerpilih = null;       // id jadwal yang dipilih di tabel (null = mode insert)
    private boolean mengisiForm = false;     // true saat form diisi lewat kode, agar listener tabel tidak berulang
    private Timeline refresh;
    private Runnable kembali = () -> {};

    public void setKembali(Runnable kembali) {
        this.kembali = kembali;
    }

    // ------------------------------------------------------------------
    // Inisialisasi
    // ------------------------------------------------------------------

    @FXML
    private void initialize() {
        pasangKolom(kolId, j -> String.valueOf(j.id));
        pasangKolom(kolKereta, j -> j.informasi.getNomorKereta());
        pasangKolom(kolAsal, j -> j.informasi.getLokasiAsal());
        pasangKolom(kolTujuan, j -> j.informasi.getLokasiTujuan());
        pasangKolom(kolTanggal, j -> j.informasi.getTanggal());
        pasangKolom(kolBerangkat, j -> j.informasi.getJamBerangkat());
        pasangKolom(kolSampai, j -> j.informasi.getJamSampai());
        pasangKolom(kolEkonomi, j -> rupiahAtauStrip(j.tarif.get("Ekonomi")));
        pasangKolom(kolBisnis, j -> rupiahAtauStrip(j.tarif.get("Bisnis")));
        pasangKolom(kolEksekutif, j -> rupiahAtauStrip(j.tarif.get("Eksekutif")));

        // tab Penumpang
        kolPnId.setCellValueFactory(d -> new SimpleStringProperty(                 // nomor urut (penumpang = satu NIK)
                String.valueOf(tabelPenumpang.getItems().indexOf(d.getValue()) + 1)));
        kolPnNama.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().nama));
        kolPnNik.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().nomorIdentitas));
        kolPnJumlah.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().jumlahPemesanan)));
        pasangTombolHapusPenumpang();

        // tab Pemesanan: RingkasanPemesanan memakai field public, jadi kolom diisi manual
        kolPsKode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().kodeBooking));
        kolPsWaktu.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().waktu));
        kolPsNama.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().nama));
        kolPsRute.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().rute));
        kolPsKursi.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().kursi));
        kolPsKelas.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().kelas));
        kolPsHarga.setCellValueFactory(d -> new SimpleStringProperty(rupiah(d.getValue().harga)));
        btnHapusPesanan.disableProperty().bind(tabelPesanan.getSelectionModel().selectedItemProperty().isNull());

        tabel.getSelectionModel().selectedItemProperty().addListener((o, lama, baru) -> {
            if (!mengisiForm && baru != null) isiFormDari(baru);
        });

        // tabel disegarkan berkala selama panel tampil, sehingga perubahan dari tempat lain ikut terlihat
        refresh = new Timeline(new KeyFrame(Duration.seconds(INTERVAL_REFRESH_DETIK), e -> {
            muatJadwal(false);
            muatPesanan();
            muatPenumpang();
            muatStatistik();
        }));
        refresh.setCycleCount(Timeline.INDEFINITE);

        bersihkanForm();
    }

    /** Dipanggil Dashboard setiap kali panel ini ditampilkan. */
    public void saatDitampilkan() {
        muatJadwal(true);
        muatPesanan();
        muatPenumpang();
        muatStatistik();
        refresh.play();
    }

    /** Dipanggil saat panel ini ditinggalkan. */
    public void saatDisembunyikan() {
        if (refresh != null) refresh.stop();
    }

    private void pasangKolom(TableColumn<Jadwal, String> kolom, java.util.function.Function<Jadwal, String> ambil) {
        kolom.setCellValueFactory(d -> new SimpleStringProperty(ambil.apply(d.getValue())));
    }

    // ------------------------------------------------------------------
    // Aksi tombol (onAction di admin.fxml)
    // ------------------------------------------------------------------

    @FXML
    private void kembali() {
        saatDisembunyikan();
        kembali.run();
    }

    @FXML
    private void muatUlang() {
        muatJadwal(true);
        muatPesanan();
        muatPenumpang();
        muatStatistik();
    }

    @FXML
    private void insert() {
        Object[] masukan = bacaForm();
        if (masukan == null) return;
        InformasiKeberangkatan info = (InformasiKeberangkatan) masukan[0];
        @SuppressWarnings("unchecked") Map<String, Double> tarif = (Map<String, Double>) masukan[1];

        sibuk(true);
        TugasLatar.jalankan(() -> jadwalDAO.insertJadwal(info, tarif), id -> {
            sibuk(false);
            tabel.getSelectionModel().clearSelection();
            bersihkanForm();
            status("Jadwal " + info.getNomorKereta() + " berhasil ditambahkan (id " + id + ").", false);
            muatJadwal(true);
        }, e -> {
            sibuk(false);
            status(TugasLatar.pesan(e), true);
        });
    }

    @FXML
    private void update() {
        if (idTerpilih == null) {
            status("Pilih dulu jadwal yang ingin diubah dari tabel.", true);
            return;
        }
        Object[] masukan = bacaForm();
        if (masukan == null) return;
        int id = idTerpilih;
        InformasiKeberangkatan info = (InformasiKeberangkatan) masukan[0];
        @SuppressWarnings("unchecked") Map<String, Double> tarif = (Map<String, Double>) masukan[1];

        sibuk(true);
        TugasLatar.jalankan(() -> { jadwalDAO.updateJadwal(id, info, tarif); return id; }, hasil -> {
            sibuk(false);
            status("Jadwal " + info.getNomorKereta() + " berhasil diperbarui.", false);
            muatJadwal(true);
        }, e -> {
            sibuk(false);
            status(TugasLatar.pesan(e), true);
        });
    }

    @FXML
    private void hapus() {
        if (idTerpilih == null) {
            status("Pilih dulu jadwal yang ingin dihapus dari tabel.", true);
            return;
        }
        int id = idTerpilih;
        String nama = tfNomorKereta.getText().trim();

        Alert konfirmasi = new Alert(Alert.AlertType.CONFIRMATION,
                "Hapus jadwal " + nama + " (id " + id + ")?\n"
                        + "Tarif jadwal ini ikut terhapus. Tindakan ini tidak bisa dibatalkan.",
                ButtonType.YES, ButtonType.NO);
        konfirmasi.setTitle("Konfirmasi hapus");
        konfirmasi.setHeaderText(null);
        Optional<ButtonType> jawab = konfirmasi.showAndWait();
        if (jawab.isEmpty() || jawab.get() != ButtonType.YES) return;

        sibuk(true);
        TugasLatar.jalankan(() -> { jadwalDAO.hapusJadwal(id); return id; }, hasil -> {
            sibuk(false);
            tabel.getSelectionModel().clearSelection();
            bersihkanForm();
            status("Jadwal " + nama + " berhasil dihapus.", false);
            muatJadwal(true);
        }, e -> {
            sibuk(false);
            status(TugasLatar.pesan(e), true);
        });
    }

    @FXML
    private void hapusPesanan() {
        RingkasanPemesanan dipilih = tabelPesanan.getSelectionModel().getSelectedItem();
        if (dipilih == null) {
            status("Pilih dulu pemesanan yang ingin dihapus dari tabel.", true);
            return;
        }
        String kode = dipilih.kodeBooking;

        Alert konfirmasi = new Alert(Alert.AlertType.CONFIRMATION,
                "Hapus pemesanan " + kode + "\n"
                        + dipilih.nama + " - " + dipilih.rute + " - kursi " + dipilih.kursi + "?\n"
                        + "Kursi akan kosong lagi dan pendapatan berkurang. Tindakan ini tidak bisa dibatalkan.",
                ButtonType.YES, ButtonType.NO);
        konfirmasi.setTitle("Konfirmasi hapus pesanan");
        konfirmasi.setHeaderText(null);
        Optional<ButtonType> jawab = konfirmasi.showAndWait();
        if (jawab.isEmpty() || jawab.get() != ButtonType.YES) return;

        btnHapusPesanan.disableProperty().unbind();
        btnHapusPesanan.setDisable(true);
        TugasLatar.jalankan(() -> { pemesananDAO.hapusPemesanan(kode); return kode; }, hasil -> {
            pasangTombolHapusPesanan();
            status("Pemesanan " + kode + " berhasil dihapus.", false);
            muatPesanan();
            muatPenumpang();
            muatStatistik();
        }, e -> {
            pasangTombolHapusPesanan();
            status(TugasLatar.pesan(e), true);
            muatPesanan();
            muatPenumpang();
        });
    }

    @FXML
    private void hapusPenumpang() {
        PenumpangItem dipilih = tabelPenumpang.getSelectionModel().getSelectedItem();
        if (dipilih == null) {
            status("Pilih dulu penumpang yang ingin dihapus dari tabel.", true);
            return;
        }
        boolean punyaPemesanan = dipilih.jumlahPemesanan > 0;

        String isi = "Hapus penumpang " + dipilih.nama + " (NIK " + dipilih.nomorIdentitas + ")?\n";
        if (punyaPemesanan) {
            isi += "\nPenumpang ini masih punya " + dipilih.jumlahPemesanan + " pemesanan. "
                 + "Semua pemesanannya (beserta tiket dan QR) ikut dihapus, kursinya kosong lagi, "
                 + "dan total pendapatan berkurang.\n";
        }
        isi += "\nTindakan ini tidak bisa dibatalkan.";

        Alert konfirmasi = new Alert(Alert.AlertType.CONFIRMATION, isi, ButtonType.YES, ButtonType.NO);
        konfirmasi.setTitle("Konfirmasi hapus penumpang");
        konfirmasi.setHeaderText(punyaPemesanan ? "Penumpang ini punya pemesanan" : null);
        Optional<ButtonType> jawab = konfirmasi.showAndWait();
        if (jawab.isEmpty() || jawab.get() != ButtonType.YES) return;

        btnHapusPenumpang.disableProperty().unbind();
        btnHapusPenumpang.setDisable(true);
        TugasLatar.jalankan(() -> { penumpangDAO.hapusPenumpang(dipilih.nomorIdentitas, punyaPemesanan); return dipilih.nama; }, nama -> {
            pasangTombolHapusPenumpang();
            status("Penumpang " + nama + " berhasil dihapus.", false);
            muatPenumpang();
            muatPesanan();
            muatStatistik();
        }, e -> {
            pasangTombolHapusPenumpang();
            status(TugasLatar.pesan(e), true);
            muatPenumpang();
        });
    }

    @FXML
    private void bersihkan() {
        tabel.getSelectionModel().clearSelection();
        bersihkanForm();
        status("Form dibersihkan.", false);
    }

    // ------------------------------------------------------------------
    // Muat data
    // ------------------------------------------------------------------

    /** tampilkanGalat=false untuk refresh otomatis agar tidak menimpa pesan status. */
    private void muatJadwal(boolean tampilkanGalat) {
        TugasLatar.jalankan(jadwalDAO::getSemuaJadwal, daftar -> {
            Integer pilihan = idTerpilih;
            mengisiForm = true;
            try {
                tabel.getItems().setAll(daftar);
                int barisPilihan = -1;
                for (int i = 0; i < daftar.size(); i++) {
                    if (pilihan != null && daftar.get(i).id == pilihan) barisPilihan = i;
                }
                if (barisPilihan >= 0) {
                    tabel.getSelectionModel().select(barisPilihan);
                } else if (pilihan != null) {                 // jadwal yang dipilih sudah hilang
                    tabel.getSelectionModel().clearSelection();
                    setModeEdit(null);
                }
            } finally {
                mengisiForm = false;
            }
            lblJumlahJadwal.setText(daftar.size() + " jadwal");
        }, e -> {
            if (tampilkanGalat) status("Gagal memuat jadwal: " + TugasLatar.pesan(e), true);
        });
    }

    private void muatPenumpang() {
        TugasLatar.jalankan(penumpangDAO::getSemuaPenumpang, daftar -> {
            PenumpangItem pilihan = tabelPenumpang.getSelectionModel().getSelectedItem();
            tabelPenumpang.getItems().setAll(daftar);
            if (pilihan != null) {                         // pertahankan pilihan setelah refresh
                for (int i = 0; i < daftar.size(); i++) {
                    if (daftar.get(i).nomorIdentitas.equals(pilihan.nomorIdentitas)) { tabelPenumpang.getSelectionModel().select(i); break; }
                }
            }
        }, e -> { /* refresh berkala: abaikan galat sesaat */ });
    }

    private void pasangTombolHapusPenumpang() {
        btnHapusPenumpang.disableProperty().bind(tabelPenumpang.getSelectionModel().selectedItemProperty().isNull());
    }

    private void muatPesanan() {
        TugasLatar.jalankan(pemesananDAO::getRiwayat, daftar -> {
            String pilihan = tabelPesanan.getSelectionModel().getSelectedItem() == null
                    ? null : tabelPesanan.getSelectionModel().getSelectedItem().kodeBooking;
            tabelPesanan.getItems().setAll(daftar);
            if (pilihan != null) {                         // pertahankan pilihan setelah refresh
                for (int i = 0; i < daftar.size(); i++) {
                    if (daftar.get(i).kodeBooking.equals(pilihan)) { tabelPesanan.getSelectionModel().select(i); break; }
                }
            }
        }, e -> { /* refresh berkala: abaikan galat sesaat */ });
    }

    private void pasangTombolHapusPesanan() {
        btnHapusPesanan.disableProperty().bind(tabelPesanan.getSelectionModel().selectedItemProperty().isNull());
    }

    private void muatStatistik() {
        TugasLatar.jalankan(pemesananDAO::getStatistik, s -> {
            lblTotalPemesanan.setText(String.valueOf(s.jumlahPemesanan));
            lblTotalPendapatan.setText(rupiah(s.totalPendapatan));
        }, e -> { /* statistik hanya pelengkap; kegagalan sudah terlihat dari tabel */ });
    }

    // ------------------------------------------------------------------
    // Form <-> model
    // ------------------------------------------------------------------

    /** Membaca form menjadi [InformasiKeberangkatan, Map tarif]; null bila ada isian yang jelas keliru. */
    private Object[] bacaForm() {
        String nomor = tfNomorKereta.getText().trim();
        String asal = tfAsal.getText().trim();
        String tujuan = tfTujuan.getText().trim();
        if (nomor.isEmpty() || asal.isEmpty() || tujuan.isEmpty()) {
            status("Nomor kereta, lokasi asal, dan lokasi tujuan wajib diisi.", true);
            return null;
        }
        LocalDate tanggal = dpTanggal.getValue();
        if (tanggal == null) {
            status("Tanggal belum dipilih.", true);
            return null;
        }

        Map<String, Double> tarif = new LinkedHashMap<>();
        String[] kelas = InformasiKeberangkatanDAO.KELAS;
        TextField[] kolomHarga = {tfHargaEkonomi, tfHargaBisnis, tfHargaEksekutif};
        for (int i = 0; i < kelas.length; i++) {
            try {
                tarif.put(kelas[i], Double.parseDouble(kolomHarga[i].getText().trim().replace(".", "").replace(" ", "")));
            } catch (NumberFormatException e) {
                status("Harga " + kelas[i] + " harus berupa angka (contoh 150000).", true);
                return null;
            }
        }

        InformasiKeberangkatan info = new InformasiKeberangkatan(
                null, asal, tujuan, tfJamBerangkat.getText().trim(), tfJamSampai.getText().trim(),
                tanggal.toString(), null, nomor, null);
        return new Object[] {info, tarif};
    }

    private void isiFormDari(Jadwal j) {
        InformasiKeberangkatan k = j.informasi;
        tfNomorKereta.setText(k.getNomorKereta());
        tfAsal.setText(k.getLokasiAsal());
        tfTujuan.setText(k.getLokasiTujuan());
        dpTanggal.setValue(LocalDate.parse(k.getTanggal()));
        tfJamBerangkat.setText(k.getJamBerangkat());
        tfJamSampai.setText(k.getJamSampai());
        TextField[] kolomHarga = {tfHargaEkonomi, tfHargaBisnis, tfHargaEksekutif};
        for (int i = 0; i < InformasiKeberangkatanDAO.KELAS.length; i++) {
            Double harga = j.tarif.get(InformasiKeberangkatanDAO.KELAS[i]);
            if (harga != null) kolomHarga[i].setText(String.valueOf(harga.longValue()));
        }
        setModeEdit(j);
    }

    private void bersihkanForm() {
        tfNomorKereta.clear();
        tfAsal.clear();
        tfTujuan.clear();
        dpTanggal.setValue(LocalDate.now().plusDays(1));
        tfJamBerangkat.setText(LocalTime.of(8, 0).toString());
        tfJamSampai.setText(LocalTime.of(8, 45).toString());
        tfHargaEkonomi.setText("150000");
        tfHargaBisnis.setText("250000");
        tfHargaEksekutif.setText("350000");
        setModeEdit(null);
    }

    /** j != null berarti sedang mengedit jadwal itu; null berarti jadwal baru. */
    private void setModeEdit(Jadwal j) {
        idTerpilih = (j == null) ? null : j.id;
        btnUpdate.setDisable(j == null);
        btnHapus.setDisable(j == null);
        lblMode.setText(j == null ? "Mode: jadwal baru" : "Mode: mengedit jadwal id " + j.id);
    }

    // ------------------------------------------------------------------
    // Util
    // ------------------------------------------------------------------

    private void sibuk(boolean sibuk) {
        btnInsert.setDisable(sibuk);
        btnBersih.setDisable(sibuk);
        btnUpdate.setDisable(sibuk || idTerpilih == null);
        btnHapus.setDisable(sibuk || idTerpilih == null);
        if (sibuk) status("Memproses...", false);
    }

    /** Warna status diatur lewat style class (.status-berhasil / .status-galat di dashboard.css). */
    private void status(String teks, boolean galat) {
        lblStatus.setText(teks);
        lblStatus.getStyleClass().removeAll("status-berhasil", "status-galat");
        lblStatus.getStyleClass().add(galat ? "status-galat" : "status-berhasil");
    }

    private static String rupiahAtauStrip(Double harga) {
        return harga == null ? "-" : rupiah(harga);
    }

    private static String rupiah(double nilai) {
        return "Rp" + String.format("%,.0f", nilai).replace(',', '.');
    }
}
