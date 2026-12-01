package main.java.controller;

import javafx.fxml.FXML;

/**
 * Controller gerbang awal (gerbang.fxml): pengguna memilih masuk sebagai Admin atau Pembeli.
 * Perpindahan halaman dilakukan oleh view/Dashboard lewat callback yang dipasang di sini.
 */
public class GerbangController {

    private Runnable keAdmin = () -> {};
    private Runnable kePembeli = () -> {};

    public void setAksi(Runnable keAdmin, Runnable kePembeli) {
        this.keAdmin = keAdmin;
        this.kePembeli = kePembeli;
    }

    /** Tombol "Admin" (onAction="#masukAdmin" di gerbang.fxml). */
    @FXML
    private void masukAdmin() {
        keAdmin.run();
    }

    /** Tombol "Pembeli" (onAction="#masukPembeli" di gerbang.fxml). */
    @FXML
    private void masukPembeli() {
        kePembeli.run();
    }
}
