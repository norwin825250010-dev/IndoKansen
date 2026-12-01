package main.java.controller;

import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;

import main.java.database.HargaDAO;
import main.java.database.InformasiKeberangkatanDAO;
import main.java.database.InformasiKeberangkatanDAO.JadwalItem;
import main.java.database.PemesananDAO;

/**
 * Controller UI untuk class InformasiKeberangkatan (informasi_keberangkatan.fxml):
 * pilih jadwal, kelas, dan kursi. Di dalamnya ada harga.fxml (class Harga) yang ikut diatur dari sini.
 *
 * Alur: pilih jadwal -> daftar kelas terisi -> pilih kelas -> harga tampil dan peta kursi dibuat
 * dari kursi yang sudah terpakai DI KELAS ITU saja (kursi 1A Ekonomi tidak mengunci 1A Bisnis).
 */
public class InformasiKeberangkatanController {

    private static final int BARIS_KURSI = 10;
    private static final String[] KOLOM_KURSI = {"A", "B", "C", "D"};

    private final InformasiKeberangkatanDAO jadwalDAO = new InformasiKeberangkatanDAO();
    private final HargaDAO hargaDAO = new HargaDAO();
    private final PemesananDAO pemesananDAO = new PemesananDAO();
    private final ToggleGroup grupKursi = new ToggleGroup();

    @FXML private ComboBox<JadwalItem> cbJadwal;
    @FXML private ComboBox<String> cbKelas;
    @FXML private GridPane petaKursi;
    @FXML private HargaController hargaController;      // dari <fx:include fx:id="harga" .../>

    private Map<String, Double> tarifSaatIni = Map.of();
    private BiConsumer<String, Boolean> pelapor = (teks, galat) -> {};

    public void setPelapor(BiConsumer<String, Boolean> pelapor) { this.pelapor = pelapor; }

    @FXML
    private void initialize() {
        bangunPetaKursi(Set.of(), false);
        cbJadwal.valueProperty().addListener((o, lama, baru) -> { if (baru != null) muatTarif(baru.id); });
        cbKelas.valueProperty().addListener((o, lama, baru) -> {
            tampilkanHarga();
            muatKursi();
        });
    }

    // ---- dibaca pemanggil (DashboardController) saat memesan ----

    public JadwalItem getJadwal() { return cbJadwal.getValue(); }

    public String getKelas() { return cbKelas.getValue(); }

    /** @return nomor kursi terpilih (mis. "3B"), atau null bila belum memilih */
    public String getKursi() {
        Toggle t = grupKursi.getSelectedToggle();
        return t == null ? null : (String) t.getUserData();
    }

    // ---- memuat data ----

    public void muatDaftarJadwal() {
        TugasLatar.jalankan(jadwalDAO::getDaftarJadwal, daftar -> {
            cbJadwal.getItems().setAll(daftar);
            if (daftar.isEmpty()) pelapor.accept("Belum ada data jadwal di database.", true);
        }, e -> pelapor.accept("Gagal memuat jadwal: " + e.getMessage(), true));
    }

    private void muatTarif(int idJadwal) {
        TugasLatar.jalankan(() -> hargaDAO.getTarifPerKelas(idJadwal), tarif -> {
            tarifSaatIni = tarif;
            cbKelas.getItems().setAll(tarif.keySet());
            cbKelas.getSelectionModel().clearSelection();
            tampilkanHarga();
            muatKursi();
        }, e -> pelapor.accept("Gagal memuat data jadwal: " + e.getMessage(), true));
    }

    /** Memuat ulang kursi terpakai untuk jadwal + kelas yang sedang dipilih (mis. setelah pemesanan). */
    public void muatKursi() {
        JadwalItem jadwal = cbJadwal.getValue();
        String kelas = cbKelas.getValue();
        if (jadwal == null || kelas == null) {
            bangunPetaKursi(Set.of(), false);                 // kelas belum dipilih: semua kursi nonaktif
            return;
        }
        TugasLatar.jalankan(() -> pemesananDAO.getKursiTerpakai(jadwal.id, kelas), terpakai -> {
            // abaikan hasil yang sudah usang bila pilihan berubah selama query berjalan
            if (jadwal == cbJadwal.getValue() && kelas.equals(cbKelas.getValue())) bangunPetaKursi(terpakai, true);
        }, e -> pelapor.accept("Gagal memuat kursi: " + e.getMessage(), true));
    }

    private void tampilkanHarga() {
        String kelas = cbKelas.getValue();
        hargaController.tampilkan(kelas == null ? null : tarifSaatIni.get(kelas));
    }

    // ---- peta kursi ----

    /**
     * Menggambar ulang peta kursi; kursi terpakai dimatikan (merah muda).
     * aktif=false (kelas belum dipilih) mematikan semua kursi.
     */
    private void bangunPetaKursi(Set<String> terpakai, boolean aktif) {
        grupKursi.selectToggle(null);
        petaKursi.getChildren().clear();
        for (int baris = 1; baris <= BARIS_KURSI; baris++) {
            Label no = new Label(String.valueOf(baris));
            no.getStyleClass().add("nomor-baris");
            petaKursi.add(no, 2, baris - 1);
            for (int k = 0; k < KOLOM_KURSI.length; k++) {
                String kode = baris + KOLOM_KURSI[k];
                ToggleButton tb = new ToggleButton(kode);
                tb.setUserData(kode);
                tb.setToggleGroup(grupKursi);
                tb.setPrefSize(46, 24);
                tb.setPadding(Insets.EMPTY);
                tb.getStyleClass().add("kursi");
                if (!aktif) {
                    tb.setDisable(true);
                } else if (terpakai.contains(kode)) {
                    tb.setDisable(true);
                    tb.getStyleClass().add("kursi-terpakai");
                }
                int kolomGrid = k < 2 ? k : k + 1;          // lorong di tengah (kolom 2 = nomor baris)
                petaKursi.add(tb, kolomGrid, baris - 1);
            }
        }
    }
}
