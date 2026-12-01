package main.java.controller;

import java.awt.image.BufferedImage;

import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;

import main.java.model.CetakTiket;
import main.java.model.Pemesanan;
import main.java.view.Dashboard;

/**
 * Controller UI untuk class QRCode (qr_code.fxml): kartu e-ticket (gambar tiket + QR + data QR).
 * Dipakai untuk pemesanan baru maupun pemesanan lama yang dipilih dari Riwayat.
 */
public class QRCodeController {

    @FXML private ImageView ivTiket;
    @FXML private Label lblKosong;
    @FXML private Label lblQr;

    @FXML
    private void initialize() {
        ivTiket.setFitWidth(CetakTiket.LEBAR);

        // placeholder "kosong" hilang otomatis begitu ada gambar tiket
        lblKosong.visibleProperty().bind(ivTiket.imageProperty().isNull());
        lblKosong.managedProperty().bind(lblKosong.visibleProperty());
    }

    /** Menggambar e-ticket dari objek Pemesanan dan menampilkan payload QR yang tersimpan di tabel qr_code. */
    public void tampilkan(Pemesanan pemesanan, String qrData) {
        BufferedImage gambar = Dashboard.renderTiket(pemesanan);
        ivTiket.setImage(SwingFXUtils.toFXImage(gambar, null));
        lblQr.setText("QR data: " + qrData);
    }
}
