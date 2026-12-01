package main.java.view;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import main.java.controller.AdminController;
import main.java.controller.DashboardController;
import main.java.controller.GerbangController;
import main.java.model.CetakTiket;
import main.java.model.Pemesanan;
import main.java.model.TiketIndoKansen;

/**
 * INDOKANSEN (JavaFX) - bagian View: pemuat FXML dan pengatur perpindahan halaman.
 *
 * Halaman (semuanya di src/main/resources/view/, gaya bersama di dashboard.css):
 *   - gerbang.fxml    -> GerbangController   : pilih Admin / Pembeli
 *   - admin.fxml      -> AdminController     : kelola jadwal keberangkatan
 *   - dashboard.fxml  -> DashboardController : pemesanan tiket oleh pembeli
 * Class ini memuat FXML dengan FXMLLoader (path dari root classpath), menukar isi jendela,
 * dan menyediakan renderTiket() yang menggambar e-ticket dari model.
 */
public class Dashboard extends Application {

    private static final String FXML_GERBANG = "/main/resources/view/gerbang.fxml";
    private static final String FXML_ADMIN = "/main/resources/view/admin.fxml";
    private static final String FXML_PEMBELI = "/main/resources/view/dashboard.fxml";

    private Scene scene;
    private AdminController adminAktif;       // untuk menghentikan refresh otomatis saat halaman ditinggalkan

    public static void main(String[] args) {
        launch(Dashboard.class, args);
    }

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = buatLoader(FXML_GERBANG);
        Parent root = loader.load();
        GerbangController gerbang = loader.getController();
        gerbang.setAksi(this::tampilkanAdmin, this::tampilkanPembeli);

        scene = new Scene(root, 1180, 760);
        stage.setTitle("INDOKANSEN - Pemesanan Tiket Kereta Cepat");
        stage.setScene(scene);
        stage.show();
    }

    // ------------------------------------------------------------------
    // Perpindahan halaman
    // ------------------------------------------------------------------

    private void tampilkanGerbang() {
        berhentiAdmin();
        FXMLLoader loader = muat(FXML_GERBANG);
        GerbangController gerbang = loader.getController();
        gerbang.setAksi(this::tampilkanAdmin, this::tampilkanPembeli);
    }

    private void tampilkanAdmin() {
        FXMLLoader loader = muat(FXML_ADMIN);
        AdminController admin = loader.getController();
        admin.setKembali(this::tampilkanGerbang);
        adminAktif = admin;
        admin.saatDitampilkan();
    }

    private void tampilkanPembeli() {
        FXMLLoader loader = muat(FXML_PEMBELI);
        DashboardController pembeli = loader.getController();
        pembeli.setKembali(this::tampilkanGerbang);
        pembeli.muatDataAwal();
    }

    private void berhentiAdmin() {
        if (adminAktif != null) {
            adminAktif.saatDisembunyikan();
            adminAktif = null;
        }
    }

    /** Memuat FXML lalu memasangnya sebagai isi jendela. */
    private FXMLLoader muat(String lokasiFxml) {
        try {
            FXMLLoader loader = buatLoader(lokasiFxml);
            Parent root = loader.load();
            scene.setRoot(root);
            return loader;
        } catch (IOException e) {
            throw new UncheckedIOException("Gagal memuat " + lokasiFxml, e);
        }
    }

    private static FXMLLoader buatLoader(String lokasiFxml) {
        URL lokasi = Dashboard.class.getResource(lokasiFxml);
        if (lokasi == null) {
            throw new IllegalStateException("File " + lokasiFxml + " tidak ditemukan di classpath. "
                    + "Pastikan folder src/main/resources ikut tersalin ke folder bin (output) / classpath.");
        }
        return new FXMLLoader(lokasi);
    }

    // ------------------------------------------------------------------
    // Render e-ticket dari model (memakai menggambarTiket milik tiap kelas)
    // ------------------------------------------------------------------

    /** Menggambar tiket ke gambar 600x200. Dibuat static supaya bisa dites tanpa membuka jendela. */
    public static BufferedImage renderTiket(Pemesanan p) {
        BufferedImage img = new BufferedImage(CetakTiket.LEBAR, CetakTiket.TINGGI, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        g.setColor(Color.WHITE);
        g.fillRect(0, 0, CetakTiket.LEBAR, CetakTiket.TINGGI);
        g.setColor(new Color(0xb3, 0x20, 0x2a));
        g.fillRect(0, 0, CetakTiket.LEBAR, 8);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString("INDOKANSEN  |  " + p.getKodeBooking(), 20, 30);

        for (TiketIndoKansen t : p.getListTiket()) {
            g.setColor(Color.BLACK);
            if (t instanceof main.java.model.InformasiKeberangkatan) t.menggambarTiket(g, 20, 65);
            else if (t instanceof main.java.model.IdentitasPenumpang) t.menggambarTiket(g, 20, 155);
            else if (t instanceof main.java.model.Harga)              t.menggambarTiket(g, 260, 155);
            else if (t instanceof main.java.model.QRCode)             t.menggambarTiket(g, 500, 100);
        }
        g.setColor(new Color(0xd0, 0xd5, 0xdd));
        g.drawRect(0, 0, CetakTiket.LEBAR - 1, CetakTiket.TINGGI - 1);
        g.dispose();
        return img;
    }
}
